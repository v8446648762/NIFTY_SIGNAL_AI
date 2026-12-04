package com.niftysignal.ai

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.Closeable
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class IndianIndexQuote(
    val name: String,
    val instrumentKey: String,
    val ltp: Double?,
    val netChange: Double?,
    val dayHigh: Double? = null,
    val dayLow: Double? = null,
    val volume: Long? = null,
    val exchangeTimeMs: Long?,
    val verified: Boolean
)

data class NiftyOptionRow(
    val strike: Double,
    val callLtp: Double?,
    val callOi: Long?,
    val callVolume: Long?,
    val callIv: Double?,
    val callInstrumentKey: String?,
    val putLtp: Double?,
    val putOi: Long?,
    val putVolume: Long?,
    val putIv: Double?,
    val putInstrumentKey: String?,
    val lastTradeAtMs: Long?
)

data class NiftyOptionChainFeedSnapshot(
    val expiry: String,
    val receivedAtMs: Long,
    val rows: List<NiftyOptionRow>,
    val verified: Boolean
)

/**
 * Independent read-only REST companion for the isolated Cloudflare Worker.
 * It never reads credentials and never calls the existing HTTPS live-feed Worker.
 */
class UpstoxReadOnlyMarketApi(
    private val onIndices: (List<IndianIndexQuote>) -> Unit,
    private val onOptionChain: (NiftyOptionChainFeedSnapshot) -> Unit,
    private val onStatus: (String) -> Unit
) : Closeable {
    companion object {
        private const val BASE = "https://mgrow-upstox-readonly.vikaskalburgi130.workers.dev"
        private const val MAX_FRESH_MS = 60_000L
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val closed = AtomicBoolean(false)

    fun start() {
        if (closed.get()) return
        scheduler.execute {
            fetchIndices()
            fetchOptionChain()
        }
        scheduler.scheduleWithFixedDelay({ if (!closed.get()) fetchIndices() }, 15, 15, TimeUnit.SECONDS)
        scheduler.scheduleWithFixedDelay({ if (!closed.get()) fetchOptionChain() }, 30, 60, TimeUnit.SECONDS)
    }

    private fun get(path: String): JSONObject {
        val request = Request.Builder().url("$BASE$path").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("worker_http_${response.code}")
            return JSONObject(response.body?.string() ?: throw IllegalStateException("empty_worker_response"))
        }
    }

    private fun fetchIndices() {
        try {
            val root = get("/indices")
            val receivedAt = root.optLong("received_at", 0L)
            val array = root.optJSONArray("indices") ?: throw IllegalStateException("indices_missing")
            val now = System.currentTimeMillis()
            val values = buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val ltp = item.optDouble("ltp").takeIf { it.isFinite() && it > 0.0 }
                    val exchangeTime = parseExchangeTimeMs(item.opt("last_trade_time"))
                    val ohlc = item.optJSONObject("ohlc")
                    val dayHigh = ohlc?.optDouble("high")?.takeIf { it.isFinite() && it > 0.0 }
                    val dayLow = ohlc?.optDouble("low")?.takeIf { it.isFinite() && it > 0.0 }
                    val volume = item.optLong("volume", -1L).takeIf { it >= 0L }
                    val fresh = item.optBoolean("verified", false) && ltp != null &&
                        exchangeTime != null && now - exchangeTime in -5_000L..MAX_FRESH_MS
                    add(IndianIndexQuote(item.optString("name"), item.optString("instrument_key"), ltp,
                        item.optDouble("net_change").takeIf { it.isFinite() },
                        dayHigh, dayLow, volume, exchangeTime, fresh))
                }
            }
            onIndices(values)
            onStatus("INDIAN INDICES SNAPSHOT RECEIVED")
        } catch (error: Exception) {
            onStatus("INDICES FEED UNAVAILABLE")
        }
    }

    private fun fetchOptionChain() {
        try {
            val root = get("/option-chain?expiry=nearest")
            val receivedAt = root.optLong("received_at", 0L)
            val array = root.optJSONArray("data") ?: throw IllegalStateException("option_chain_missing")
            val rows = buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val call = item.optJSONObject("call_options")
                    val put = item.optJSONObject("put_options")
                    val callMarket = call?.optJSONObject("market_data")
                    val putMarket = put?.optJSONObject("market_data")
                    val callGreeks = call?.optJSONObject("option_greeks")
                    val putGreeks = put?.optJSONObject("option_greeks")
                    val callTradeAt = parseExchangeTimeMs(callMarket?.opt("last_trade_time"))
                    val putTradeAt = parseExchangeTimeMs(putMarket?.opt("last_trade_time"))
                    add(NiftyOptionRow(
                        strike = item.optDouble("strike_price", Double.NaN),
                        callLtp = callMarket?.optDouble("ltp")?.takeIf { it.isFinite() && it >= 0.0 },
                        callOi = callMarket?.optLong("oi")?.takeIf { it >= 0L },
                        callVolume = callMarket?.optLong("volume")?.takeIf { it >= 0L },
                        callIv = callGreeks?.optDouble("iv")?.takeIf { it.isFinite() },
                        callInstrumentKey = call?.optString("instrument_key")?.takeIf { it.isNotBlank() },
                        putLtp = putMarket?.optDouble("ltp")?.takeIf { it.isFinite() && it >= 0.0 },
                        putOi = putMarket?.optLong("oi")?.takeIf { it >= 0L },
                        putVolume = putMarket?.optLong("volume")?.takeIf { it >= 0L },
                        putIv = putGreeks?.optDouble("iv")?.takeIf { it.isFinite() },
                        putInstrumentKey = put?.optString("instrument_key")?.takeIf { it.isNotBlank() },
                        lastTradeAtMs = listOfNotNull(callTradeAt, putTradeAt).maxOrNull()
                    ))
                }
            }.filter { it.strike.isFinite() }.sortedBy { it.strike }
            if (rows.isEmpty()) throw IllegalStateException("empty_option_chain")
            val now = System.currentTimeMillis()
            val hasFreshTrade = rows.any { row -> row.lastTradeAtMs?.let { now - it in -5_000L..MAX_FRESH_MS } == true }
            val verified = receivedAt > 0L && now - receivedAt in 0..MAX_FRESH_MS && hasFreshTrade
            onOptionChain(NiftyOptionChainFeedSnapshot(root.optString("expiry", "unknown"), receivedAt, rows, verified))
            onStatus(if (verified) "OPTION CHAIN FRESH TRADE DATA" else "OPTION CHAIN SNAPSHOT • NOT LIVE VERIFIED")
        } catch (error: Exception) {
            onStatus("OPTION CHAIN FEED UNAVAILABLE")
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        scheduler.shutdownNow()
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }
}

private fun parseExchangeTimeMs(value: Any?): Long? {
    val parsed = when (value) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull() ?: runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
        else -> null
    } ?: return null
    // Upstox timestamps may be epoch seconds or epoch milliseconds.
    return when {
        parsed in 1_000_000_000L..9_999_999_999L -> parsed * 1000L
        parsed > 9_999_999_999L -> parsed
        else -> null
    }
}
