package com.niftysignal.ai

import kotlin.math.max

data class BreakoutRadarResult(
    val status: String,
    val confirmed: Boolean,
    val support: Double?,
    val resistance: Double?,
    val volumeRatio: Double?,
    val detail: String
)

data class AiBreakoutIntelligence(
    val verdict: String,
    val confirmed: Boolean,
    val strengthScore: Int?,
    val falseBreakoutRisk: Int?,
    val confidence: Int?,
    val reasons: List<String>,
    val caution: String
)

data class BreakoutEngineResult(
    val radar: BreakoutRadarResult,
    val intelligence: AiBreakoutIntelligence
)

/** Read-only breakout analysis. CentralMarketEngine calls this only after live-feed validation. */
object BreakoutIntelligenceEngine {
    fun evaluate(candles: List<NexoraMarketCandle>, nowMs: Long, feedVerified: Boolean): BreakoutEngineResult {
        val waitRadar = BreakoutRadarResult("WAIT • VERIFIED LIVE FEED REQUIRED", false, null, null, null,
            "Stale, cached or unverified candles cannot trigger breakout detection.")
        val waitAi = AiBreakoutIntelligence("WAIT • DATA NOT VERIFIED", false, null, null, null, emptyList(),
            "Analysis only. No order execution.")
        if (!feedVerified || candles.size < 21) return BreakoutEngineResult(waitRadar, waitAi)
        val sorted = candles.sortedBy { it.timestampMs }
        val last = sorted.last()
        if (nowMs - last.timestampMs !in -5_000L..600_000L || sorted.any { c ->
                !c.open.isFinite() || !c.high.isFinite() || !c.low.isFinite() || !c.close.isFinite() ||
                    !c.volume.isFinite() || c.volume < 0.0 || c.high < max(c.open, c.close) ||
                    c.low > minOf(c.open, c.close) || c.high < c.low
            }) return BreakoutEngineResult(waitRadar, waitAi)

        val prior = sorted.dropLast(1).takeLast(20)
        val resistance = prior.maxOf { it.high }
        val support = prior.minOf { it.low }
        val avgVolume = prior.map { it.volume }.average()
        val volumeKnown = avgVolume.isFinite() && avgVolume > 0.0 && last.volume > 0.0
        val volumeRatio = if (volumeKnown) last.volume / avgVolume else null
        val range = (last.high - last.low).coerceAtLeast(0.000001)
        val upperWick = (last.high - max(last.open, last.close)) / range
        val lowerWick = (minOf(last.open, last.close) - last.low) / range
        val upBreak = last.close > resistance
        val downBreak = last.close < support
        val upRejected = last.high > resistance && last.close <= resistance
        val downRejected = last.low < support && last.close >= support
        val volumeConfirmed = volumeRatio != null && volumeRatio >= 1.5
        val closeHigh = (last.close - last.low) / range >= 0.70
        val closeLow = (last.high - last.close) / range >= 0.70
        val confirmedUp = upBreak && volumeConfirmed && closeHigh
        val confirmedDown = downBreak && volumeConfirmed && closeLow
        val falseRisk = when {
            upRejected -> (55 + upperWick * 35 + if (!volumeConfirmed) 8 else 0).toInt().coerceIn(1, 99)
            downRejected -> (55 + lowerWick * 35 + if (!volumeConfirmed) 8 else 0).toInt().coerceIn(1, 99)
            confirmedUp || confirmedDown -> 18
            else -> 35
        }
        val radarStatus = when {
            confirmedUp -> "UP BREAKOUT • CONFIRMED"
            confirmedDown -> "DOWN BREAKDOWN • CONFIRMED"
            upRejected || downRejected -> "POSSIBLE FALSE BREAKOUT"
            upBreak || downBreak -> "LEVEL BROKEN • WAIT VOLUME/CLOSE"
            else -> "SCANNING • NO CONFIRMED BREAK"
        }
        val radar = BreakoutRadarResult(radarStatus, confirmedUp || confirmedDown, support, resistance, volumeRatio,
            "20-candle range • close confirmation • volume ≥ 1.5x average. " +
                if (volumeRatio == null) "Volume confirmation unavailable." else "Volume ${"%.2f".format(volumeRatio)}x.")
        val reasons = mutableListOf<String>()
        if (upBreak) reasons += "Close above 20-candle resistance"
        if (downBreak) reasons += "Close below 20-candle support"
        if (volumeConfirmed) reasons += "Volume expansion confirmed"
        if (closeHigh && upBreak) reasons += "Strong close near candle high"
        if (closeLow && downBreak) reasons += "Strong close near candle low"
        if (upRejected || downRejected) reasons += "Price rejected beyond the range boundary"
        val strength = ((if (upBreak || downBreak) 35 else 0) +
            (if (volumeConfirmed) 30 else 0) +
            (if ((upBreak && closeHigh) || (downBreak && closeLow)) 20 else 0) +
            (if (volumeRatio != null && volumeRatio >= 2.0) 10 else 0) +
            (if (!upRejected && !downRejected) 5 else 0)).coerceIn(0, 100)
        val confidence = (strength - falseRisk / 3).coerceIn(0, 100)
        val verdict = when {
            confirmedUp -> "BULLISH BREAKOUT • CONFIRMED"
            confirmedDown -> "BEARISH BREAKDOWN • CONFIRMED"
            upRejected || downRejected -> "FALSE-BREAK RISK • WAIT"
            upBreak || downBreak -> "POTENTIAL BREAK • WAIT CONFIRMATION"
            else -> "WAIT • RANGE INTACT"
        }
        val ai = AiBreakoutIntelligence(verdict, confirmedUp || confirmedDown, strength, falseRisk, confidence,
            reasons.ifEmpty { listOf("No range boundary close yet") },
            "Heuristic analysis, not a calibrated prediction. Wait for retest; stale data never confirms. No orders.")
        return BreakoutEngineResult(radar, ai)
    }
}
