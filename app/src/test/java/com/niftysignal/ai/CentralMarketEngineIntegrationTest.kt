package com.niftysignal.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CentralMarketEngineIntegrationTest {
    private fun fiveMinuteCandles(now: Long): List<NexoraMarketCandle> =
        (0 until 45).map { i ->
            val close = 22_000.0 + i * 2.0
            NexoraMarketCandle(
                timestampMs = now - (45L - i) * 300_000L,
                open = close - 1.0,
                high = close + 2.0,
                low = close - 2.0,
                close = close,
                volume = 1_000.0 + i * 20.0
            )
        }

    private fun oneMinuteCandles(now: Long): List<NexoraMarketCandle> =
        (0 until 10).map { i ->
            val close = 22_080.0 + i
            NexoraMarketCandle(
                timestampMs = now - (10L - i) * 60_000L,
                open = close - 0.5,
                high = close + 1.0,
                low = close - 1.0,
                close = close,
                volume = 100.0
            )
        }

    @Test fun unifiedEngineRunsEveryExistingAnalysisModuleFromSameFreshCandles() {
        val now = 1_800_000_000_000L
        val result = CentralMarketEngine.analyseAll(
            candles5m = fiveMinuteCandles(now),
            candles1m = oneMinuteCandles(now),
            nowMs = now,
            feedVerified = true
        )

        assertNotNull(result.indicators)
        assertNotNull(result.signal)
        assertNotNull(result.intelligence)
        assertNotNull(result.nextCandle)
        assertNotNull(result.risk)
        assertNotNull(result.advancedAi)
        // Advanced AI deliberately remains WAIT until verified option-chain PCR is supplied.
        assertEquals(TradeBias.WAIT, result.advancedAi?.bias)
    }

    @Test fun verifiedOptionChainFlowsIntoAdvancedAiThroughCentralEngine() {
        val now = 1_800_000_000_000L
        val optionAnalysis = OptionChainAnalysis(
            strikes = emptyList(),
            totalCallOi = 100.0,
            totalPutOi = 120.0,
            pcr = 1.20,
            maxCallOiStrike = null,
            maxPutOiStrike = null,
            maxCallAdditionStrike = null,
            maxPutAdditionStrike = null,
            totalRows = 0,
            warnings = emptyList()
        )
        val result = CentralMarketEngine.analyseAll(
            candles5m = fiveMinuteCandles(now),
            candles1m = oneMinuteCandles(now),
            nowMs = now,
            feedVerified = true,
            optionChain = OptionChainSnapshot(optionAnalysis, now - 10_000L, 22_090.0)
        )
        assertNotNull(result.advancedAi)
        assertEquals(1.20, result.advancedAi?.optionChainPcr ?: 0.0, 0.001)
    }

    @Test fun unverifiedOrStaleFeedProducesNoCentralFeatureOutputs() {
        val now = 1_800_000_000_000L
        val candles5m = fiveMinuteCandles(now)
        val candles1m = oneMinuteCandles(now)

        val unverified = CentralMarketEngine.analyseAll(candles5m, candles1m, now, false)
        assertNull(unverified.indicators)
        assertNull(unverified.signal)
        assertNull(unverified.intelligence)
        assertNull(unverified.nextCandle)
        assertNull(unverified.risk)
        assertNull(unverified.advancedAi)

        val stale = CentralMarketEngine.analyseAll(
            candles5m = fiveMinuteCandles(now - 20 * 60_000L),
            candles1m = oneMinuteCandles(now - 20 * 60_000L),
            nowMs = now,
            feedVerified = true
        )
        assertNull(stale.indicators)
        assertNull(stale.signal)
        assertNull(stale.intelligence)
        assertNull(stale.nextCandle)
        assertNull(stale.risk)
        assertNull(stale.advancedAi)
    }
    @Test fun realtimeTickMergePreservesOlderRestHistoryAndUpdatesOnlyActiveCandle() {
        val bucket = 1_800_000_000_000L
        val history = (0 until 50).map { i ->
            val timestamp = bucket - (50L - i) * 300_000L
            NexoraMarketCandle(timestamp, 100.0 + i, 105.0 + i, 95.0 + i, 102.0 + i, 500.0 + i)
        } + NexoraMarketCandle(bucket, 150.0, 155.0, 149.0, 152.0, 900.0)
        val recentTickAggregation = listOf(
            NexoraMarketCandle(bucket - 60_000L, 150.0, 156.0, 148.0, 154.0, 0.0),
            NexoraMarketCandle(bucket, 154.0, 158.0, 153.0, 157.0, 0.0)
        )

        val merged = mergeLiveCandleHistory(history, recentTickAggregation, bucket)

        assertEquals(51, merged.size)
        assertEquals(history.first(), merged.first())
        val active = merged.last()
        assertEquals(bucket, active.timestampMs)
        assertEquals(150.0, active.open, 0.001)
        assertEquals(158.0, active.high, 0.001)
        assertEquals(149.0, active.low, 0.001)
        assertEquals(157.0, active.close, 0.001)
        assertEquals(900.0, active.volume, 0.001)
    }

}
