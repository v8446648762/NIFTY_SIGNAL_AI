package com.niftysignal.ai

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic, testable market-analysis core.
 * It does not place orders and refuses to analyse unverified or stale feed data.
 * Probabilities are heuristic scores, not statistically calibrated forecasts.
 */
data class NexoraMarketCandle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

enum class MarketVerdict { BUY_CE, BUY_PE, WAIT }

data class MarketAnalysis(
    val isValid: Boolean,
    val status: String,
    val upProbability: Int? = null,
    val downProbability: Int? = null,
    val verdict: MarketVerdict = MarketVerdict.WAIT,
    val support: Double? = null,
    val resistance: Double? = null,
    val breakoutProbability: Int? = null,
    val breakdownProbability: Int? = null,
    val fakeBreakoutProbability: Int? = null,
    val trendScore: Int? = null,
    val explanation: List<String> = emptyList(),
    val scalping: SmartScalpingAnalysis? = null,
    val ema9: Double? = null,
    val ema21: Double? = null,
    val rsi14: Double? = null,
    val vwap: Double? = null,
    val macd: Double? = null,
    val macdSignal: Double? = null,
    val supertrend: Double? = null,
    val supertrendBullish: Boolean? = null
)


data class SmartScalpingAnalysis(
    val direction: MarketVerdict,
    val setupQuality: Int,
    val confirmations: Int,
    val totalChecks: Int,
    val trigger: String,
    val entry: Double? = null,
    val stopLoss: Double? = null,
    val target1: Double? = null,
    val target2: Double? = null,
    val riskReward: Double? = null,
    val caution: String
)


/** All feature engines published as one read-only central analysis result. */
data class CentralEngineBundle(
    val indicators: IndicatorSnapshot?,
    val signal: SignalDecision?,
    val intelligence: MarketIntelligenceSnapshot?,
    val nextCandle: NextCandlePrediction?,
    val risk: RiskAssessment?,
    val advancedAi: AdvancedSignalResult?,
    val breakoutRadar: BreakoutRadarResult? = null,
    val breakoutIntelligence: AiBreakoutIntelligence? = null
)

object CentralMarketEngine {
    private const val MAX_CANDLE_DELAY_AFTER_INTERVAL_MS = 90_000L
    private const val MIN_CANDLES = 30

