package com.niftysignal.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Read-only adapter for the MGrow Cloudflare Worker.
 * Broker credentials stay on Cloudflare; the Android app only calls the HTTPS proxy.
 */
class UpstoxWorkerMarketDataFeed : MarketDataFeed {
    companion object {
        private const val ENDPOINT =
            "https://mgrow-upstox-readonly.vikaskalburgi130.workers.dev/v1/nifty/candles"
        private const val POLL_SECONDS = 20L
        private const val CONNECT_TIMEOUT_MS = 8000
        private const val READ_TIMEOUT_MS = 10000
    }

    @Volatile private var listener: MarketDataFeed.Listener? = null
    @Volatile private var executor: ScheduledExecutorService? = null

    override fun connect(listener: MarketDataFeed.Listener) {
        this.listener = listener
        if (executor != null && executor?.isShutdown == false) return
        listener.onStatusChanged(FeedConnectionState.CONNECTING, "Connecting securely to MGrow market data")
        val service = Executors.newSingleThreadScheduledExecutor()
        executor = service
        service.execute { pollOnce() }
        service.scheduleWithFixedDelay(
            { pollOnce() },
            POLL_SECONDS,
            POLL_SECONDS,
            TimeUnit.SECONDS
        )
    }

    /** Manually request an immediate read-only connection refresh from Settings. */
    fun refreshNow(onComplete: (() -> Unit)? = null) {
        val service = executor
        if (service == null || service.isShutdown) {
            val currentListener = listener
            if (currentListener != null) connect(currentListener)
            onComplete?.invoke()
        } else {
            service.execute {
                try { pollOnce() } finally { onComplete?.invoke() }
            }
        }
    }

    override fun disconnect() {
        executor?.shutdownNow()
        executor = null
        listener = null
    }

    private fun pollOnce() {
        val target = listener ?: return
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                // Preserve the Worker error code so HTTP 429 can be traced to
                // the Cloudflare client limiter or the upstream Upstox API.
                val errorJson = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                val errorCode = errorJson.optString("error").takeIf { it.isNotBlank() }
                val upstreamStatus = errorJson.optInt("upstreamStatus", 0).takeIf { it > 0 }
                val interval = errorJson.optString("interval").takeIf { it.isNotBlank() }
                val retryAfter = errorJson.optInt("retryAfterSeconds", 0).takeIf { it > 0 }
                val detail = errorJson.optString("upstreamDetail").takeIf { it.isNotBlank() }
                val diagnostic = buildList {
                    if (errorCode != null) add(errorCode)
                    if (upstreamStatus != null) add("Upstox HTTP $upstreamStatus")
                    if (interval != null) add("${interval}m candles")
                    if (retryAfter != null) add("retry in ${retryAfter}s")
                    if (detail != null) add(detail)
                }.joinToString(" • ")
                throw IllegalStateException(
                    if (diagnostic.isNotBlank()) "Market data HTTP $code • $diagnostic"
                    else "Market data server returned HTTP $code"
                )
            }
            val root = JSONObject(body)
            if (!root.optString("provider").equals("upstox", ignoreCase = true)) {
                throw IllegalStateException("Unexpected market data provider")
            }
            val data = root.optJSONObject("data")
                ?: throw IllegalStateException("Candle data is missing from server response")
            val now = System.currentTimeMillis()
            val oneMinute = parseCandles(data.optJSONArray("oneMinuteCandles"), 60_000L, now)
            val fiveMinute = parseCandles(data.optJSONArray("fiveMinuteCandles"), 300_000L, now)
            if (fiveMinute.isEmpty()) {
                throw IllegalStateException("Worker returned no completed 5-minute candles")
            }
            val latestFiveMinuteEnd = fiveMinute.last().timestampMillis + 300_000L
            val fiveMinuteStale = now - latestFiveMinuteEnd > 600_000L
            val oneMinuteStale = oneMinute.isNotEmpty() &&
                now - (oneMinute.last().timestampMillis + 60_000L) > 180_000L
            val stale = fiveMinuteStale || oneMinuteStale
            val staleMessage = when {
                fiveMinuteStale -> "Showing last completed NIFTY 5-minute candles. Market may be closed or feed delayed; live signals are paused."
                oneMinute.isEmpty() -> "5-minute feed available; 1-minute confirmation unavailable. Indicators remain available and signals wait for confirmation."
                oneMinuteStale -> "5-minute feed available; 1-minute confirmation is stale. Signals are paused."
                else -> null
            }
            target.onSnapshot(
                MarketDataSnapshot(
                    fiveMinuteCandles = fiveMinute,
                    oneMinuteCandles = oneMinute,
                    receivedAtMillis = now,
                    isStale = stale,
                    staleReason = staleMessage
                )
            )
            target.onStatusChanged(
                if (stale) FeedConnectionState.STALE else FeedConnectionState.LIVE,
                staleMessage
            )
        } catch (error: Exception) {
            val message = when (error) {
                is java.net.SocketTimeoutException -> "Market data request timed out"
                is java.net.UnknownHostException -> "Cannot reach MGrow market data server"
                else -> error.message ?: "Unable to read live market data"
            }
            target.onStatusChanged(FeedConnectionState.ERROR, message)
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseCandles(array: JSONArray?, intervalMillis: Long, nowMillis: Long): List<MarketCandle> {
        if (array == null) return emptyList()
        val result = ArrayList<MarketCandle>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val timestamp = parseIsoTimestamp(item.optString("timestamp")) ?: continue
            // Do not calculate indicators or signals from a candle that is still forming.
            if (timestamp + intervalMillis > nowMillis) continue
            val open = item.optDouble("open", Double.NaN)
            val high = item.optDouble("high", Double.NaN)
            val low = item.optDouble("low", Double.NaN)
            val close = item.optDouble("close", Double.NaN)
            val volume = item.optDouble("volume", 0.0)
            val candle = MarketCandle(timestamp, open, high, low, close, volume)
            if (valid(candle)) result.add(candle)
        }
        return result.sortedBy { it.timestampMillis }.distinctBy { it.timestampMillis }.takeLast(180)
    }

    /**
     * Parses ISO-8601 timestamps without relying on java.time, preserving minSdk 23 support.
     */
    private fun parseIsoTimestamp(value: String): Long? {
        val match = Regex("^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2})(?:\\.(\\d+))?(Z|[+-]\\d{2}:\\d{2})$").matchEntire(value)
            ?: return null
        return try {
            val millisText = (match.groupValues[2] + "000").take(3)
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val base = parser.parse(match.groupValues[1] + "." + millisText)?.time ?: return null
            val zone = match.groupValues[3]
            if (zone == "Z") base else {
                val sign = if (zone[0] == '-') -1 else 1
                val hours = zone.substring(1, 3).toInt()
                val minutes = zone.substring(4, 6).toInt()
                base - sign * (hours * 60L + minutes) * 60_000L
            }
        } catch (_: ParseException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun valid(candle: MarketCandle): Boolean {
        val values = listOf(candle.open, candle.high, candle.low, candle.close, candle.volume)
        return values.all { it.isFinite() } &&
            candle.open > 0.0 && candle.high > 0.0 && candle.low > 0.0 &&
            candle.close > 0.0 && candle.volume >= 0.0 &&
            candle.high >= maxOf(candle.open, candle.close, candle.low) &&
            candle.low <= minOf(candle.open, candle.close, candle.high)
    }
}
