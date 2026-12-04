package com.niftysignal.ai

import android.os.Bundle
import android.os.IBinder
import android.content.Intent
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.Build
import android.app.NotificationChannel
import android.app.NotificationManager
import android.widget.Toast
import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class NexoraTheme(val name: String, val bg: Color, val panel: Color, val accent: Color, val glow: Color, val positive: Color)

private val themes = listOf(
    NexoraTheme("Neon Cyber", Color(0xFF050B18), Color(0xFF0D1B30), Color(0xFF00D9FF), Color(0xFF7B2CFF), Color(0xFF35F28A)),
    NexoraTheme("Emerald", Color(0xFF06120F), Color(0xFF102820), Color(0xFF36E6A0), Color(0xFF0C9B70), Color(0xFF75F7A5)),
    NexoraTheme("Royal Blue", Color(0xFF07101F), Color(0xFF122747), Color(0xFF55A7FF), Color(0xFF355BFF), Color(0xFF58E6A8)),
    NexoraTheme("Purple Haze", Color(0xFF10091D), Color(0xFF241536), Color(0xFFC58BFF), Color(0xFF713BCE), Color(0xFF67E6B1)),
    NexoraTheme("Crimson", Color(0xFF17090D), Color(0xFF2A151D), Color(0xFFFF6685), Color(0xFFB82F55), Color(0xFF62E6A0)),
    NexoraTheme("Gold Luxe", Color(0xFF151108), Color(0xFF2B2414), Color(0xFFFFD166), Color(0xFFB78A2E), Color(0xFF8FE3A1)),
    NexoraTheme("Arctic", Color(0xFF07151B), Color(0xFF102B36), Color(0xFF7CEBFF), Color(0xFF238FA8), Color(0xFF71F0B1)),
    NexoraTheme("Sunset", Color(0xFF1A0C13), Color(0xFF321923), Color(0xFFFF9B70), Color(0xFFB84D87), Color(0xFF8BE7A4)),
    NexoraTheme("Monochrome", Color(0xFF101114), Color(0xFF22252B), Color(0xFFE5E9F0), Color(0xFF858B98), Color(0xFF9BE7B4)),
    NexoraTheme("Copper", Color(0xFF170F0A), Color(0xFF302016), Color(0xFFFFA45B), Color(0xFFB85B32), Color(0xFF8BE6A5)),
    NexoraTheme("Aqua Glass", Color(0xFF061316), Color(0xFF102A2D), Color(0xFF55F0DC), Color(0xFF168D9A), Color(0xFF8CF4A7)),
    NexoraTheme("Violet Blue", Color(0xFF0C0B1C), Color(0xFF1D1B3B), Color(0xFF9A91FF), Color(0xFF4B52C9), Color(0xFF6CE8B0)),
    NexoraTheme("Rose Gold", Color(0xFF190F15), Color(0xFF30202A), Color(0xFFFFB5C8), Color(0xFFB96B8C), Color(0xFF8AE6A6)),
    NexoraTheme("Lime Tech", Color(0xFF0D1407), Color(0xFF202D12), Color(0xFFC7F45B), Color(0xFF789E24), Color(0xFF79E9A0)),
    NexoraTheme("Ocean", Color(0xFF06121D), Color(0xFF102B40), Color(0xFF4DC7FF), Color(0xFF146B9D), Color(0xFF6DE6B0)),
    NexoraTheme("Matrix", Color(0xFF020F08), Color(0xFF0A2415), Color(0xFF51FF91), Color(0xFF128A4B), Color(0xFF8BFFB2)),
    NexoraTheme("Solar Flare", Color(0xFF1A1008), Color(0xFF352015), Color(0xFFFFB347), Color(0xFFCA542C), Color(0xFF8FE6A0)),
    NexoraTheme("Ice Violet", Color(0xFF10101C), Color(0xFF202238), Color(0xFFB7C7FF), Color(0xFF7C72D8), Color(0xFF79E7B4)),
    NexoraTheme("Graphite", Color(0xFF111315), Color(0xFF252A30), Color(0xFF8ED7D1), Color(0xFF526E7A), Color(0xFF80E6A7)),
    NexoraTheme("Neon Magenta", Color(0xFF16091A), Color(0xFF2B1431), Color(0xFFFF70E1), Color(0xFF9D36B5), Color(0xFF72E6A8))
)

private data class FontChoice(val name: String, val familyName: String, val style: Int = Typeface.NORMAL)
private val fontChoices = listOf(
    FontChoice("Roboto", "sans-serif"), FontChoice("Roboto Light", "sans-serif-light"),
    FontChoice("Roboto Thin", "sans-serif-thin"), FontChoice("Roboto Medium", "sans-serif-medium"),
    FontChoice("Roboto Black", "sans-serif-black"), FontChoice("Roboto Condensed", "sans-serif-condensed"),
    FontChoice("Condensed Light", "sans-serif-condensed-light"), FontChoice("Condensed Medium", "sans-serif-condensed-medium"),
    FontChoice("Small Caps", "sans-serif-smallcaps"), FontChoice("Wide Sans", "sans-serif-wide"),
    FontChoice("Rounded", "sans-serif-rounded"), FontChoice("Serif", "serif"),
    FontChoice("Serif Bold", "serif", Typeface.BOLD), FontChoice("Serif Italic", "serif", Typeface.ITALIC),
    FontChoice("Serif Bold Italic", "serif", Typeface.BOLD_ITALIC), FontChoice("Monospace", "monospace"),
    FontChoice("Monospace Bold", "monospace", Typeface.BOLD), FontChoice("Casual", "casual"),
    FontChoice("Cursive", "cursive"), FontChoice("Sans Bold", "sans-serif", Typeface.BOLD),
    FontChoice("Sans Italic", "sans-serif", Typeface.ITALIC), FontChoice("Sans Black", "sans-serif-black"),
    FontChoice("Sans Condensed Bold", "sans-serif-condensed", Typeface.BOLD),
    FontChoice("Serif Mono", "serif-monospace"), FontChoice("Default System", "sans-serif")
)
private val languageNames = listOf("English", "मराठी", "हिन्दी", "ગુજરાતી", "தமிழ்", "తెలుగు")
private val uiStyles = listOf("Pro Terminal", "Glass Studio", "Compact Desk", "Minimal Focus")
private fun appFont(choice: Int): FontFamily {
    val item = fontChoices[choice.coerceIn(0, fontChoices.lastIndex)]
    return FontFamily(Typeface.create(item.familyName, item.style))
}
private fun tr(language: Int, key: String): String {
    val translations = mapOf(
        "Settings" to listOf("Settings","सेटिंग्स","सेटिंग्स","સેટિંગ્સ","அமைப்புகள்","సెట్టింగ్‌లు"),
        "Appearance" to listOf("Appearance","दिखावट","दिखावट","દેખાવ","தோற்றம்","రూపం"),
        "Themes & Colours" to listOf("Themes & Colours","थीम और रंग","थीम और रंग","થીમ અને રંગો","தீம்கள் மற்றும் நிறங்கள்","థీమ్‌లు & రంగులు"),
        "Choose a colour theme" to listOf("Choose a colour theme","रंग थीम चुनें","रंग थीम चुनें","રંગ થીમ પસંદ કરો","வண்ணத் தீமைத் தேர்ந்தெடுக்கவும்","రంగు థీమ్ ఎంచుకోండి"),
        "Font Style" to listOf("Font Style","फ़ॉन्ट शैली","फ़ॉन्ट शैली","ફોન્ટ શૈલી","எழுத்துரு பாணி","ఫాంట్ శైలి"),
        "Choose from 25 font styles" to listOf("Choose from 25 font styles","25 फ़ॉन्ट शैलियों में से चुनें","25 फ़ॉन्ट शैलियों में से चुनें","25 ફોન્ટ શૈલીઓમાંથી પસંદ કરો","25 எழுத்துரு பாணிகளில் தேர்வு செய்யவும்","25 ఫాంట్ శైలుల్లో ఎంచుకోండి"),
        "Font Size" to listOf("Font Size","फ़ॉन्ट आकार","फ़ॉन्ट आकार","ફોન્ટ કદ","எழுத்துரு அளவு","ఫాంట్ పరిమాణం"),
        "Small" to listOf("Small","छोटा","छोटा","નાનું","சிறியது","చిన్నది"),
        "Large" to listOf("Large","बड़ा","बड़ा","મોટું","பெரியது","పెద్దది"),
        "Language" to listOf("Language","भाषा","भाषा","ભાષા","மொழி","భాష"),
        "App UI Design" to listOf("App UI Design","ऐप UI डिज़ाइन","ऐप UI डिज़ाइन","એપ UI ડિઝાઇન","செயலி UI வடிவமைப்பு","యాప్ UI డిజైన్"),
        "Select dashboard layout" to listOf("Select dashboard layout","डैशबोर्ड लेआउट चुनें","डैशबोर्ड लेआउट चुनें","ડેશબોર્ડ લેઆઉટ પસંદ કરો","டாஷ்போர்டு அமைப்பைத் தேர்ந்தெடுக்கவும்","డ్యాష్‌బోర్డ్ లేఅవుట్ ఎంచుకోండి"),
        "Saved automatically" to listOf("Saved automatically","अपने आप सेव होता है","अपने आप सेव होता है","આપમેળે સાચવાય છે","தானாகச் சேமிக்கப்படும்","ఆటోమేటిక్‌గా సేవ్ అవుతుంది"),
        "Market Overview" to listOf("Market Overview","बाज़ार अवलोकन","बाज़ार अवलोकन","બજાર ઝલક","சந்தை மேலோட்டம்","మార్కెట్ అవలోకనం"),
        "Technical Indicators" to listOf("Technical Indicators","तकनीकी संकेतक","तकनीकी संकेतक","ટેકનિકલ સૂચકો","தொழில்நுட்பக் குறியீடுகள்","సాంకేతిక సూచికలు"),
        "Price Action" to listOf("Price Action","प्राइस एक्शन","प्राइस एक्शन","પ્રાઇસ એક્શન","விலை நடவடிக்கை","ధర చర్య"),
        "AI Signal Center" to listOf("AI Signal Center","AI सिग्नल सेंटर","AI सिग्नल सेंटर","AI સિગ્નલ સેન્ટર","AI சிக்னல் மையம்","AI సిగ్నల్ కేంద్రం"),
        "Home" to listOf("Home","होम","होम","હોમ","முகப்பு","హోమ్"),
        "Markets" to listOf("Markets","बाज़ार","बाज़ार","બજારો","சந்தைகள்","మార్కెట్లు"),
        "AI Lab" to listOf("AI Lab","AI लैब","AI लैब","AI લેબ","AI ஆய்வகம்","AI ల్యాబ్"),
        "Reports" to listOf("Reports","रिपोर्ट","रिपोर्ट","રિપોર્ટ્સ","அறிக்கைகள்","నివేదికలు")
    )
    return translations[key]?.getOrNull(language) ?: key
}

