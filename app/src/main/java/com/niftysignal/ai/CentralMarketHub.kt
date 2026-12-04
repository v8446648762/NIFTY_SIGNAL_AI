package com.niftysignal.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CentralMarketSnapshot(
    val selectedInstrument: String = "NIFTY 50",
    val selectedTimeframe: String = "5m",
    val feedVerified: Boolean = false,
    val lastEventAtMs: Long? = null,
    val latestRealtimePrice: Double? = null,
    val lastRealtimeTickAtMs: Long? = null,
    val webSocketStatus: String = "DISCONNECTED",
    val candlesByKey: Map<String, List<NexoraMarketCandle>> = emptyMap(),
    val analyses: Map<String, MarketAnalysis> = emptyMap(),
    val engineResults: Map<String, CentralEngineBundle> = emptyMap()
)

/**
 * Single in-app source of truth for every market feature and screen.
 * A trusted WebSocket/backend adapter must call publishVerifiedCandles().
 * No demo/cache values are promoted to verified market data.
 */
internal fun mergeLiveCandleHistory(
    previousHistory: List<NexoraMarketCandle>,
    aggregatedFromRecentTicks: List<NexoraMarketCandle>,
    currentBucketStart: Long
): List<NexoraMarketCandle> {
    val liveBucket = aggregatedFromRecentTicks.lastOrNull { it.timestampMs == currentBucketStart }
    if (previousHistory.isEmpty()) return aggregatedFromRecentTicks.sortedBy { it.timestampMs }.takeLast(120)
    if (liveBucket == null) return previousHistory.sortedBy { it.timestampMs }.takeLast(120)

    val previousCurrent = previousHistory.lastOrNull { it.timestampMs == currentBucketStart }
    val updatedCurrent = if (previousCurrent == null) liveBucket else liveBucket.copy(
        open = previousCurrent.open,
        high = maxOf(previousCurrent.high, liveBucket.high),
        low = minOf(previousCurrent.low, liveBucket.low),
        volume = maxOf(previousCurrent.volume, liveBucket.volume)
    )
    return (previousHistory.filterNot { it.timestampMs == currentBucketStart } + updatedCurrent)
        .sortedBy { it.timestampMs }
        .takeLast(120)
}

object CentralMarketHub {
    private val mutableState = MutableStateFlow(CentralMarketSnapshot())
    @Volatile private var optionChainSnapshot: OptionChainSnapshot? = null
    val state: StateFlow<CentralMarketSnapshot> = mutableState.asStateFlow()

    private val supportedInstruments = setOf(
        "NIFTY 50", "NIFTY BANK", "NIFTY FINANCIAL SERVICES", "NIFTY MIDCAP SELECT",
        "NIFTY NEXT 50", "SENSEX", "BANKEX", "NIFTY IT", "NIFTY AUTO", "NIFTY PHARMA"
    )
    private val timeframeMillis = linkedMapOf(
        "1m" to 60_000L, "3m" to 180_000L, "5m" to 300_000L,
        "10m" to 600_000L, "15m" to 900_000L, "30m" to 1_800_000L,
        "1h" to 3_600_000L, "2h" to 7_200_000L, "4h" to 14_400_000L,
        "1D" to 86_400_000L
    )
    // NSE sessions start at 09:15 IST (03:45 UTC); align larger candles to that session.
    private const val NSE_SESSION_ANCHOR_MS = 13_500_000L

    fun select(instrument: String, timeframe: String) {
        if (instrument !in supportedInstruments || timeframe !in timeframeMillis) return
        val old = mutableState.value
        if (old.selectedInstrument == instrument && old.selectedTimeframe == timeframe) return
        mutableState.value = old.copy(
            selectedInstrument = instrument,
            selectedTimeframe = timeframe,
            feedVerified = false,
            lastEventAtMs = null
        )
    }