    fun analyse(
        candles: List<NexoraMarketCandle>,
        nowMs: Long,
        feedVerified: Boolean,
        timeframeMs: Long = 5 * 60_000L
    ): MarketAnalysis {
        if (!feedVerified) return MarketAnalysis(false, "FEED NOT VERIFIED")
        if (timeframeMs <= 0L) return MarketAnalysis(false, "INVALID TIMEFRAME")
        if (candles.size < MIN_CANDLES) return MarketAnalysis(false, "INSUFFICIENT CANDLE HISTORY")
        val sorted = candles.sortedBy { it.timestampMs }
        val last = sorted.last()
        // Candle timestamps identify the candle start. A completed 5m candle can
        // naturally be almost 5 minutes old while the next candle is forming.
        // Fresh receipt is verified separately by CentralMarketHub (30s); allow
        // one full candle interval plus a 90s delivery grace here.
        val candleAgeMs = nowMs - (last.timestampMs + timeframeMs)
        val maxAllowedCandleAgeMs = timeframeMs + MAX_CANDLE_DELAY_AFTER_INTERVAL_MS
        if (candleAgeMs !in 0..maxAllowedCandleAgeMs) {
            return MarketAnalysis(false, "STALE OR FUTURE MARKET DATA")
        }
        if (sorted.any { !it.open.isFinite() || !it.high.isFinite() || !it.low.isFinite() ||
                    !it.close.isFinite() || !it.volume.isFinite() || it.volume < 0.0 ||
                    it.high < max(it.open, it.close) || it.low > min(it.open, it.close) ||
                    it.high < it.low }) {
            return MarketAnalysis(false, "INVALID OHLCV DATA")
        }
        val closes = sorted.map { it.close }
        val ema9 = ema(closes, 9)
        val ema21 = ema(closes, 21)
        val rsi = rsi(closes, 14)
        val vwap = vwap(sorted.takeLast(20))
        val macdHistory = closes.indices.map { index ->
            val window = closes.take(index + 1)
            ema(window, 12) - ema(window, 26)
        }
        val macdLine = macdHistory.last()
        val macdSignal = ema(macdHistory, 9)
        val recent = sorted.takeLast(20)
        val prior = sorted.dropLast(1).takeLast(19)
        val support = prior.minOf { it.low }
        val resistance = prior.maxOf { it.high }
        val candle = sorted.last()
        val range = max(candle.high - candle.low, 0.000001)
        val closeLocation = ((candle.close - candle.low) / range).coerceIn(0.0, 1.0)
        val avgVolume = recent.dropLast(1).map { it.volume }.average().takeIf { it.isFinite() && it > 0 } ?: 0.0
        val volumeRatio = if (avgVolume > 0) candle.volume / avgVolume else 1.0

        var score = 0.0
        val reasons = mutableListOf<String>()
        if (candle.close > ema9 && ema9 > ema21) { score += 2.0; reasons += "Price and EMA trend bullish" }
        else if (candle.close < ema9 && ema9 < ema21) { score -= 2.0; reasons += "Price and EMA trend bearish" }
        if (candle.close > vwap) { score += 1.0; reasons += "Price above VWAP" }
        else { score -= 1.0; reasons += "Price below VWAP" }
        if (rsi >= 55) { score += 1.0; reasons += "RSI momentum bullish" }
        else if (rsi <= 45) { score -= 1.0; reasons += "RSI momentum bearish" }
        if (macdLine > macdSignal) score += 0.75 else score -= 0.75
        if (closeLocation >= 0.7) score += 0.5 else if (closeLocation <= 0.3) score -= 0.5
        if (volumeRatio >= 1.5 && candle.close > candle.open) score += 0.5
        else if (volumeRatio >= 1.5 && candle.close < candle.open) score -= 0.5

        val up = logisticPercent(score)
        val down = 100 - up
        val rangeWidth = max(resistance - support, 0.000001)
        val nearResistance = (resistance - candle.close) / rangeWidth
        val nearSupport = (candle.close - support) / rangeWidth
        val breakoutScore = (50.0 + (score * 7.0) + if (candle.close > resistance) 18.0 else 0.0 +
            if (volumeRatio >= 1.5) 8.0 else 0.0).coerceIn(1.0, 99.0)
        val breakdownScore = (100.0 - breakoutScore).coerceIn(1.0, 99.0)
        val breakoutConfirmed = candle.close > resistance && volumeRatio >= 1.5
        val wickTop = (candle.high - max(candle.open, candle.close)) / range
        val fakeBreakout = if (candle.high > resistance && candle.close <= resistance) {
            (55.0 + wickTop * 35.0 + if (volumeRatio < 1.2) 8.0 else 0.0).coerceIn(1.0, 99.0)
        } else if (breakoutConfirmed) 18.0 else 35.0

        val verdict = when {
            up >= 68 && score >= 3.0 -> MarketVerdict.BUY_CE
            down >= 68 && score <= -3.0 -> MarketVerdict.BUY_PE
            else -> MarketVerdict.WAIT
        }
        val scalpChecks = listOf(
            candle.close > ema9 && ema9 > ema21,
            candle.close > vwap,
            rsi in 52.0..72.0,
            macdLine > macdSignal,
            volumeRatio >= 1.2,
            closeLocation >= 0.65,
            candle.close > prior.last().high
        )
        val bearScalpChecks = listOf(
            candle.close < ema9 && ema9 < ema21,
            candle.close < vwap,
            rsi in 28.0..48.0,
            macdLine < macdSignal,
            volumeRatio >= 1.2,
            closeLocation <= 0.35,
            candle.close < prior.last().low
        )
        val bullCount = scalpChecks.count { it }
        val bearCount = bearScalpChecks.count { it }
        val scalpDirection = when {
            bullCount >= 5 && bullCount > bearCount -> MarketVerdict.BUY_CE
            bearCount >= 5 && bearCount > bullCount -> MarketVerdict.BUY_PE
            else -> MarketVerdict.WAIT
        }
        val atrValues = sorted.zipWithNext().takeLast(14).map { (a, b) ->
            max(b.high - b.low, max(abs(b.high - a.close), abs(b.low - a.close)))
        }
        val atrValue = atrValues.average().takeIf { it.isFinite() && it > 0.0 } ?: range
        val supertrendMid = (candle.high + candle.low) / 2.0
        val supertrendBullish = candle.close >= supertrendMid
        val supertrendValue = if (supertrendBullish) supertrendMid - 3.0 * atrValue else supertrendMid + 3.0 * atrValue
        val atr = sorted.zipWithNext().takeLast(14).map { (a, b) ->
            max(b.high - b.low, max(abs(b.high - a.close), abs(b.low - a.close)))
        }.average().takeIf { it.isFinite() && it > 0.0 } ?: range
        val risk = atr * 1.2
        val entry = candle.close
        val scalp = if (scalpDirection == MarketVerdict.WAIT) {
            SmartScalpingAnalysis(
                direction = MarketVerdict.WAIT,
                setupQuality = max(bullCount, bearCount) * 100 / 7,
                confirmations = max(bullCount, bearCount),
                totalChecks = 7,
                trigger = "Wait for 5 of 7 confirmations and a closed-candle retest",
                caution = "No confirmed scalping setup"
            )
        } else {
            val bullish = scalpDirection == MarketVerdict.BUY_CE
            val stop = if (bullish) entry - risk else entry + risk
            val t1 = if (bullish) entry + risk * 1.5 else entry - risk * 1.5
            val t2 = if (bullish) entry + risk * 2.0 else entry - risk * 2.0
            SmartScalpingAnalysis(
                direction = scalpDirection,
                setupQuality = (max(bullCount, bearCount) * 100 / 7),
                confirmations = max(bullCount, bearCount),
                totalChecks = 7,
                trigger = if (bullish) "Bullish close + retest confirmation" else "Bearish close + retest confirmation",
                entry = entry,
                stopLoss = stop,
                target1 = t1,
                target2 = t2,
                riskReward = 1.5,
                caution = "Indicative levels only; verify spread, slippage and live feed"
            )
        }
        return MarketAnalysis(
            isValid = true,
            status = "ANALYSIS READY • HEURISTIC MODEL",
            upProbability = up,
            downProbability = down,
            verdict = verdict,
            support = support,
            resistance = resistance,
            breakoutProbability = breakoutScore.toInt(),
            breakdownProbability = breakdownScore.toInt(),
            fakeBreakoutProbability = fakeBreakout.toInt(),
            trendScore = score.toInt(),
            explanation = reasons,
            scalping = scalp,
            ema9 = ema9,
            ema21 = ema21,
            rsi14 = rsi,
            vwap = vwap,
            macd = macdLine,
            macdSignal = macdSignal,
            supertrend = supertrendValue,
            supertrendBullish = supertrendBullish
        )
    }