class MainActivity : FragmentActivity() {
    val feedStatusState = mutableStateOf("CONNECTING")
    private var marketFeedBound = false
    private var marketFeedService: MarketDataForegroundService? = null
    private var webSocketFeed: UpstoxWebSocketMarketDataFeed? = null
    private var readOnlyMarketApi: UpstoxReadOnlyMarketApi? = null
    val indianIndexQuotesState = mutableStateOf<List<IndianIndexQuote>>(emptyList())
    val niftyOptionChainState = mutableStateOf<NiftyOptionChainFeedSnapshot?>(null)
    val auxiliaryMarketStatusState = mutableStateOf("AUXILIARY FEEDS CONNECTING")
    private val marketFeedListener = object : MarketDataFeed.Listener {
        override fun onStatusChanged(status: FeedConnectionState, message: String?) {
            runOnUiThread {
                feedStatusState.value = message ?: status.name
                if (status != FeedConnectionState.LIVE && !CentralMarketHub.isWebSocketFresh()) {
                    CentralMarketHub.invalidateFeed(message ?: status.name)
                }
            }
        }
        override fun onSnapshot(snapshot: MarketDataSnapshot) {
            runOnUiThread {
                if (snapshot.isStale) {
                    updateNiftyQuoteFromCandleHistory(snapshot)
                    val staleFive = snapshot.fiveMinuteCandles.map { NexoraMarketCandle(it.timestampMillis, it.open, it.high, it.low, it.close, it.volume) }
                    val staleOne = snapshot.oneMinuteCandles.map { NexoraMarketCandle(it.timestampMillis, it.open, it.high, it.low, it.close, it.volume) }
                    CentralMarketHub.publishCachedCandles("NIFTY 50", "5m", staleFive)
                    CentralMarketHub.publishCachedCandles("NIFTY 50", "1m", staleOne)
                    if (!CentralMarketHub.isWebSocketFresh()) {
                        CentralMarketHub.invalidateFeed(snapshot.staleReason ?: "STALE MARKET DATA")
                    }
                    feedStatusState.value = snapshot.staleReason ?: "STALE MARKET DATA"
                    return@runOnUiThread
                }
                updateNiftyQuoteFromCandleHistory(snapshot)
                val five = snapshot.fiveMinuteCandles.map { NexoraMarketCandle(it.timestampMillis, it.open, it.high, it.low, it.close, it.volume) }
                val one = snapshot.oneMinuteCandles.map { NexoraMarketCandle(it.timestampMillis, it.open, it.high, it.low, it.close, it.volume) }
                CentralMarketHub.publishVerifiedCandles("NIFTY 50", "5m", five, snapshot.receivedAtMillis, true)
                CentralMarketHub.publishVerifiedCandles("NIFTY 50", "1m", one, snapshot.receivedAtMillis, true)
            }
        }
    }
    private val marketFeedConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val service = (binder as? MarketDataForegroundService.LocalBinder)?.getService() ?: return
            marketFeedService = service
            service.connect(marketFeedListener)
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            marketFeedService = null
            feedStatusState.value = "RECONNECTING"
            CentralMarketHub.invalidateFeed("MARKET FEED SERVICE DISCONNECTED")
        }
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, MarketDataForegroundService::class.java)
        ContextCompat.startForegroundService(this, intent)
        marketFeedBound = bindService(intent, marketFeedConnection, Context.BIND_AUTO_CREATE)
        webSocketFeed?.close()
        webSocketFeed = UpstoxWebSocketMarketDataFeed(
            onStatus = { status -> runOnUiThread { CentralMarketHub.updateWebSocketStatus(status) } },
            onVerifiedTick = { instrumentKey, price, exchangeTime, receivedAt ->
                runOnUiThread {
                    val matchingIndex = indianIndexQuotesState.value.firstOrNull { it.instrumentKey == instrumentKey }
                    val indexName = matchingIndex?.name ?: if (instrumentKey == "NSE_INDEX|Nifty 50") "NIFTY 50" else null
                    if (indexName != null) {
                        CentralMarketHub.publishRealtimeTick(indexName, price, exchangeTime, receivedAt)
                    }
                    indianIndexQuotesState.value = indianIndexQuotesState.value.map { quote ->
                        if (quote.instrumentKey == instrumentKey) quote.copy(
                            ltp = price, exchangeTimeMs = exchangeTime, verified = true
                        ) else quote
                    }
                    niftyOptionChainState.value?.let { chain ->
                        var optionTickMatched = false
                        val updatedRows = chain.rows.map { row ->
                            when (instrumentKey) {
                                row.callInstrumentKey -> { optionTickMatched = true; row.copy(callLtp = price, lastTradeAtMs = exchangeTime) }
                                row.putInstrumentKey -> { optionTickMatched = true; row.copy(putLtp = price, lastTradeAtMs = exchangeTime) }
                                else -> row
                            }
                        }
                        if (optionTickMatched) niftyOptionChainState.value = chain.copy(rows = updatedRows, receivedAtMs = receivedAt, verified = true)
                    }
                }
            }
        ).also { it.connect() }
        readOnlyMarketApi?.close()
        readOnlyMarketApi = UpstoxReadOnlyMarketApi(
            onIndices = { quotes -> runOnUiThread {
                val mergedQuotes = mergeWithCachedIndexQuotes(quotes)
                indianIndexQuotesState.value = mergedQuotes
                persistLastIndexQuotes(mergedQuotes)
            } },
            onOptionChain = { chain -> runOnUiThread { niftyOptionChainState.value = chain } },
            onStatus = { status -> runOnUiThread { auxiliaryMarketStatusState.value = status } }
        ).also { it.start() }
    }
    override fun onStop() {
        readOnlyMarketApi?.close()
        readOnlyMarketApi = null
        webSocketFeed?.close()
        webSocketFeed = null
        marketFeedService?.disconnect()
        marketFeedService = null
        if (marketFeedBound) {
            unbindService(marketFeedConnection)
            marketFeedBound = false
        }
        super.onStop()
    }

    private fun cachedIndexQuotes(): List<IndianIndexQuote> {
        val raw = getSharedPreferences("mgrow_last_market_data", Context.MODE_PRIVATE)
            .getString("index_quotes", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val ltp = item.optDouble("ltp", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                    val high = item.optDouble("day_high", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                    val low = item.optDouble("day_low", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                    val volumeValue = item.optLong("volume", -1L).takeIf { it > 0L }
                    val exchangeTime = item.optLong("exchange_time_ms", -1L).takeIf { it > 0L }
                    if (ltp != null || high != null || low != null || volumeValue != null) {
                        add(IndianIndexQuote(
                            name = item.optString("name"),
                            instrumentKey = item.optString("instrument_key"),
                            ltp = ltp,
                            netChange = item.optDouble("net_change", Double.NaN).takeIf { it.isFinite() },
                            dayHigh = high,
                            dayLow = low,
                            volume = volumeValue,
                            exchangeTimeMs = exchangeTime,
                            verified = false
                        ))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun mergeWithCachedIndexQuotes(incoming: List<IndianIndexQuote>): List<IndianIndexQuote> {
        val previous = (indianIndexQuotesState.value + cachedIndexQuotes()).associateBy { it.name }
        return incoming.map { quote ->
            val old = previous[quote.name]
            quote.copy(
                ltp = quote.ltp ?: old?.ltp,
                netChange = quote.netChange ?: old?.netChange,
                dayHigh = quote.dayHigh ?: old?.dayHigh,
                dayLow = quote.dayLow ?: old?.dayLow,
                volume = quote.volume ?: old?.volume,
                exchangeTimeMs = quote.exchangeTimeMs ?: old?.exchangeTimeMs
            )
        }.ifEmpty { previous.values.toList() }
    }

    private fun updateNiftyQuoteFromCandleHistory(snapshot: MarketDataSnapshot) {
        val candles = snapshot.fiveMinuteCandles
        if (candles.isEmpty()) return
        val candleHigh = candles.maxOfOrNull { it.high }?.takeIf { it.isFinite() && it > 0.0 }
        val candleLow = candles.minOfOrNull { it.low }?.takeIf { it.isFinite() && it > 0.0 }
        val candleVolume = candles.sumOf { it.volume.coerceAtLeast(0.0) }.toLong().takeIf { it > 0L }
        val lastCandle = candles.maxByOrNull { it.timestampMillis } ?: return
        val previous = (indianIndexQuotesState.value + cachedIndexQuotes())
            .firstOrNull { it.name == "NIFTY 50" }
        val updated = (previous ?: IndianIndexQuote(
            name = "NIFTY 50",
            instrumentKey = "NSE_INDEX|Nifty 50",
            ltp = null,
            netChange = null,
            exchangeTimeMs = null,
            verified = false
        )).copy(
            ltp = previous?.ltp ?: lastCandle.close,
            dayHigh = previous?.dayHigh ?: snapshot.dayHigh ?: candleHigh,
            dayLow = previous?.dayLow ?: snapshot.dayLow ?: candleLow,
            volume = previous?.volume?.takeIf { it > 0L } ?: candleVolume,
            exchangeTimeMs = previous?.exchangeTimeMs ?: (lastCandle.timestampMillis + 300_000L),
            verified = false
        )
        val merged = (indianIndexQuotesState.value.filterNot { it.name == "NIFTY 50" } + updated)
        indianIndexQuotesState.value = merged
        persistLastIndexQuotes(merged)
    }

    private fun persistLastIndexQuotes(quotes: List<IndianIndexQuote>) {
        val array = JSONArray()
        quotes.forEach { quote ->
            if (quote.ltp == null && quote.dayHigh == null && quote.dayLow == null && quote.volume == null) return@forEach
            array.put(JSONObject().apply {
                put("name", quote.name)
                put("instrument_key", quote.instrumentKey)
                put("ltp", quote.ltp ?: JSONObject.NULL)
                put("net_change", quote.netChange ?: JSONObject.NULL)
                put("day_high", quote.dayHigh ?: JSONObject.NULL)
                put("day_low", quote.dayLow ?: JSONObject.NULL)
                put("volume", quote.volume ?: JSONObject.NULL)
                put("exchange_time_ms", quote.exchangeTimeMs ?: JSONObject.NULL)
            })
        }
        if (array.length() > 0) {
            getSharedPreferences("mgrow_last_market_data", Context.MODE_PRIVATE)
                .edit().putString("index_quotes", array.toString()).apply()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        indianIndexQuotesState.value = cachedIndexQuotes()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("nexora_alerts", "NEXORA Alerts", NotificationManager.IMPORTANCE_DEFAULT)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        setContent { MaterialTheme { NexoraDashboard() } }
    }
}

@Composable
private fun NexoraDashboard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexora_preferences", Context.MODE_PRIVATE) }
    var themeIndex by rememberSaveable { mutableStateOf(prefs.getInt("theme", 0).coerceIn(0, themes.lastIndex)) }
    var fontIndex by rememberSaveable { mutableStateOf(prefs.getInt("font", 0).coerceIn(0, fontChoices.lastIndex)) }
    var fontScale by rememberSaveable { mutableStateOf(prefs.getFloat("font_scale", 1f).coerceIn(.8f, 1.4f)) }
    var language by rememberSaveable { mutableStateOf(prefs.getInt("language", 0).coerceIn(0, 5)) }
    var uiStyle by rememberSaveable { mutableStateOf(prefs.getInt("ui_style", 0).coerceIn(0, uiStyles.lastIndex)) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var fingerprintEnabled by rememberSaveable { mutableStateOf(prefs.getBoolean("fingerprint_enabled", false)) }
    var notificationsEnabled by rememberSaveable { mutableStateOf(prefs.getBoolean("notifications_enabled", false)) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsEnabled = granted
        prefs.edit().putBoolean("notifications_enabled", granted).apply()
        if (!granted) Toast.makeText(context, "Notification permission was not granted", Toast.LENGTH_SHORT).show()
    }
    val biometricAvailable = remember {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }
    val biometricExecutor = remember { ContextCompat.getMainExecutor(context) }
    val biometricPrompt = remember {
        BiometricPrompt(context as FragmentActivity, biometricExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                fingerprintEnabled = true
                prefs.edit().putBoolean("fingerprint_enabled", true).apply()
                Toast.makeText(context, "Fingerprint lock enabled", Toast.LENGTH_SHORT).show()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                Toast.makeText(context, errString, Toast.LENGTH_SHORT).show()
            }
        })
    }
    var currentDateTime by remember { mutableStateOf(SimpleDateFormat("dd MMM yyyy  HH:mm:ss", Locale.getDefault()).format(Date())) }
    LaunchedEffect(Unit) { while (true) { currentDateTime = SimpleDateFormat("dd MMM yyyy  HH:mm:ss", Locale.getDefault()).format(Date()); delay(1000) } }
    var timeframe by rememberSaveable { mutableStateOf("5m") }
    val marketIndices = listOf("NIFTY 50", "NIFTY BANK", "NIFTY FINANCIAL SERVICES", "NIFTY MIDCAP SELECT", "NIFTY NEXT 50", "SENSEX", "BANKEX", "NIFTY IT", "NIFTY AUTO", "NIFTY PHARMA")
    var selectedMarketIndex by rememberSaveable { mutableStateOf(prefs.getString("selected_market_index", "NIFTY 50") ?: "NIFTY 50") }
    val centralSnapshot by CentralMarketHub.state.collectAsState()
    var freshnessNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(250L)
            val now = System.currentTimeMillis()
            freshnessNowMs = now
            val snapshot = CentralMarketHub.state.value
            if (snapshot.feedVerified && !CentralMarketHub.isWebSocketFresh(now)) {
                CentralMarketHub.invalidateFeed("STALE MARKET DATA")
                if (snapshot.webSocketStatus.startsWith("LIVE")) {
                    CentralMarketHub.updateWebSocketStatus("STALE • WAITING FOR FRESH UPSTOX TICK")
                }
            }
        }
    }
    LaunchedEffect(selectedMarketIndex, timeframe) {
        CentralMarketHub.select(selectedMarketIndex, timeframe)
    }
    val activeAnalysis = centralSnapshot.analyses["$selectedMarketIndex|$timeframe"]
    // LIVE is allowed only while a real Upstox WebSocket tick remains fresh.
    val verifiedRealtimeLive = centralSnapshot.feedVerified && CentralMarketHub.isWebSocketFresh(freshnessNowMs)
    val analysisReady = activeAnalysis?.isValid == true && verifiedRealtimeLive
    val activeCandles = centralSnapshot.candlesByKey["$selectedMarketIndex|$timeframe"].orEmpty()
    val mainActivity = context as MainActivity
    val feedStatus by mainActivity.feedStatusState
    val indexQuotes by mainActivity.indianIndexQuotesState
    val optionChain by mainActivity.niftyOptionChainState
    val auxiliaryMarketStatus by mainActivity.auxiliaryMarketStatusState
    val indexQuoteByName = indexQuotes.associateBy { it.name }
    val activeEngineBundle = centralSnapshot.engineResults[selectedMarketIndex]

    // Route the already-received read-only option-chain snapshot into central analysis.
    // This consumes UI state only; it does not change any feed, socket, or API connection.
    LaunchedEffect(optionChain, centralSnapshot.lastRealtimeTickAtMs) {
        val chain = optionChain
        val spot = centralSnapshot.latestRealtimePrice
        val fresh = chain?.verified == true && chain.receivedAtMs > 0L &&
            System.currentTimeMillis() - chain.receivedAtMs in 0..300_000L &&
            spot != null && spot.isFinite() && spot > 0.0 &&
            CentralMarketHub.isWebSocketFresh()
        if (fresh && chain != null && spot != null) {
            val strikes = chain.rows.map { row ->
                OptionChainStrike(
                    strike = row.strike,
                    callOi = row.callOi?.toDouble(),
                    callOiChange = null,
                    callVolume = row.callVolume?.toDouble(),
                    callLtp = row.callLtp,
                    putOi = row.putOi?.toDouble(),
                    putOiChange = null,
                    putVolume = row.putVolume?.toDouble(),
                    putLtp = row.putLtp
                )
            }
            val callTotal = strikes.sumOf { it.callOi ?: 0.0 }
            val putTotal = strikes.sumOf { it.putOi ?: 0.0 }
            val analysis = OptionChainAnalysis(
                strikes = strikes,
                totalCallOi = callTotal,
                totalPutOi = putTotal,
                pcr = if (callTotal > 0.0) putTotal / callTotal else null,
                maxCallOiStrike = strikes.filter { it.callOi != null }.maxByOrNull { it.callOi!! }?.strike,
                maxPutOiStrike = strikes.filter { it.putOi != null }.maxByOrNull { it.putOi!! }?.strike,
                maxCallAdditionStrike = null,
                maxPutAdditionStrike = null,
                totalRows = strikes.size,
                warnings = emptyList()
            )
            CentralMarketHub.updateOptionChainSnapshot(OptionChainSnapshot(analysis, chain.receivedAtMs, spot))
        } else {
            CentralMarketHub.updateOptionChainSnapshot(null)
        }
    }

    if (selectedMarketIndex !in marketIndices) selectedMarketIndex = "NIFTY 50"
    var selectedTab by rememberSaveable { mutableStateOf("Home") }
    var featureSearch by rememberSaveable { mutableStateOf("") }
    val featureDestinations = listOf(
        "Live Chart" to "Home", "Candlestick Chart" to "Home", "Timeframes" to "Home",
        "Technical Indicators" to "Indicators", "VWAP" to "Indicators", "EMA 9" to "Indicators",
        "EMA 21" to "Indicators", "RSI" to "Indicators", "AI Risk Meter" to "AI Lab",
        "Market Sentiment" to "AI Lab", "Live Chart" to "Price Action", "Candlestick Chart" to "Price Action", "Timeframes" to "Price Action", "Indian Indices" to "Markets", "Options Chain" to "Markets", "Manual Trade Journal" to "Reports",
        "AI Signal History" to "Reports", "Excel Testing Lab" to "Reports",
        "Notifications" to "Settings", "Themes" to "Settings", "Language" to "Settings"
    )
    val matchingFeatures = if (featureSearch.isBlank()) emptyList() else
        featureDestinations.filter { it.first.contains(featureSearch.trim(), ignoreCase = true) }
    val indianIndices = listOf("NIFTY 50", "NIFTY BANK", "NIFTY FINANCIAL SERVICES", "NIFTY MIDCAP SELECT", "NIFTY NEXT 50", "SENSEX", "BANKEX", "NIFTY IT", "NIFTY AUTO", "NIFTY PHARMA")
    val t = themes[themeIndex]
    val compact = uiStyle == 2
    val tabs = listOf("Home", "Price Action", "Indicators", "Markets", "AI Lab", "Reports", "Settings")
    val density = LocalDensity.current
    val selectedFont = appFont(fontIndex)
    val baseTypography = MaterialTheme.typography
    val selectedTypography = baseTypography.copy(
        displayLarge = baseTypography.displayLarge.copy(fontFamily = selectedFont),
        displayMedium = baseTypography.displayMedium.copy(fontFamily = selectedFont),
        displaySmall = baseTypography.displaySmall.copy(fontFamily = selectedFont),
        headlineLarge = baseTypography.headlineLarge.copy(fontFamily = selectedFont),
        headlineMedium = baseTypography.headlineMedium.copy(fontFamily = selectedFont),
        headlineSmall = baseTypography.headlineSmall.copy(fontFamily = selectedFont),
        titleLarge = baseTypography.titleLarge.copy(fontFamily = selectedFont),
        titleMedium = baseTypography.titleMedium.copy(fontFamily = selectedFont),
        titleSmall = baseTypography.titleSmall.copy(fontFamily = selectedFont),
        bodyLarge = baseTypography.bodyLarge.copy(fontFamily = selectedFont),
        bodyMedium = baseTypography.bodyMedium.copy(fontFamily = selectedFont),
        bodySmall = baseTypography.bodySmall.copy(fontFamily = selectedFont),
        labelLarge = baseTypography.labelLarge.copy(fontFamily = selectedFont),
        labelMedium = baseTypography.labelMedium.copy(fontFamily = selectedFont),
        labelSmall = baseTypography.labelSmall.copy(fontFamily = selectedFont)
    )
    CompositionLocalProvider(
        LocalTextStyle provides selectedTypography.bodyMedium,
        LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * fontScale)
    ) {
    MaterialTheme(typography = selectedTypography) {
    Surface(modifier = Modifier.fillMaxSize().statusBarsPadding(), color = if (uiStyle == 3) t.panel else t.bg) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = if (compact) 10.dp else 16.dp, vertical = 15.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 15.dp)
            ) {
                OutlinedTextField(
                    value = featureSearch,
                    onValueChange = { featureSearch = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("SEARCH FEATURES", color = MutedText, fontSize = 10.sp) },
                    placeholder = { Text("Search chart, indicators, reports, settings…", color = MutedText, fontSize = 10.sp) }
                )
                if (matchingFeatures.isNotEmpty()) {
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        matchingFeatures.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selectedTab = item.second
                                    showSettings = item.second == "Settings"
                                    featureSearch = ""
                                }.padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.first, color = Color.White, fontSize = 11.sp)
                                Text(item.second, color = t.accent, fontSize = 9.sp)
                            }
                        }
                    }
                } else if (featureSearch.isNotBlank()) {
                    Text("No matching feature found", color = MutedText, fontSize = 10.sp)
                }
                if (selectedTab == "Home") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(t.accent.copy(alpha = .16f)).border(1.dp, t.accent.copy(alpha = .7f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Image(painter = painterResource(id = R.drawable.ic_mgrow), contentDescription = "NEXORA AI logo", modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("NEXORA", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("AI MARKET INTELLIGENCE", color = t.accent, fontSize = 8.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val verifiedLive = verifiedRealtimeLive
                            Box(Modifier.size(7.dp).clip(CircleShape).background(if (verifiedLive) t.positive else Color(0xFFFFB85C)))
                            Spacer(Modifier.width(5.dp))
                            Text(if (verifiedLive) "LIVE" else "NOT LIVE", color = if (verifiedLive) t.positive else Color(0xFFFFB85C), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        // Never expose a raw transport status such as "LIVE" here:
                        // the only LIVE label is gated by a fresh, verified WebSocket tick.
                        Text(if (verifiedRealtimeLive) "VERIFIED TICKS" else "FEED NOT VERIFIED", color = MutedText, fontSize = 7.sp)
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(tr(language, "Market Overview"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .5.sp)
                        Text("Your trading intelligence cockpit", color = MutedText, fontSize = 10.sp)
                    }
                    Box(Modifier.clip(RoundedCornerShape(9.dp)).background(t.panel).border(1.dp, t.accent.copy(alpha = .35f), RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(currentDateTime, color = t.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }

                val overviewQuote = indexQuoteByName[selectedMarketIndex]
                val lastQuoteTime = overviewQuote?.exchangeTimeMs?.let {
                    SimpleDateFormat("dd MMM yyyy  HH:mm:ss", Locale.getDefault()).format(Date(it))
                } ?: "TIME UNAVAILABLE"
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(t.panel).border(1.dp, t.accent.copy(alpha = .65f), RoundedCornerShape(22.dp)).padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("◈", color = t.accent, fontSize = 19.sp)
                            Spacer(Modifier.width(7.dp))
                            Text(selectedMarketIndex, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(if (analysisReady) "●  ANALYSIS READY" else "●  MARKET DATA UNAVAILABLE", color = if (analysisReady) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("LAST AVAILABLE PRICE", color = MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text(overviewQuote?.ltp?.let { "%.2f".format(it) } ?: "—", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("LAST DATA TIME", color = MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text(lastQuoteTime, color = t.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (analysisReady) "UP ${activeAnalysis!!.upProbability}% / DOWN ${activeAnalysis.downProbability}%" else "UP — / DOWN —", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = .2.sp)
                            Text(if (analysisReady) activeAnalysis!!.status else "WAIT • VERIFIED LIVE FEED REQUIRED", color = MutedText, fontSize = 9.sp)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("LIVE STATUS", color = MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text(if (analysisReady) activeAnalysis!!.verdict.name else "NOT LIVE", color = if (analysisReady) t.positive else Color(0xFFFFB85C), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf(
                            "DAY HIGH" to (overviewQuote?.dayHigh?.let { "%.2f".format(it) } ?: "—"),
                            "DAY LOW" to (overviewQuote?.dayLow?.let { "%.2f".format(it) } ?: "—"),
                            "VOLUME" to (overviewQuote?.volume?.let { "%,d".format(it) } ?: "—")
                        ).forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(item.first, color = MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                Text(item.second, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    MetricCard(t, "AI MARKET BIAS", activeEngineBundle?.intelligence?.bias ?: "WAIT", t.accent, Modifier.weight(1f))
                    MetricCard(t, "RISK METER", activeEngineBundle?.risk?.let { "${it.score}/100 • ${it.band.name}" } ?: "WAIT", t.glow, Modifier.weight(1f))
                    MetricCard(t, "SENTIMENT", activeEngineBundle?.signal?.trend ?: "WAIT", t.positive, Modifier.weight(1f))
                }

                GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(tr(language, "Price Action"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp)
                            Text("$selectedMarketIndex  /  $timeframe  /  CENTRAL ENGINE", color = MutedText, fontSize = 8.sp)
                        }
                        Text(if (verifiedRealtimeLive) "LIVE CANDLES" else "STALE / NOT LIVE", color = if (verifiedRealtimeLive) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1D").forEach { tf ->
                            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (timeframe == tf) t.accent else t.bg).clickable { timeframe = tf }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(if (tf == "1D") "Daily" else tf, color = if (timeframe == tf) t.bg else MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        LiveCandlestickChart(t, activeCandles, verifiedRealtimeLive, Modifier.width(720.dp).height(175.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (verifiedRealtimeLive) "Upstox verified • $timeframe candles" else if (activeCandles.isNotEmpty()) "STALE • Last received candles (not live)" else "Waiting for verified Upstox candles", color = MutedText, fontSize = 8.sp)
                        Text(activeCandles.lastOrNull()?.let { "%.2f".format(it.close) } ?: "—", color = t.accent, fontSize = 8.sp)
                    }
                }

                GlassPanel(t, Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(language, "Technical Indicators"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            when {
                                activeAnalysis?.isValid == true && verifiedRealtimeLive -> "ENGINE VERIFIED"
                                activeAnalysis?.status == "STALE INDICATORS • NOT LIVE" -> "STALE INDICATORS • NOT LIVE"
                                else -> "WAITING FOR VERIFIED DATA"
                            },
                            color = if (activeAnalysis?.isValid == true && verifiedRealtimeLive) t.positive else Color(0xFFFFB85C),
                            fontSize = 8.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    listOf(
                        listOf("VWAP" to activeAnalysis?.vwap, "EMA 9" to activeAnalysis?.ema9, "EMA 21" to activeAnalysis?.ema21),
                        listOf("RSI 14" to activeAnalysis?.rsi14, "MACD" to activeAnalysis?.macd, "SUPERTREND" to activeAnalysis?.supertrend)
                    ).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { item ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(t.bg).border(1.dp, t.accent.copy(alpha = .22f), RoundedCornerShape(11.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.first, color = t.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(item.second?.let { "%.2f".format(it) } ?: "— —", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                    Text(
                                        if (activeAnalysis?.isValid == true && verifiedRealtimeLive) "VERIFIED LIVE"
                                        else if (activeAnalysis?.status == "STALE INDICATORS • NOT LIVE") "STALE • REFERENCE ONLY"
                                        else "NO VERIFIED FEED",
                                        color = MutedText, fontSize = 7.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("NEXORA AI ENGINE", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Signal intelligence & market context", color = MutedText, fontSize = 9.sp)
                    }
                    Text("✧", color = t.accent, fontSize = 25.sp)
                }
                GlassPanel(t, Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr(language, "AI Signal Center"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(if (activeAnalysis?.isValid == true && verifiedRealtimeLive) "CENTRAL ENGINE • LIVE" else "WAITING / NOT LIVE", color = if (activeAnalysis?.isValid == true && verifiedRealtimeLive) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(if (activeAnalysis?.isValid == true && verifiedRealtimeLive) activeAnalysis.verdict.name else "WAIT • VERIFIED DATA REQUIRED", color = t.accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Text(if (activeAnalysis?.isValid == true && verifiedRealtimeLive) "UP ${activeAnalysis.upProbability}%  •  DOWN ${activeAnalysis.downProbability}%  •  Trend score ${activeAnalysis.trendScore}" else "No signal is published until the selected timeframe has fresh, verified candles and the central engine validates the data.", color = MutedText, fontSize = 10.sp)
                    Text("Analysis only • Read-only • No order execution", color = MutedText, fontSize = 8.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf("OPTIONS CHAIN" to "⌘", "ALERT CENTER" to "♧").forEach { item ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(t.panel).border(1.dp, t.accent.copy(alpha = .35f), RoundedCornerShape(15.dp)).clickable { selectedTab = if (item.first == "OPTIONS CHAIN") "Markets" else "AI Lab" }.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(item.second, color = t.accent, fontSize = 22.sp)
                            Text(item.first, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("Coming in next module", color = MutedText, fontSize = 8.sp)
                        }
                    }
                }



                } else if (selectedTab == "Price Action") {
                    Text("PRICE ACTION WORKSPACE", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("$selectedMarketIndex • Candlesticks • Multi-timeframe view", color = MutedText, fontSize = 10.sp)
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("LIVE PRICE CHART", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(if (verifiedRealtimeLive && selectedMarketIndex == "NIFTY 50") "LIVE" else "NOT LIVE", color = if (verifiedRealtimeLive && selectedMarketIndex == "NIFTY 50") t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1D").forEach { tf ->
                                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (timeframe == tf) t.accent else t.bg).clickable { timeframe = tf }.padding(horizontal = 11.dp, vertical = 8.dp)) {
                                    Text(if (tf == "1D") "Daily" else tf, color = if (timeframe == tf) t.bg else MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            LiveCandlestickChart(t, activeCandles, verifiedRealtimeLive && selectedMarketIndex == "NIFTY 50", Modifier.width(720.dp).height(220.dp))
                        }
                        Text(if (verifiedRealtimeLive && selectedMarketIndex == "NIFTY 50") "Verified Upstox $timeframe candles" else if (activeCandles.isNotEmpty()) "STALE DATA • NOT LIVE" else "Waiting for verified candles", color = MutedText, fontSize = 8.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("PRICE STRUCTURE", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Candlestick • Breakout • Breakdown • Retest • Support / Resistance", color = Color.White, fontSize = 10.sp)
                        Text("Pattern analysis is displayed only when the central engine has valid market data.", color = MutedText, fontSize = 9.sp)
                    }
                } else if (selectedTab == "Indicators") {
                    Text("TECHNICAL INDICATORS", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("$selectedMarketIndex • $timeframe • Central analysis engine", color = MutedText, fontSize = 10.sp)
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("INDICATOR STATUS", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(if (activeAnalysis?.isValid == true && verifiedRealtimeLive) "VERIFIED" else "WAITING FOR LIVE DATA", color = if (activeAnalysis?.isValid == true && verifiedRealtimeLive) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Values are shown from the existing central analysis snapshot. No separate or synthetic calculations are used here.", color = MutedText, fontSize = 9.sp)
                    }
                    listOf(
                        "VWAP" to activeAnalysis?.vwap,
                        "EMA 9" to activeAnalysis?.ema9,
                        "EMA 21" to activeAnalysis?.ema21,
                        "RSI 14" to activeAnalysis?.rsi14,
                        "MACD" to activeAnalysis?.macd,
                        "SUPERTREND" to activeAnalysis?.supertrend
                    ).chunked(2).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { item ->
                                GlassPanel(t, Modifier.weight(1f), uiStyle) {
                                    Text(item.first, color = t.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text(item.second?.let { "%.2f".format(it) } ?: "— —", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text(if (activeAnalysis?.isValid == true && verifiedRealtimeLive) "VERIFIED LIVE ANALYSIS" else "NO VERIFIED LIVE VALUE", color = MutedText, fontSize = 7.sp)
                                }
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("INDICATOR INTERPRETATION", color = t.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("VWAP • Intraday volume-weighted reference", color = Color.White, fontSize = 9.sp)
                        Text("EMA 9 / EMA 21 • Short-term trend relationship", color = Color.White, fontSize = 9.sp)
                        Text("RSI 14 • Momentum strength", color = Color.White, fontSize = 9.sp)
                        Text("MACD / Supertrend • Trend and momentum confirmation", color = Color.White, fontSize = 9.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("CENTRAL INTELLIGENCE INDICATORS", color = t.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("ADX: ${activeEngineBundle?.intelligence?.adx?.let { "%.1f".format(it) } ?: "—"}", color = Color.White, fontSize = 10.sp)
                        Text("Market bias: ${activeEngineBundle?.intelligence?.bias ?: "WAIT"} • MACD: ${activeEngineBundle?.intelligence?.macd ?: "—"} • Supertrend: ${activeEngineBundle?.intelligence?.supertrend ?: "—"}", color = Color.White, fontSize = 9.sp)
                        Text("Volume confirmation: ${activeEngineBundle?.intelligence?.volumeStatus ?: "WAIT"}", color = MutedText, fontSize = 9.sp)
                        Text("Breakout / structure: ${activeEngineBundle?.intelligence?.breakoutStatus ?: "WAIT"}", color = MutedText, fontSize = 9.sp)
                        Text("Signal engine: ${activeEngineBundle?.signal?.bias?.name ?: "WAIT"} • ${activeEngineBundle?.signal?.trend ?: "Insufficient verified candles"}", color = Color.White, fontSize = 9.sp)
                    }
                } else if (selectedTab == "Markets") {
                    Text("INDIAN INDICES", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("NSE & BSE market watch • Select an index", color = MutedText, fontSize = 10.sp)
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("INDEX WATCHLIST", color = t.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        marketIndices.chunked(2).forEach { rowIndices ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowIndices.forEach { indexName ->
                                    val active = selectedMarketIndex == indexName
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                        .background(if (active) t.accent.copy(alpha = .18f) else t.bg)
                                        .border(if (active) 1.5.dp else 1.dp, if (active) t.accent else t.accent.copy(alpha = .25f), RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedMarketIndex = indexName
                                            prefs.edit().putString("selected_market_index", indexName).apply()
                                        }.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(indexName, color = if (active) t.accent else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(if (active) "SELECTED" else "SELECT", color = MutedText, fontSize = 7.sp)
                                    }
                                }
                            }
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("INDIAN INDICES WATCHLIST", color = t.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("NSE & BSE indices • only verified feeds show LIVE", color = MutedText, fontSize = 9.sp)
                        indianIndices.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { indexName ->
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                            .background(if (selectedMarketIndex == indexName) t.accent.copy(alpha = .12f) else t.bg)
                                            .border(if (selectedMarketIndex == indexName) 1.5.dp else 1.dp, if (selectedMarketIndex == indexName) t.accent else t.accent.copy(alpha = .22f), RoundedCornerShape(9.dp))
                                            .clickable {
                                                selectedMarketIndex = indexName
                                                prefs.edit().putString("selected_market_index", indexName).apply()
                                            }
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(indexName, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        val quote = indexQuoteByName[indexName]
                                        val quoteFresh = quote?.verified == true && quote.ltp != null &&
                                            quote.exchangeTimeMs?.let { System.currentTimeMillis() - it in -5_000L..60_000L } == true
                                        Text(if (quoteFresh) "LIVE VERIFIED" else if (quote?.ltp != null) "STALE • NOT LIVE" else "FEED NOT CONNECTED", color = if (quoteFresh) t.positive else Color(0xFFFFB85C), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                        Text(quote?.ltp?.takeIf { quoteFresh }?.let { "%.2f".format(it) } ?: "—", color = if (quoteFresh) Color.White else MutedText, fontSize = 14.sp)
                                        Text(quote?.netChange?.takeIf { quoteFresh }?.let { "%+.2f".format(it) } ?: "", color = if ((quote?.netChange ?: 0.0) >= 0.0) t.positive else Color(0xFFFFB85C), fontSize = 8.sp)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("LIVE CANDLESTICK CHART", color = t.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("NIFTY 50 WebSocket ticks only • other indices require their own verified feed", color = MutedText, fontSize = 8.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1D").forEach { tf ->
                                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (timeframe == tf) t.accent else t.bg).clickable { timeframe = tf }.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(if (tf == "1D") "Daily" else tf, color = if (timeframe == tf) t.bg else MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            LiveCandlestickChart(t, activeCandles, verifiedRealtimeLive && selectedMarketIndex == "NIFTY 50", Modifier.width(720.dp).height(190.dp))
                        }
                        Text(if (selectedMarketIndex == "NIFTY 50" && verifiedRealtimeLive) "WEBSOCKET LIVE • VERIFIED TICKS" else if (selectedMarketIndex == "NIFTY 50") "WAITING FOR VERIFIED LIVE TICKS" else "FEED NOT CONNECTED • NOT LIVE", color = if (selectedMarketIndex == "NIFTY 50" && verifiedRealtimeLive) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("NIFTY 50 OPTION CHAIN • READ ONLY", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Expiry: ${optionChain?.expiry ?: "—"} • ${auxiliaryMarketStatus}", color = MutedText, fontSize = 8.sp)
                        Text(if (optionChain?.verified == true) "FRESH OPTION TRADES VERIFIED" else "OPTION CHAIN SNAPSHOT • LIVE NOT VERIFIED", color = if (optionChain?.verified == true) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("CE OI", "CE LTP", "STRIKE", "PE LTP", "PE OI").forEach { Text(it, color = MutedText, fontSize = 8.sp, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center) }
                        }
                        val optionRows = optionChain?.rows.orEmpty()
                        val spot = activeCandles.lastOrNull()?.close
                        val visibleRows = if (spot != null && optionRows.isNotEmpty()) optionRows.sortedBy { kotlin.math.abs(it.strike - spot) }.take(15).sortedBy { it.strike } else optionRows.take(15)
                        if (visibleRows.isEmpty()) {
                            Text("Waiting for Upstox option-chain response", color = MutedText, fontSize = 9.sp)
                        } else {
                            visibleRows.forEach { row ->
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.callOi?.toString() ?: "—", color = MutedText, fontSize = 8.sp, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center)
                                    Text(row.callLtp?.let { "%.2f".format(it) } ?: "—", color = t.positive, fontSize = 8.sp, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center)
                                    Text("%.0f".format(row.strike), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center)
                                    Text(row.putLtp?.let { "%.2f".format(it) } ?: "—", color = Color(0xFFFFB85C), fontSize = 8.sp, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center)
                                    Text(row.putOi?.toString() ?: "—", color = MutedText, fontSize = 8.sp, modifier = Modifier.width(62.dp), textAlign = TextAlign.Center)
                                }
                            }
                        }
                        Text("Volume / IV available from the same read-only snapshot • no orders or trade actions", color = MutedText, fontSize = 7.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(selectedMarketIndex, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(if (verifiedRealtimeLive) "LIVE" else "STALE / NOT LIVE", color = if (verifiedRealtimeLive) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(activeCandles.lastOrNull()?.let { "%.2f".format(it.close) } ?: "— — —", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
                        Text(if (verifiedRealtimeLive) "Latest verified $timeframe candle close" else "Last candle close • not confirmed live", color = MutedText, fontSize = 9.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("PRICE ACTION", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("1m", "5m").forEach { tf ->
                                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (timeframe == tf) t.accent else t.bg).clickable { timeframe = tf }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(tf, color = if (timeframe == tf) t.bg else MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            LiveCandlestickChart(t, activeCandles, verifiedRealtimeLive, Modifier.width(720.dp).height(210.dp))
                        }
                        Text(if (verifiedRealtimeLive) "Verified Upstox $timeframe candles • read-only" else if (activeCandles.isNotEmpty()) "STALE DATA • chart is not marked LIVE" else "No verified candles received yet", color = MutedText, fontSize = 8.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("TECHNICAL INDICATORS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        listOf(
                            "VWAP" to activeAnalysis?.vwap,
                            "EMA 9" to activeAnalysis?.ema9,
                            "EMA 21" to activeAnalysis?.ema21,
                            "RSI 14" to activeAnalysis?.rsi14,
                            "MACD" to activeAnalysis?.macd,
                            "SUPERTREND" to activeAnalysis?.supertrend
                        ).chunked(3).forEach { values ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                values.forEach { item -> MetricCard(t, item.first, item.second?.let { "%.2f".format(it) } ?: "Waiting for feed", t.accent, Modifier.weight(1f)) }
                            }
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("$selectedMarketIndex OPTIONS WORKSPACE", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Index-specific option chain and Greeks — awaiting verified market data integration.", color = MutedText, fontSize = 10.sp)
                    }
                } else if (selectedTab == "AI Lab") {
                    Text("NEXORA CENTRAL SMART AI", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Selected index: $selectedMarketIndex", color = t.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("One analysis engine • One shared market verdict • Read-only", color = MutedText, fontSize = 10.sp)
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("CENTRAL ENGINE STATUS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(if (activeAnalysis?.isValid == true) "ENGINE ACTIVE" else "WAITING FOR VERIFIED FEED", color = if (activeAnalysis?.isValid == true) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(activeAnalysis?.status ?: "No probabilities or verdict are shown until fresh, verified OHLCV candles reach the engine.", color = MutedText, fontSize = 9.sp)
                        Text("UPSTOX WEBSOCKET • ${centralSnapshot.webSocketStatus}", color = if (centralSnapshot.webSocketStatus.startsWith("LIVE")) t.positive else MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        centralSnapshot.latestRealtimePrice?.let { price ->
                            Text("REAL-TIME NIFTY • %.2f".format(price), color = t.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("NEXT CANDLE PROBABILITY", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard(t, "UP", activeAnalysis?.upProbability?.let { "$it %" } ?: "— %", t.positive, Modifier.weight(1f))
                            MetricCard(t, "DOWN", activeAnalysis?.downProbability?.let { "$it %" } ?: "— %", Color(0xFFFF6B7A), Modifier.weight(1f))
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("SMART SCALPING MODE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Text("5-MIN • RULE-BASED", color = t.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(activeAnalysis?.scalping?.direction?.name ?: "WAIT • LIVE FEED REQUIRED", color = if (activeAnalysis?.scalping?.direction != null && activeAnalysis.scalping.direction != MarketVerdict.WAIT) t.positive else Color(0xFFFFB85C), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text(activeAnalysis?.scalping?.let { "Setup quality: ${it.setupQuality}%   |   Confirmations: ${it.confirmations} / ${it.totalChecks}" } ?: "Setup quality: —   |   Confirmations: — / 7", color = MutedText, fontSize = 9.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            MetricCard(t, "ENTRY", activeAnalysis?.scalping?.entry?.let { "%.2f".format(it) } ?: "—", t.accent, Modifier.weight(1f))
                            MetricCard(t, "STOP LOSS", activeAnalysis?.scalping?.stopLoss?.let { "%.2f".format(it) } ?: "—", Color(0xFFFF6B7A), Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            MetricCard(t, "TARGET 1", activeAnalysis?.scalping?.target1?.let { "%.2f".format(it) } ?: "—", t.positive, Modifier.weight(1f))
                            MetricCard(t, "TARGET 2", activeAnalysis?.scalping?.target2?.let { "%.2f".format(it) } ?: "—", t.positive, Modifier.weight(1f))
                        }
                        Text("Entry only after candle close + retest. Levels will remain hidden until verified fresh candles are connected. Analysis only — no order execution.", color = MutedText, fontSize = 9.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("MARKET VERDICT", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(activeAnalysis?.verdict?.name ?: "WAIT • FEED NOT CONNECTED", color = if (activeAnalysis?.isValid == true) t.positive else Color(0xFFFFB85C), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text("BUY CE / BUY PE is considered only after the central calculation passes its confidence threshold. This is analysis only; no orders are placed.", color = MutedText, fontSize = 9.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("SUPPORT & RESISTANCE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard(t, "SUPPORT", activeAnalysis?.support?.let { "%.2f".format(it) } ?: "—", t.positive, Modifier.weight(1f))
                            MetricCard(t, "RESISTANCE", activeAnalysis?.resistance?.let { "%.2f".format(it) } ?: "—", Color(0xFFFF6B7A), Modifier.weight(1f))
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("BREAKOUT / BREAKDOWN / FAKE BREAKOUT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetricCard(t, "BREAKOUT", activeAnalysis?.breakoutProbability?.let { "$it %" } ?: "— %", t.positive, Modifier.weight(1f))
                            MetricCard(t, "BREAKDOWN", activeAnalysis?.breakdownProbability?.let { "$it %" } ?: "— %", Color(0xFFFF6B7A), Modifier.weight(1f))
                            MetricCard(t, "FAKE", activeAnalysis?.fakeBreakoutProbability?.let { "$it %" } ?: "— %", t.glow, Modifier.weight(1f))
                        }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("UNIFIED CENTRAL ENGINE • ALL MODULES", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        val intelligence = activeEngineBundle?.intelligence
                        val next = activeEngineBundle?.nextCandle
                        val risk = activeEngineBundle?.risk
                        val signal = activeEngineBundle?.signal
                        val advanced = activeEngineBundle?.advancedAi
                        Text("Market intelligence: ${intelligence?.bias ?: "WAIT"} • Supertrend: ${intelligence?.supertrend ?: "—"} • MACD: ${intelligence?.macd ?: "—"}", color = t.accent, fontSize = 9.sp)
                        Text("ADX: ${intelligence?.adx?.let { "%.1f".format(it) } ?: "—"} • Volume: ${intelligence?.volumeStatus ?: "—"}", color = MutedText, fontSize = 9.sp)
                        Text("Price action: ${intelligence?.breakoutStatus ?: "WAIT"}", color = MutedText, fontSize = 9.sp)
                        Text("Signal engine: ${signal?.bias?.name ?: "WAIT"} • ${signal?.trend ?: "Insufficient validated candles"} • Confirmed: ${signal?.confirmed ?: false}", color = Color.White, fontSize = 9.sp)
                        Text("Next 5m candle: ${next?.direction?.name ?: "WAIT"} • Score UP ${next?.bullishScore ?: 0} / DOWN ${next?.bearishScore ?: 0} • Confidence ${next?.heuristicConfidence?.let { "$it%" } ?: "—"}", color = Color.White, fontSize = 9.sp)
                        Text("Risk: ${risk?.score?.let { "$it/100" } ?: "—"} • ${risk?.band?.name ?: "WAIT"}", color = if (risk == null) MutedText else t.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("Advanced AI: ${advanced?.bias?.name ?: "WAIT"} • ${advanced?.confidenceLabel ?: "Awaiting verified option-chain PCR"}", color = Color.White, fontSize = 9.sp)
                        advanced?.reasons?.forEach { Text("• $it", color = MutedText, fontSize = 8.sp) }
                        advanced?.warnings?.forEach { Text("• $it", color = Color(0xFFFFB85C), fontSize = 8.sp) }
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        val breakoutRadar = activeEngineBundle?.breakoutRadar
                        Text("BREAKOUT DETECTION RADAR", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(breakoutRadar?.status ?: "WAIT • VERIFIED LIVE FEED REQUIRED", color = if (breakoutRadar?.confirmed == true) t.positive else Color(0xFFFFB85C), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            MetricCard(t, "RESISTANCE", breakoutRadar?.resistance?.let { "%.2f".format(it) } ?: "—", t.positive, Modifier.weight(1f))
                            MetricCard(t, "SUPPORT", breakoutRadar?.support?.let { "%.2f".format(it) } ?: "—", Color(0xFFFF6B7A), Modifier.weight(1f))
                            MetricCard(t, "VOLUME", breakoutRadar?.volumeRatio?.let { "%.2fx".format(it) } ?: "—", t.accent, Modifier.weight(1f))
                        }
                        Text(breakoutRadar?.detail ?: "Radar waits for validated live candles. Cached/stale candles are display-only.", color = MutedText, fontSize = 9.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        val breakoutAi = activeEngineBundle?.breakoutIntelligence
                        Text("AI BREAKOUT INTELLIGENCE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(breakoutAi?.verdict ?: "WAIT • VERIFIED LIVE FEED REQUIRED", color = if (breakoutAi?.confirmed == true) t.positive else Color(0xFFFFB85C), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            MetricCard(t, "STRENGTH", breakoutAi?.strengthScore?.let { "$it/100" } ?: "—", t.accent, Modifier.weight(1f))
                            MetricCard(t, "FALSE BREAK", breakoutAi?.falseBreakoutRisk?.let { "$it%" } ?: "—", Color(0xFFFFB85C), Modifier.weight(1f))
                            MetricCard(t, "CONFIDENCE", breakoutAi?.confidence?.let { "$it%" } ?: "—", t.positive, Modifier.weight(1f))
                        }
                        breakoutAi?.reasons?.forEach { Text("• $it", color = MutedText, fontSize = 8.sp) }
                        Text(breakoutAi?.caution ?: "No breakout verdict from stale or unverified data. Analysis only; no orders.", color = MutedText, fontSize = 9.sp)
                    }
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("CENTRAL ENGINE ALERTS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(if (activeAnalysis?.isValid == true && verifiedRealtimeLive) "UPDATED" else "INACTIVE", color = if (activeAnalysis?.isValid == true && verifiedRealtimeLive) t.positive else Color(0xFFFFB85C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                        if (activeAnalysis?.isValid == true && verifiedRealtimeLive) {
                            activeAnalysis.explanation.forEach { reason -> Text("• $reason", color = MutedText, fontSize = 9.sp) }
                            Text("Breakout ${activeAnalysis.breakoutProbability}% • Breakdown ${activeAnalysis.breakdownProbability}% • Fake breakout ${activeAnalysis.fakeBreakoutProbability}%", color = t.accent, fontSize = 9.sp)
                        } else {
                            Text("Alerts stay inactive until fresh verified candles pass central-engine validation. Stale data never triggers a live alert.", color = MutedText, fontSize = 9.sp)
                        }
                    }
                } else if (selectedTab == "Reports") {
                    Text("REPORTS & TESTING LAB", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Your records stay local until report storage is connected.", color = MutedText, fontSize = 10.sp)
                    GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                        Text("CENTRAL ENGINE SNAPSHOT", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("$selectedMarketIndex • $timeframe", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(if (activeAnalysis?.isValid == true) "Verdict: ${activeAnalysis.verdict.name} • UP ${activeAnalysis.upProbability}% / DOWN ${activeAnalysis.downProbability}%" else "No verified central analysis available", color = MutedText, fontSize = 9.sp)
                        Text("Scalping: ${activeAnalysis?.scalping?.direction?.name ?: "WAIT"} • Setup ${activeAnalysis?.scalping?.setupQuality ?: 0}%", color = MutedText, fontSize = 9.sp)
                    }
                    listOf("MANUAL TRADE JOURNAL" to "No manual records yet", "AI SIGNAL HISTORY" to "No AI signals generated", "PAPER TRADING" to "Paper-trade module pending", "EXCEL TESTING LAB" to "Import and test NIFTY data in a separate workspace").forEach { item ->
                        GlassPanel(t, Modifier.fillMaxWidth(), uiStyle) {
                            Text(item.first, color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(item.second, color = MutedText, fontSize = 10.sp)
                        }
                    }
                }
                if (selectedTab == "Settings") {
                    GlassPanel(t, Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(language, "Settings"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Text("✓  ${tr(language, "Saved automatically")}", color = t.positive, fontSize = 8.sp)
                        }
                        Text("LIVE MARKET DATA", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(if (verifiedRealtimeLive) "Verified fresh market ticks received." else "No fresh verified tick: market remains NOT LIVE.", color = MutedText, fontSize = 8.sp)
                        Text("MGrow secure Upstox Worker • Read-only", color = MutedText, fontSize = 9.sp)
                        Text("Feed status: $feedStatus", color = if (verifiedRealtimeLive) t.positive else MutedText, fontSize = 9.sp)
                        Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                        Text("SECURITY & NOTIFICATIONS", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Fingerprint / Biometric Lock", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(if (biometricAvailable) "App-local lock • broker access is not linked" else "Set up fingerprint or device screen lock first", color = MutedText, fontSize = 8.sp)
                            }
                            Switch(checked = fingerprintEnabled, onCheckedChange = { enable ->
                                if (!enable) {
                                    fingerprintEnabled = false
                                    prefs.edit().putBoolean("fingerprint_enabled", false).apply()
                                } else if (biometricAvailable) {
                                    val promptInfo = BiometricPrompt.PromptInfo.Builder()
                                        .setTitle("Enable NEXORA app lock")
                                        .setSubtitle("Verify your fingerprint or device screen lock")
                                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                                        .build()
                                    biometricPrompt.authenticate(promptInfo)
                                } else {
                                    Toast.makeText(context, "Biometric authentication is not available. Set up a screen lock first.", Toast.LENGTH_LONG).show()
                                }
                            })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Notifications", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(if (notificationsEnabled) "System notification permission enabled" else "Enable permission for future market alerts", color = MutedText, fontSize = 8.sp)
                            }
                            Switch(checked = notificationsEnabled, onCheckedChange = { enable ->
                                if (!enable) {
                                    notificationsEnabled = false
                                    prefs.edit().putBoolean("notifications_enabled", false).apply()
                                } else if (Build.VERSION.SDK_INT >= 33) {
                                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notificationsEnabled = true
                                    prefs.edit().putBoolean("notifications_enabled", true).apply()
                                }
                            })
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                        Text(tr(language, "Appearance"), color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(tr(language, "Themes & Colours"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(tr(language, "Choose a colour theme"), color = MutedText, fontSize = 9.sp)
                        themes.chunked(4).forEach { themeRow ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                themeRow.forEach { item ->
                                    val index = themes.indexOf(item)
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(if (uiStyle == 1) 18.dp else 10.dp)).background(item.panel).border(if (themeIndex == index) 2.dp else 1.dp, if (themeIndex == index) item.accent else item.accent.copy(alpha = .3f), RoundedCornerShape(if (uiStyle == 1) 18.dp else 10.dp)).clickable {
                                        themeIndex = index
                                        prefs.edit().putInt("theme", index).apply()
                                    }.padding(vertical = 8.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(21.dp).clip(CircleShape).background(item.accent))
                                        Text(item.name, color = Color.White, fontSize = 7.sp, textAlign = TextAlign.Center, maxLines = 2)
                                        if (themeIndex == index) Text("✓", color = item.positive, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                repeat(4 - themeRow.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                        Text(tr(language, "Font Style"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(tr(language, "Choose from 25 font styles"), color = MutedText, fontSize = 9.sp)
                        fontChoices.chunked(2).forEach { rowFonts ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowFonts.forEach { item ->
                                    val index = fontChoices.indexOf(item)
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (fontIndex == index) t.accent.copy(alpha = .17f) else t.bg).border(1.dp, if (fontIndex == index) t.accent else t.accent.copy(alpha = .18f), RoundedCornerShape(9.dp)).clickable {
                                        fontIndex = index
                                        prefs.edit().putInt("font", index).apply()
                                    }.padding(9.dp)) {
                                        Text(item.name, color = if (fontIndex == index) t.accent else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = appFont(index))
                                        Text("NEXORA AI 123", color = MutedText, fontSize = 8.sp, fontFamily = appFont(index))
                                    }
                                }
                                if (rowFonts.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(language, "Font Size"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${(fontScale * 100).toInt()}%", color = t.accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Slider(value = fontScale, onValueChange = {
                            fontScale = it
                            prefs.edit().putFloat("font_scale", it).apply()
                        }, valueRange = .8f..1.4f)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${tr(language, "Small")} 80%", color = MutedText, fontSize = 8.sp)
                            Text("${tr(language, "Large")} 140%", color = MutedText, fontSize = 8.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                        Text(tr(language, "Language"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        languageNames.chunked(3).forEach { rowLanguages ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowLanguages.forEach { name ->
                                    val index = languageNames.indexOf(name)
                                    Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (language == index) t.accent.copy(alpha = .18f) else t.bg).border(1.dp, if (language == index) t.accent else t.accent.copy(alpha = .2f), RoundedCornerShape(9.dp)).clickable {
                                        language = index
                                        prefs.edit().putInt("language", index).apply()
                                    }.padding(11.dp), contentAlignment = Alignment.Center) {
                                        Text(name, color = if (language == index) t.accent else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                repeat(3 - rowLanguages.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(t.accent.copy(alpha = .2f)))
                        Text(tr(language, "App UI Design"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(tr(language, "Select dashboard layout"), color = MutedText, fontSize = 9.sp)
                        uiStyles.forEachIndexed { index, name ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (uiStyle == index) t.accent.copy(alpha = .15f) else t.bg).border(1.dp, if (uiStyle == index) t.accent else t.accent.copy(alpha = .18f), RoundedCornerShape(10.dp)).clickable {
                                uiStyle = index
                                prefs.edit().putInt("ui_style", index).apply()
                            }.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(when(index) { 0 -> "▦"; 1 -> "◇"; 2 -> "▤"; else -> "□" }, color = t.accent, fontSize = 18.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(when(index) { 0 -> "Structured premium terminal"; 1 -> "Rounded glass panels"; 2 -> "Tighter spacing, compact cards"; else -> "Minimal, panel-toned canvas" }, color = MutedText, fontSize = 8.sp)
                                }
                                if (uiStyle == index) Text("SELECTED", color = t.positive, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Text("READ-ONLY MARKET INTELLIGENCE  •  ORDER EXECUTION DISABLED", Modifier.fillMaxWidth().padding(vertical = 5.dp), color = t.positive, fontSize = 8.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            }

            Row(Modifier.fillMaxWidth().background(t.panel).border(1.dp, t.accent.copy(alpha = .22f)).horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp, vertical = 9.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { tab ->
                    val active = selectedTab == tab
                    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        selectedTab = tab
                        showSettings = tab == "Settings"
                    }.background(if (active) t.accent.copy(alpha = .16f) else Color.Transparent).padding(horizontal = 9.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(when (tab) { "Home" -> "⌂"; "Price Action" -> "⌁"; "Indicators" -> "◫"; "Markets" -> "▥"; "AI Lab" -> "✧"; "Reports" -> "▣"; else -> "◉" }, color = if (active) t.accent else MutedText, fontSize = 17.sp)
                        Text(tr(language, tab), color = if (active) t.accent else MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
    }
    }
}
private val MutedText = Color(0xFF9AA9BC)

@Composable
private fun GlassPanel(theme: NexoraTheme, modifier: Modifier = Modifier, style: Int = 0, content: @Composable () -> Unit) {
    val radius = when (style) { 1 -> 24.dp; 2 -> 10.dp; 3 -> 6.dp; else -> 17.dp }
    val inset = when (style) { 1 -> 16.dp; 2 -> 9.dp; 3 -> 11.dp; else -> 13.dp }
    val panelAlpha = when (style) { 1 -> .72f; 2 -> .98f; 3 -> .45f; else -> .94f }
    val borderAlpha = when (style) { 1 -> .82f; 2 -> .32f; 3 -> .16f; else -> .58f }
    Column(
        modifier.clip(RoundedCornerShape(radius)).background(theme.panel.copy(alpha = panelAlpha)).border(1.dp, theme.accent.copy(alpha = borderAlpha), RoundedCornerShape(radius)).padding(inset),
        verticalArrangement = Arrangement.spacedBy(if (style == 2) 7.dp else 10.dp)
    ) { content() }
}

@Composable
private fun MetricCard(theme: NexoraTheme, title: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(theme.panel).border(1.dp, tint.copy(alpha = .65f), RoundedCornerShape(14.dp)).padding(10.dp)) {
        Text(title, color = MutedText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(value, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LiveCandlestickChart(theme: NexoraTheme, candles: List<NexoraMarketCandle>, isLive: Boolean, modifier: Modifier = Modifier) {
    if (candles.isEmpty()) {
        Box(modifier.clip(RoundedCornerShape(10.dp)).background(theme.bg).border(1.dp, theme.accent.copy(alpha = .3f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text("WAITING FOR VERIFIED LIVE CANDLES", color = MutedText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        return
    }
    val visible = candles.takeLast(80)
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).background(theme.bg).border(1.dp, theme.accent.copy(alpha = .3f), RoundedCornerShape(10.dp))) {
        val topPad = 10.dp.toPx()
        val bottomPad = 10.dp.toPx()
        val low = visible.minOf { it.low }
        val high = visible.maxOf { it.high }
        val span = (high - low).coerceAtLeast(0.01)
        val plotHeight = size.height - topPad - bottomPad
        val slot = size.width / visible.size.coerceAtLeast(1)
        val bodyWidth = (slot * .58f).coerceIn(2.dp.toPx(), 11.dp.toPx())
        fun y(price: Double): Float = topPad + ((high - price) / span).toFloat() * plotHeight
        for (i in 1..4) {
            val gy = topPad + plotHeight * i / 5f
            drawLine(theme.panel.copy(alpha = .95f), Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
        }
        visible.forEachIndexed { index, candle ->
            val x = slot * (index + .5f)
            val rising = candle.close >= candle.open
            val candleColor = if (rising) theme.positive else Color(0xFFFF5D6C)
            drawLine(candleColor, Offset(x, y(candle.high)), Offset(x, y(candle.low)), 1.2.dp.toPx(), cap = StrokeCap.Round)
            val top = minOf(y(candle.open), y(candle.close))
            val bottom = maxOf(y(candle.open), y(candle.close))
            val bodyHeight = (bottom - top).coerceAtLeast(1.5.dp.toPx())
            drawRect(candleColor, Offset(x - bodyWidth / 2f, top), androidx.compose.ui.geometry.Size(bodyWidth, bodyHeight))
        }
        val last = visible.last()
        val lastY = y(last.close)
        drawLine(theme.accent.copy(alpha = .9f), Offset(0f, lastY), Offset(size.width, lastY), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
    }
}

@Composable
private fun PreviewChart(theme: NexoraTheme, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).background(theme.bg).border(1.dp, theme.accent.copy(alpha = .3f), RoundedCornerShape(10.dp))) {
        val stepX = size.width / 6f
        val stepY = size.height / 4f
        for (i in 1..5) drawLine(theme.panel.copy(alpha = .9f), Offset(stepX * i, 0f), Offset(stepX * i, size.height), 1f)
        for (i in 1..3) drawLine(theme.panel.copy(alpha = .9f), Offset(0f, stepY * i), Offset(size.width, stepY * i), 1f)
        val points = listOf(.72f, .64f, .69f, .50f, .57f, .36f, .43f, .24f, .31f, .19f, .27f, .13f)
        val path = Path()
        points.forEachIndexed { index, y ->
            val p = Offset(size.width * index / (points.size - 1), size.height * y)
            if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, theme.accent.copy(alpha = .8f), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(theme.positive, radius = 4.dp.toPx(), center = Offset(size.width * .99f, size.height * points.last()))
    }
}