    @Synchronized
    fun publishVerifiedCandles(
        instrument: String,
        timeframe: String,
        candles: List<NexoraMarketCandle>,
        eventTimestampMs: Long,
        sourceVerified: Boolean
    ) {
        if (instrument !in supportedInstruments || timeframe !in timeframeMillis) return
        val freshEvent = eventTimestampMs > 0L &&
            System.currentTimeMillis() - eventTimestampMs in 0..30_000L
        val verified = sourceVerified && freshEvent
        val result = CentralMarketEngine.analyse(
            candles = candles,
            nowMs = System.currentTimeMillis(),
            feedVerified = verified,
            timeframeMs = timeframeMillis.getValue(timeframe)
        )
        val key = "$instrument|$timeframe"
        val old = mutableState.value
        val isSelected = old.selectedInstrument == instrument && old.selectedTimeframe == timeframe
        val updatedCandles = old.candlesByKey + (key to candles.sortedBy { it.timestampMs }.takeLast(120))
        val five = updatedCandles["$instrument|5m"].orEmpty()
        val one = updatedCandles["$instrument|1m"].orEmpty()
        val bundle = if (verified) CentralMarketEngine.analyseAll(
            candles5m = five,
            candles1m = one,
            nowMs = System.currentTimeMillis(),
            feedVerified = true,
            optionChain = if (instrument == "NIFTY 50") optionChainSnapshot else null
        ) else CentralEngineBundle(null, null, null, null, null, null)
        mutableState.value = old.copy(
            feedVerified = if (isSelected) verified else old.feedVerified,
            lastEventAtMs = if (isSelected && verified) eventTimestampMs else old.lastEventAtMs,
            candlesByKey = updatedCandles,
            analyses = old.analyses + (key to result),
            engineResults = old.engineResults + (instrument to bundle)
        )
    }


    /** Keeps last received candles visible for reference without validating them as live data. */
    @Synchronized
    fun publishCachedCandles(instrument: String, timeframe: String, candles: List<NexoraMarketCandle>) {
        if (instrument !in supportedInstruments || timeframe !in timeframeMillis || candles.isEmpty()) return
        val key = "$instrument|$timeframe"
        val old = mutableState.value
        val cached = candles.sortedBy { it.timestampMs }.takeLast(120)
        mutableState.value = old.copy(
            feedVerified = if (old.selectedInstrument == instrument) false else old.feedVerified,
            candlesByKey = old.candlesByKey + (key to cached),
            analyses = old.analyses + (key to MarketAnalysis(false, "STALE • LAST AVAILABLE CANDLES")),
            engineResults = old.engineResults + (instrument to CentralEngineBundle(null, null, null, null, null, null))
        )
    }

    fun updateWebSocketStatus(status: String) {
        mutableState.value = mutableState.value.copy(webSocketStatus = status)
    }

    fun isWebSocketFresh(nowMs: Long = System.currentTimeMillis()): Boolean {
        val tickAt = mutableState.value.lastRealtimeTickAtMs ?: return false
        return nowMs - tickAt in 0..2_500L
    }

    @Synchronized
    fun publishRealtimeTick(price: Double, exchangeTimeMs: Long, receivedAtMs: Long) =
        publishRealtimeTick("NIFTY 50", price, exchangeTimeMs, receivedAtMs)

