package com.niftysignal.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CentralMarketSnapshot(
    val selectedInstrument: String = "NIFTY 50",
    val selectedTimeframe: String = "5m",
    val feedVerified: Boolean = false,
    val lastEventAtMs: Long? = null,
    val candlesByKey: Map<String, List<NexoraMarketCandle>> = emptyMap(),
    val analyses: Map<String, MarketAnalysis> = emptyMap()
)

/**
 * Single in-app source of truth for every market feature and screen.
 * A trusted WebSocket/backend adapter must call publishVerifiedCandles().
 * No demo/cache values are promoted to verified market data.
 */
object CentralMarketHub {
    private val mutableState = MutableStateFlow(CentralMarketSnapshot())
    val state: StateFlow<CentralMarketSnapshot> = mutableState.asStateFlow()

    private val supportedInstruments = setOf("NIFTY 50", "BANKNIFTY", "SENSEX", "FINNIFTY")
    private val timeframeMillis = mapOf(
        "1m" to 60_000L, "3m" to 180_000L, "5m" to 300_000L,
        "10m" to 600_000L, "15m" to 900_000L, "30m" to 1_800_000L,
        "1h" to 3_600_000L, "1D" to 86_400_000L
    )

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
        mutableState.value = old.copy(
            feedVerified = if (isSelected) verified else old.feedVerified,
            lastEventAtMs = if (isSelected && verified) eventTimestampMs else old.lastEventAtMs,
            candlesByKey = old.candlesByKey + (key to candles.sortedBy { it.timestampMs }.takeLast(120)),
            analyses = old.analyses + (key to result)
        )
    }

    fun invalidateFeed(reason: String = "FEED NOT VERIFIED") {
        val old = mutableState.value
        val key = "${old.selectedInstrument}|${old.selectedTimeframe}"
        mutableState.value = old.copy(
            feedVerified = false,
            lastEventAtMs = null,
            analyses = old.analyses + (key to MarketAnalysis(false, reason))
        )
    }
}
