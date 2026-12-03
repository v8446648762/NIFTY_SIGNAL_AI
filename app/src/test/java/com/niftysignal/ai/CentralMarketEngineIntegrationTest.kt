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
}