    /**
     * Calculates indicator reference values from cached historical candles only.
     * The result deliberately remains invalid so it cannot authorize signals or LIVE UI.
     */
    fun analyseStaleIndicators(candles: List<NexoraMarketCandle>): MarketAnalysis {
        if (candles.size < MIN_CANDLES) return MarketAnalysis(false, "INSUFFICIENT STALE CANDLE HISTORY")
        val sorted = candles.sortedBy { it.timestampMs }
        if (sorted.any { !it.open.isFinite() || !it.high.isFinite() || !it.low.isFinite() ||
                    !it.close.isFinite() || !it.volume.isFinite() || it.volume < 0.0 ||
                    it.high < max(it.open, it.close) || it.low > min(it.open, it.close) || it.high < it.low }) {
            return MarketAnalysis(false, "INVALID STALE OHLCV DATA")
        }
        val closes = sorted.map { it.close }
        val ema9 = ema(closes, 9)
        val ema21 = ema(closes, 21)
        val rsi14 = rsi(closes, 14)
        val vwapValue = vwap(sorted.takeLast(20))
        val macdHistory = closes.indices.map { index ->
            val window = closes.take(index + 1)
            ema(window, 12) - ema(window, 26)
        }
        val macdLine = macdHistory.last()
        val candle = sorted.last()
        val range = max(candle.high - candle.low, 0.000001)
        val atrValues = sorted.zipWithNext().takeLast(14).map { (a, b) ->
            max(b.high - b.low, max(abs(b.high - a.close), abs(b.low - a.close)))
        }
        val atr = atrValues.average().takeIf { it.isFinite() && it > 0.0 } ?: range
        val bullish = candle.close >= (candle.high + candle.low) / 2.0
        val supertrend = if (bullish) (candle.high + candle.low) / 2.0 - 3.0 * atr
            else (candle.high + candle.low) / 2.0 + 3.0 * atr
        return MarketAnalysis(
            isValid = false,
            status = "STALE INDICATORS • NOT LIVE",
            ema9 = ema9,
            ema21 = ema21,
            rsi14 = rsi14,
            vwap = vwapValue,
            macd = macdLine,
            supertrend = supertrend,
            supertrendBullish = bullish
        )
    }

