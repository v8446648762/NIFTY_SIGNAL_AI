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
    private val onVerifiedTick: (price: Double, exchangeTimeMs: Long, receivedAtMs: Long) -> Unit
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
                    val tick = UpstoxV3BinaryDecoder.decodeNiftyIndexTick(bytes.toByteArray()) ?: return
                    val receivedAt = System.currentTimeMillis()
                    if (tick.price <= 0.0 || !tick.price.isFinite()) return
                    // Exchange timestamp must be recent and not materially in the future.
                    if (receivedAt - tick.exchangeTimeMs !in -5_000L..60_000L) return
                    onVerifiedTick(tick.price, tick.exchangeTimeMs, receivedAt)
                    onStatus("LIVE • NIFTY WEBSOCKET")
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

private data class UpstoxIndexTick(val price: Double, val exchangeTimeMs: Long)

/** Minimal bounded protobuf wire decoder for the official Upstox V3 FeedResponse schema. */
private object UpstoxV3BinaryDecoder {
    fun decodeNiftyIndexTick(bytes: ByteArray): UpstoxIndexTick? {
        val root = ProtoReader(bytes)
        while (!root.exhausted()) {
            val tag = root.varint().toInt()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 7
            if (field == 2 && wire == 2) {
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
                if (key == "NSE_INDEX|Nifty 50" && feedBytes != null) {
                    return parseIndexFeed(feedBytes!!)
                }
            } else root.skip(wire)
        }
        return null
    }

    private fun parseIndexFeed(bytes: ByteArray): UpstoxIndexTick? {
        val feed = ProtoReader(bytes)
        while (!feed.exhausted()) {
            val tag = feed.varint().toInt()
            if (tag == 0) break
            if ((tag ushr 3) == 2 && (tag and 7) == 2) {
                val full = ProtoReader(feed.bytes())
                while (!full.exhausted()) {
                    val fullTag = full.varint().toInt()
                    if (fullTag == 0) break
                    if ((fullTag ushr 3) == 2 && (fullTag and 7) == 2) {
                        return parseIndexFullFeed(full.bytes())
                    }
                    full.skip(fullTag and 7)
                }
            } else feed.skip(tag and 7)
        }
        return null
    }

    private fun parseIndexFullFeed(bytes: ByteArray): UpstoxIndexTick? {
        val index = ProtoReader(bytes)
        var ltp: Double? = null
        var ltt: Long? = null
        while (!index.exhausted()) {
            val tag = index.varint().toInt()
            if (tag == 0) break
            if ((tag ushr 3) == 1 && (tag and 7) == 2) {
                val ltpc = ProtoReader(index.bytes())
                while (!ltpc.exhausted()) {
                    val ltpcTag = ltpc.varint().toInt()
                    if (ltpcTag == 0) break
                    when {
                        (ltpcTag ushr 3) == 1 && (ltpcTag and 7) == 1 -> ltp = ltpc.fixed64()
                        (ltpcTag ushr 3) == 2 && (ltpcTag and 7) == 0 -> ltt = ltpc.varint()
                        else -> ltpc.skip(ltpcTag and 7)
                    }
                }
            } else index.skip(tag and 7)
        }
        val price = ltp ?: return null
        val timestamp = ltt ?: return null
        return UpstoxIndexTick(price, timestamp)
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