    @Synchronized
    fun publishRealtimeTick(instrument: String, price: Double, exchangeTimeMs: Long, receivedAtMs: Long) {
        if (instrument !in supportedInstruments || !price.isFinite() || price <= 0.0) return
        if (receivedAtMs - exchangeTimeMs !in -5_000L..60_000L) return
        val old = mutableState.value
        val oneMinuteMs = timeframeMillis.getValue("1m")
        val oneMinuteStart = Math.floorDiv(exchangeTimeMs, oneMinuteMs) * oneMinuteMs
        val previousOne = old.candlesByKey["$instrument|1m"].orEmpty()
        val lastOne = previousOne.lastOrNull()
        val oneCandle = if (lastOne?.timestampMs == oneMinuteStart) {
            lastOne.copy(high = maxOf(lastOne.high, price), low = minOf(lastOne.low, price), close = price)
        } else {
            NexoraMarketCandle(oneMinuteStart, price, price, price, price, 0.0)
        }
        val one = (if (lastOne?.timestampMs == oneMinuteStart) previousOne.dropLast(1) else previousOne)
            .plus(oneCandle).takeLast(120)

        val updatedCandles = old.candlesByKey.toMutableMap()
        val updatedAnalyses = old.analyses.toMutableMap()
        updatedCandles["$instrument|1m"] = one

        timeframeMillis.forEach { (timeframe, duration) ->
            val anchor = if (timeframe == "1D" || timeframe.endsWith("h")) NSE_SESSION_ANCHOR_MS else 0L
            val grouped = one.groupBy { Math.floorDiv(it.timestampMs - anchor, duration) }
            val aggregated = grouped.entries.sortedBy { it.key }.map { (bucket, items) ->
                val sorted = items.sortedBy { it.timestampMs }
                val first = sorted.first()
                NexoraMarketCandle(
                    Math.floorDiv(first.timestampMs - anchor, duration) * duration + anchor,
                    first.open,
                    sorted.maxOf { it.high },
                    sorted.minOf { it.low },
                    sorted.last().close,
                    sorted.sumOf { it.volume }
                )
            }.takeLast(120)
            val key = "$instrument|$timeframe"
            val currentBucketStart = Math.floorDiv(exchangeTimeMs - anchor, duration) * duration + anchor
            // Preserve REST history and let ticks update only the active candle.
            val mergedCandles = mergeLiveCandleHistory(
                previousHistory = updatedCandles[key].orEmpty(),
                aggregatedFromRecentTicks = aggregated,
                currentBucketStart = currentBucketStart
            )
            updatedCandles[key] = mergedCandles
            val analysis = CentralMarketEngine.analyse(
                candles = mergedCandles,
                nowMs = receivedAtMs,
                feedVerified = true,
                timeframeMs = duration
            )
            updatedAnalyses[key] = analysis
        }

        val selectedKey = "${old.selectedInstrument}|${old.selectedTimeframe}"
        val isSelected = old.selectedInstrument == instrument
        val five = updatedCandles["$instrument|5m"].orEmpty()
        val oneMinute = updatedCandles["$instrument|1m"].orEmpty()
        val bundle = CentralMarketEngine.analyseAll(
            candles5m = five,
            candles1m = oneMinute,
            nowMs = receivedAtMs,
            feedVerified = receivedAtMs - exchangeTimeMs in -5_000L..60_000L,
            optionChain = if (instrument == "NIFTY 50") optionChainSnapshot else null
        )
        val updatedEngineResults = updatedAnalyses.keys.let { old.engineResults.toMutableMap() }
        updatedEngineResults[instrument] = bundle
        mutableState.value = old.copy(
            feedVerified = if (isSelected) true else old.feedVerified,
            lastEventAtMs = if (isSelected) exchangeTimeMs else old.lastEventAtMs,
            latestRealtimePrice = price,
            lastRealtimeTickAtMs = receivedAtMs,
            candlesByKey = updatedCandles,
            analyses = updatedAnalyses + (selectedKey to (updatedAnalyses[selectedKey] ?: MarketAnalysis(false, "WAITING FOR VERIFIED LIVE CANDLES"))),
            engineResults = updatedEngineResults
        )
    }

    /** Supplies a verified, timestamped option-chain snapshot to the central analysis pipeline. */
    @Synchronized
    fun updateOptionChainSnapshot(snapshot: OptionChainSnapshot?) {
        optionChainSnapshot = snapshot
        val old = mutableState.value
        val instrument = old.selectedInstrument
        val five = old.candlesByKey["$instrument|5m"].orEmpty()
        val one = old.candlesByKey["$instrument|1m"].orEmpty()
        val fresh = snapshot != null && System.currentTimeMillis() - snapshot.capturedAtMillis in 0..300_000L
        val bundle = CentralMarketEngine.analyseAll(
            candles5m = five,
            candles1m = one,
            nowMs = System.currentTimeMillis(),
            feedVerified = old.feedVerified && isWebSocketFresh(),
            optionChain = if (fresh && instrument == "NIFTY 50") snapshot else null
        )
        mutableState.value = old.copy(engineResults = old.engineResults + (instrument to bundle))
    }

    fun invalidateFeed(reason: String = "FEED NOT VERIFIED") {
        val old = mutableState.value
        val key = "${old.selectedInstrument}|${old.selectedTimeframe}"
        mutableState.value = old.copy(
            feedVerified = false,
            lastEventAtMs = null,
            analyses = old.analyses + (key to MarketAnalysis(false, reason)),
            engineResults = old.engineResults + (old.selectedInstrument to CentralEngineBundle(null, null, null, null, null, null))
        )
    }
}