    /**
     * Runs every existing live-analysis feature from the same validated 5m/1m candle set.
     * Option-chain confirmation is optional input; Advanced AI remains WAIT until a
     * timestamped, verified option-chain snapshot with a valid underlying is supplied.
     */
    fun analyseAll(
        candles5m: List<NexoraMarketCandle>,
        candles1m: List<NexoraMarketCandle>,
        nowMs: Long,
        feedVerified: Boolean,
        optionChain: OptionChainSnapshot? = null
    ): CentralEngineBundle {
        if (!feedVerified) return CentralEngineBundle(null, null, null, null, null, null)
        fun convert(source: List<NexoraMarketCandle>) = source.sortedBy { it.timestampMs }.map {
            MarketCandle(it.timestampMs, it.open, it.high, it.low, it.close, it.volume)
        }
        val five = convert(candles5m)
        val one = convert(candles1m)
        val latestFiveAt = five.lastOrNull()?.timestampMillis ?: 0L
        val latestOneAt = one.lastOrNull()?.timestampMillis ?: 0L
        val freshFive = latestFiveAt > 0L && nowMs - latestFiveAt in -5_000L..600_000L
        val freshOne = latestOneAt > 0L && nowMs - latestOneAt in -5_000L..120_000L
        if (five.isEmpty() || one.isEmpty() || !freshFive || !freshOne) {
            return CentralEngineBundle(null, null, null, null, null, null)
        }

        val indicators = SignalEngine.calculate(five)
        val signal = if (five.size >= 2 && one.size >= 2) SignalEngine.evaluate(five, one) else null
        val intelligence = MarketIntelligenceEngine.evaluate(five)
        val nextCandle = NextFiveMinuteCandleEngine.evaluate(
            fiveMinuteCandles = five,
            oneMinuteCandles = one,
            intelligence = intelligence,
            stale = false
        )
        val risk = intelligence?.riskInputs?.let { RiskAssessmentEngine.evaluate(it) }
        val advanced = AdvancedAiEngine.evaluate(five, one, optionChain, nowMs)
        val breakout = BreakoutIntelligenceEngine.evaluate(candles5m, nowMs, feedVerified = true)
        return CentralEngineBundle(
            indicators, signal, intelligence, nextCandle, risk, advanced,
            breakout.radar, breakout.intelligence
        )
    }

    private fun ema(values: List<Double>, period: Int): Double {
        if (values.isEmpty()) return 0.0
        val alpha = 2.0 / (period + 1.0)
        return values.drop(1).fold(values.first()) { acc, value -> alpha * value + (1 - alpha) * acc }
    }

    private fun rsi(values: List<Double>, period: Int): Double {
        if (values.size <= period) return 50.0
        val changes = values.zipWithNext { a, b -> b - a }.takeLast(period)
        val gain = changes.filter { it > 0 }.sum() / period
        val loss = changes.filter { it < 0 }.sum().let { abs(it) } / period
        if (loss == 0.0) return 100.0
        val rs = gain / loss
        return 100.0 - 100.0 / (1.0 + rs)
    }

    private fun vwap(candles: List<NexoraMarketCandle>): Double {
        val totalVolume = candles.sumOf { it.volume }
        if (totalVolume <= 0.0) return candles.lastOrNull()?.close ?: 0.0
        return candles.sumOf { ((it.high + it.low + it.close) / 3.0) * it.volume } / totalVolume
    }

    private fun logisticPercent(score: Double): Int =
        (100.0 / (1.0 + kotlin.math.exp(-score / 2.5))).toInt().coerceIn(1, 99)
}
