package com.niftysignal.ai

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Independent Upstox V3 WebSocket adapter.
 * It never reads broker credentials and never replaces the existing HTTPS feed.
 */
class UpstoxWebSocketMarketDataFeed(
    private val onStatus: (String) -> Unit,
    private val onVerifiedTick: (instrumentKey: String, price: Double, exchangeTimeMs: Long, receivedAtMs: Long) -> Unit
) : Closeable {
    companion object {
        private const val WS_ENDPOINT =
            "wss://mgrow-upstox-ws-readonly.vikaskalburgi130.workers.dev/ws"
        private const val MAX_BACKOFF_SECONDS = 60L
    }

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val closed = AtomicBoolean(false)
    @Volatile private var socket: WebSocket? = null
    @Volatile private var retrySeconds = 2L

    fun connect() {
        if (closed.get()) return
        openSocket()
    }

    private fun openSocket() {
        if (closed.get()) return
        onStatus("CONNECTING")
        val request = Request.Builder().url(WS_ENDPOINT).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                retrySeconds = 2L
                onStatus("CONNECTED • WAITING FOR UPSTOX TICK")
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                try {
                    val ticks = UpstoxV3BinaryDecoder.decodeInstrumentTicks(bytes.toByteArray())
                    val receivedAt = System.currentTimeMillis()
                    var accepted = 0
                    ticks.forEach { tick ->
                        if (tick.price <= 0.0 || !tick.price.isFinite()) return@forEach
                        if (receivedAt - tick.exchangeTimeMs !in -5_000L..60_000L) return@forEach
                        onVerifiedTick(tick.instrumentKey, tick.price, tick.exchangeTimeMs, receivedAt)
                        accepted++
                    }
                    if (accepted > 0) onStatus("LIVE • VERIFIED UPSTOX TICKS")
                } catch (_: Exception) {
                    onStatus("INVALID WEBSOCKET FRAME")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                socket = null
                onStatus("WEBSOCKET RECONNECTING")
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                socket = null
                if (!closed.get()) {
                    onStatus("WEBSOCKET RECONNECTING")
                    scheduleReconnect()
                }
            }
        })
    }

    private fun scheduleReconnect() {
        if (closed.get()) return
        val wait = retrySeconds
        retrySeconds = min(retrySeconds * 2L, MAX_BACKOFF_SECONDS)
        scheduler.schedule({ openSocket() }, wait, TimeUnit.SECONDS)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        socket?.close(1000, "app stopped")
        socket = null
        scheduler.shutdownNow()
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        onStatus("DISCONNECTED")
    }
}

private data class UpstoxInstrumentTick(val instrumentKey: String, val price: Double, val exchangeTimeMs: Long)

/** Bounded protobuf decoder for Upstox V3 FeedResponse map entries and index/market full feeds. */
private object UpstoxV3BinaryDecoder {
    fun decodeInstrumentTicks(bytes: ByteArray): List<UpstoxInstrumentTick> {
        val root = ProtoReader(bytes)
        val ticks = mutableListOf<UpstoxInstrumentTick>()
        while (!root.exhausted()) {
            val tag = root.varint().toInt()
            if (tag == 0) break
            if ((tag ushr 3) == 2 && (tag and 7) == 2) {
                val entry = ProtoReader(root.bytes())
                var key = ""
                var feedBytes: ByteArray? = null
                while (!entry.exhausted()) {
                    val entryTag = entry.varint().toInt()
                    if (entryTag == 0) break
                    when (entryTag ushr 3) {
                        1 -> key = entry.string()
                        2 -> feedBytes = entry.bytes()
                        else -> entry.skip(entryTag and 7)
                    }
                }
                val feed = feedBytes ?: continue
                val tick = parseFeed(feed) ?: continue
                if (key.isNotBlank()) ticks += UpstoxInstrumentTick(key, tick.first, tick.second)
            } else root.skip(tag and 7)
        }
        return ticks
    }

    private fun parseFeed(bytes: ByteArray): Pair<Double, Long>? {
        val feed = ProtoReader(bytes)
        while (!feed.exhausted()) {
            val tag = feed.varint().toInt()
            if (tag == 0) break
            when {
                (tag ushr 3) == 1 && (tag and 7) == 2 -> return parseLtpc(feed.bytes())
                (tag ushr 3) == 2 && (tag and 7) == 2 -> return parseFullFeed(feed.bytes())
                else -> feed.skip(tag and 7)
            }
        }
        return null
    }

    private fun parseFullFeed(bytes: ByteArray): Pair<Double, Long>? {
        val full = ProtoReader(bytes)
        while (!full.exhausted()) {
            val tag = full.varint().toInt()
            if (tag == 0) break
            if ((tag and 7) == 2 && ((tag ushr 3) == 1 || (tag ushr 3) == 2)) {
                val fullMarket = ProtoReader(full.bytes())
                while (!fullMarket.exhausted()) {
                    val marketTag = fullMarket.varint().toInt()
                    if (marketTag == 0) break
                    if ((marketTag ushr 3) == 1 && (marketTag and 7) == 2) return parseLtpc(fullMarket.bytes())
                    fullMarket.skip(marketTag and 7)
                }
            } else full.skip(tag and 7)
        }
        return null
    }

    private fun parseLtpc(bytes: ByteArray): Pair<Double, Long>? {
        val ltpc = ProtoReader(bytes)
        var price: Double? = null
        var timestamp: Long? = null
        while (!ltpc.exhausted()) {
            val tag = ltpc.varint().toInt()
            if (tag == 0) break
            when {
                (tag ushr 3) == 1 && (tag and 7) == 1 -> price = ltpc.fixed64()
                (tag ushr 3) == 2 && (tag and 7) == 0 -> timestamp = ltpc.varint()
                else -> ltpc.skip(tag and 7)
            }
        }
        val validPrice = price?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val validTimestamp = timestamp?.takeIf { it > 0L } ?: return null
        return validPrice to validTimestamp
    }
}

private class ProtoReader(private val data: ByteArray) {
    private var position = 0
    fun exhausted(): Boolean = position >= data.size

    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            if (position >= data.size) throw IllegalArgumentException("Truncated protobuf varint")
            val b = data[position++].toInt() and 0xff
            result = result or ((b and 0x7f).toLong() shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw IllegalArgumentException("Invalid protobuf varint")
    }

    fun bytes(): ByteArray {
        val length = varint().toInt()
        if (length < 0 || length > data.size - position) throw IllegalArgumentException("Invalid protobuf length")
        return data.copyOfRange(position, position + length).also { position += length }
    }

    fun string(): String = bytes().toString(Charsets.UTF_8)

    fun fixed64(): Double {
        if (data.size - position < 8) throw IllegalArgumentException("Truncated protobuf fixed64")
        val value = ByteBuffer.wrap(data, position, 8).order(ByteOrder.LITTLE_ENDIAN).double
        position += 8
        return value
    }

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> advance(8)
            2 -> {
                val length = varint().toInt()
                if (length < 0) throw IllegalArgumentException("Invalid protobuf field length")
                advance(length)
            }
            5 -> advance(4)
            else -> throw IllegalArgumentException("Unsupported protobuf wire type")
        }
    }

    private fun advance(count: Int) {
        if (count < 0 || count > data.size - position) throw IllegalArgumentException("Truncated protobuf field")
        position += count
    }
}
