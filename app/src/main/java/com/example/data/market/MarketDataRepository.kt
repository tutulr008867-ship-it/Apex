package com.example.data.market

import android.util.Log
import com.example.model.ApiHealthStatus
import com.example.model.CandleBar
import com.example.model.InstrumentSpec
import com.example.model.MarketCategory
import com.example.model.MarketQuote
import com.example.model.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

private const val TAG = "MarketDataRepo"

data class ParsedQuoteTick(
    val bid: Double,
    val ask: Double,
    val last: Double,
    val changePct: Double? = null,
    val high24h: Double? = null,
    val low24h: Double? = null,
    val volume24h: Double? = null
)

class MarketDataRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val _quotes = MutableStateFlow<Map<String, MarketQuote>>(emptyMap())
    val quotes: StateFlow<Map<String, MarketQuote>> = _quotes.asStateFlow()

    private val _apiHealth = MutableStateFlow(ApiHealthStatus())
    val apiHealth: StateFlow<ApiHealthStatus> = _apiHealth.asStateFlow()

    private val _liveKlineTicks = MutableSharedFlow<Pair<String, CandleBar>>(extraBufferCapacity = 32)
    val liveKlineTicks: SharedFlow<Pair<String, CandleBar>> = _liveKlineTicks.asSharedFlow()

    private val candleCache = ConcurrentHashMap<String, List<CandleBar>>()
    private val prevCloseCache = ConcurrentHashMap<String, Double>()
    private val sparklineCache = ConcurrentHashMap<String, List<Double>>()
    private val spotUpdatedAtCache = ConcurrentHashMap<String, Long>()

    private var activeWebSocket: WebSocket? = null
    private var coinbaseWebSocket: WebSocket? = null
    private var klineWebSocket: WebSocket? = null

    @Volatile
    private var binanceGeoBlocked: Boolean = false

    @Volatile
    private var binanceWsFailureCount: Int = 0

    @Volatile
    private var coinbaseWsConnected: Boolean = false

    @Volatile
    private var activeChartSymbol: String = "BTCUSDT"

    @Volatile
    private var activeChartTimeframe: Timeframe = Timeframe.M15

    @Volatile
    private var mt5BridgeUrl: String = ""

    @Volatile
    private var mt5Token: String = ""

    @Volatile
    private var staleThresholdMs: Long = 20_000L

    @Volatile
    private var isStarted = false

    fun updateBridgeConfig(url: String, token: String, staleSec: Int) {
        mt5BridgeUrl = url.trim().trimEnd('/')
        mt5Token = token.trim()
        staleThresholdMs = staleSec.coerceIn(5, 120) * 1000L
    }

    fun setActiveChartSubscription(symbol: String, timeframe: Timeframe) {
        val changed = activeChartSymbol != symbol || activeChartTimeframe != timeframe
        activeChartSymbol = symbol
        activeChartTimeframe = timeframe
        if ((changed || klineWebSocket == null) && !binanceGeoBlocked) {
            connectActiveKlineWebSocket(symbol, timeframe)
        }
    }

    fun startRealTimeFeeds() {
        if (isStarted) return
        isStarted = true

        connectBinanceWebSocket()
        if (!binanceGeoBlocked) {
            connectActiveKlineWebSocket(activeChartSymbol, activeChartTimeframe)
        }

        // Immediate initial parallel snapshot across all markets so UI never stalls in SYNCING
        scope.launch {
            launch { refreshBinanceRestTickers() }
            launch { refreshMultiAssetQuotes() }
            launch { refreshActiveSymbol1s() }
        }

        // Strict 1-second real-time tick scheduler
        scope.launch {
            var tickCounter = 0
            while (isActive) {
                delay(1000L)
                tickCounter++

                // 1. Always refresh active chart symbol every 1 second across Crypto, Spot Metals/FX, Stocks & Indices
                launch { refreshActiveSymbol1s() }

                // 2. MT5 Bridge every 1 second if configured
                if (mt5BridgeUrl.isNotBlank()) {
                    launch { pollMt5BridgeTicks() }
                }

                // 3. Crypto feed every 1s (Binance fast bookTicker OR Coinbase/Kraken/Binance.US fallback)
                if (tickCounter % 4 == 0) {
                    launch { refreshBinanceRestTickers() }
                } else {
                    launch { refreshBinanceBookTickersFast() }
                }

                // 4. Parallel Spot Metals/FX (Swissquote BBO + Yahoo Spot) & Stocks/Indices every 2s
                if (tickCounter % 2 == 0) {
                    launch { refreshMultiAssetQuotes() }
                }

                evaluateStaleness()
            }
        }
    }

    private fun handleBinanceHttpBlock(code: Int) {
        if (code == 451 || code == 403) {
            if (!binanceGeoBlocked) {
                Log.w(TAG, "Binance HTTP $code detected — switching Crypto primary feed to Coinbase WS + Kraken + Binance.US")
            }
            binanceGeoBlocked = true
            activeWebSocket?.cancel()
            activeWebSocket = null
            klineWebSocket?.cancel()
            klineWebSocket = null
            if (!coinbaseWsConnected && coinbaseWebSocket == null) {
                connectCoinbaseWebSocket()
            }
        }
    }

    private fun connectBinanceWebSocket() {
        if (binanceGeoBlocked) {
            connectCoinbaseWebSocket()
            return
        }
        val binanceSyms = InstrumentCatalog.allInstruments
            .filter { it.category == MarketCategory.CRYPTO && it.binanceSymbol != null }
            .mapNotNull { it.binanceSymbol?.lowercase() }
            .distinct()
        val streams = binanceSyms.flatMap { listOf("${it}@ticker", "${it}@bookTicker") }
            .joinToString("/")

        val request = Request.Builder()
            .url("wss://stream.binance.com:9443/stream?streams=$streams")
            .build()

        activeWebSocket?.cancel()
        activeWebSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Binance WebSocket connected")
                binanceWsFailureCount = 0
                _apiHealth.value = _apiHealth.value.copy(
                    binanceConnected = true,
                    lastFeedSyncMs = System.currentTimeMillis(),
                    statusNote = "Binance WS + Spot FX Live (1s ticks)"
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    val streamName = root.optString("stream")
                    val data = root.optJSONObject("data") ?: return

                    if (streamName.endsWith("@bookTicker")) {
                        val binanceSym = data.optString("s")
                        val bid = data.optString("b").toDoubleOrNull() ?: return
                        val ask = data.optString("a").toDoubleOrNull() ?: return
                        val mid = (bid + ask) / 2.0
                        InstrumentCatalog.allInstruments
                            .filter { it.category == MarketCategory.CRYPTO && it.binanceSymbol.equals(binanceSym, ignoreCase = true) }
                            .forEach { spec ->
                                val prev = _quotes.value[spec.symbol]
                                upsertQuote(
                                    spec = spec,
                                    bid = bid,
                                    ask = ask,
                                    last = mid,
                                    changePct = prev?.change24hPct ?: 0.0,
                                    high24h = prev?.high24h ?: mid,
                                    low24h = prev?.low24h ?: mid,
                                    volume24h = prev?.volume24h ?: 0.0,
                                    sourceLabel = "BINANCE WS"
                                )
                            }
                        return
                    }

                    val binanceSym = data.optString("s")
                    val last = data.optString("c").toDoubleOrNull() ?: return
                    val bid = data.optString("b").toDoubleOrNull() ?: last
                    val ask = data.optString("a").toDoubleOrNull() ?: last
                    val pct = data.optString("P").toDoubleOrNull() ?: 0.0
                    val high = data.optString("h").toDoubleOrNull() ?: last
                    val low = data.optString("l").toDoubleOrNull() ?: last
                    val vol = data.optString("q").toDoubleOrNull() ?: 0.0

                    InstrumentCatalog.allInstruments
                        .filter { it.category == MarketCategory.CRYPTO && it.binanceSymbol.equals(binanceSym, ignoreCase = true) }
                        .forEach { spec ->
                            upsertQuote(
                                spec = spec,
                                bid = bid,
                                ask = ask,
                                last = last,
                                changePct = pct,
                                high24h = high,
                                low24h = low,
                                volume24h = vol,
                                sourceLabel = "BINANCE WS"
                            )
                        }
                } catch (e: Exception) {
                    Log.w(TAG, "Binance WS tick parse skipped", e)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code ?: 0
                binanceWsFailureCount++
                Log.w(TAG, "Binance WS failure (code=$code, count=$binanceWsFailureCount): ${t.message}")
                if (code == 451 || code == 403 || binanceWsFailureCount >= 2 || t.message?.contains("451") == true) {
                    binanceGeoBlocked = true
                    _apiHealth.value = _apiHealth.value.copy(
                        binanceConnected = coinbaseWsConnected,
                        statusNote = "Connecting Coinbase WS + Kraken Crypto (1s)"
                    )
                    connectCoinbaseWebSocket()
                    return
                }
                _apiHealth.value = _apiHealth.value.copy(
                    binanceConnected = coinbaseWsConnected,
                    statusNote = "Crypto WS reconnecting (REST 1s active)"
                )
                scope.launch {
                    delay(4000L)
                    connectBinanceWebSocket()
                }
            }
        })
    }

    private fun connectCoinbaseWebSocket() {
        val productIds = InstrumentCatalog.allInstruments
            .filter { it.category == MarketCategory.CRYPTO && it.coinbaseSymbol != null }
            .mapNotNull { it.coinbaseSymbol }
            .distinct()
        if (productIds.isEmpty()) return

        val request = Request.Builder()
            .url("wss://ws-feed.exchange.coinbase.com")
            .build()

        coinbaseWebSocket?.cancel()
        coinbaseWebSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Coinbase Exchange WS connected")
                coinbaseWsConnected = true
                val subscribePayload = JSONObject().apply {
                    put("type", "subscribe")
                    put(
                        "channels",
                        JSONArray().put(
                            JSONObject().apply {
                                put("name", "ticker")
                                put("product_ids", JSONArray(productIds))
                            }
                        )
                    )
                }.toString()
                webSocket.send(subscribePayload)
                _apiHealth.value = _apiHealth.value.copy(
                    binanceConnected = true,
                    lastFeedSyncMs = System.currentTimeMillis(),
                    statusNote = "Coinbase WS + Spot FX Live (1s ticks)"
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val parsed = parseCoinbaseWsTicker(text) ?: return
                    val (productId, tick) = parsed
                    InstrumentCatalog.allInstruments
                        .filter { it.category == MarketCategory.CRYPTO && it.coinbaseSymbol.equals(productId, ignoreCase = true) }
                        .forEach { spec ->
                            val prev = _quotes.value[spec.symbol]
                            upsertQuote(
                                spec = spec,
                                bid = tick.bid,
                                ask = tick.ask,
                                last = tick.last,
                                changePct = tick.changePct ?: prev?.change24hPct ?: 0.0,
                                high24h = tick.high24h ?: prev?.high24h ?: tick.last,
                                low24h = tick.low24h ?: prev?.low24h ?: tick.last,
                                volume24h = tick.volume24h ?: prev?.volume24h ?: 0.0,
                                sourceLabel = "COINBASE WS"
                            )
                        }
                    _apiHealth.value = _apiHealth.value.copy(
                        binanceConnected = true,
                        lastFeedSyncMs = System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Coinbase WS failure: ${t.message}")
                coinbaseWsConnected = false
                coinbaseWebSocket = null
                scope.launch {
                    delay(4000L)
                    connectCoinbaseWebSocket()
                }
            }
        })
    }

    private fun connectActiveKlineWebSocket(symbol: String, timeframe: Timeframe) {
        klineWebSocket?.cancel()
        klineWebSocket = null
        if (binanceGeoBlocked) return
        val spec = InstrumentCatalog.find(symbol)
        if (spec.category != MarketCategory.CRYPTO) return
        val bSym = spec.binanceSymbol?.lowercase() ?: return
        val interval = timeframe.binanceInterval
        val request = Request.Builder()
            .url("wss://stream.binance.com:9443/ws/${bSym}@kline_${interval}")
            .build()

        klineWebSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    val k = root.optJSONObject("k") ?: return
                    val bar = CandleBar(
                        timestampMs = k.getLong("t"),
                        open = k.getString("o").toDouble(),
                        high = k.getString("h").toDouble(),
                        low = k.getString("l").toDouble(),
                        close = k.getString("c").toDouble(),
                        volume = k.getString("v").toDouble()
                    )
                    _liveKlineTicks.tryEmit(spec.symbol to bar)
                } catch (_: Exception) {
                }
            }
        })
    }

    private suspend fun refreshActiveSymbol1s() {
        val spec = InstrumentCatalog.find(activeChartSymbol)
        when {
            spec.category == MarketCategory.CRYPTO -> {
                if (!binanceGeoBlocked && spec.binanceSymbol != null && fetchSingleBinanceBookTicker(spec, "https://api.binance.com", "BINANCE 1S")) {
                    return
                }
                if (spec.coinbaseSymbol != null && fetchSingleCoinbaseRestTicker(spec)) {
                    return
                }
                if (spec.binanceSymbol != null && fetchSingleBinanceBookTicker(spec, "https://api.binance.us", "BINANCE.US 1S")) {
                    return
                }
                if (fetchSingleKrakenTicker(spec)) {
                    return
                }
                fetchSingleYahooQuote(spec)
            }
            spec.spotPair != null -> {
                if (mt5BridgeUrl.isNotBlank() && _apiHealth.value.mt5BridgeConnected) {
                    return // MT5 bridge polls every 1s separately
                }
                if (!fetchSwissquoteSpotQuote(spec)) {
                    if (!fetchSingleYahooQuote(spec) && spec.coinbaseSymbol != null) {
                        fetchSingleCoinbaseRestTicker(spec)
                    }
                }
            }
            spec.yahooSymbol != null -> {
                fetchSingleYahooQuote(spec)
            }
        }
    }

    private fun fetchSingleBinanceBookTicker(
        spec: InstrumentSpec,
        baseUrl: String = "https://api.binance.com",
        sourceLabel: String = "BINANCE 1S"
    ): Boolean {
        val bSym = spec.binanceSymbol ?: return false
        return try {
            val req = Request.Builder()
                .url("$baseUrl/api/v3/ticker/bookTicker?symbol=$bSym")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (baseUrl.contains("binance.com")) handleBinanceHttpBlock(resp.code)
                    return false
                }
                val obj = JSONObject(resp.body?.string().orEmpty())
                val bid = obj.optString("bidPrice").toDoubleOrNull() ?: return false
                val ask = obj.optString("askPrice").toDoubleOrNull() ?: return false
                val mid = (bid + ask) / 2.0
                val prev = _quotes.value[spec.symbol]
                upsertQuote(
                    spec = spec,
                    bid = bid,
                    ask = ask,
                    last = mid,
                    changePct = prev?.change24hPct ?: 0.0,
                    high24h = prev?.high24h ?: mid,
                    low24h = prev?.low24h ?: mid,
                    volume24h = prev?.volume24h ?: 0.0,
                    sourceLabel = if (baseUrl.contains("binance.com") && _apiHealth.value.binanceConnected) "BINANCE WS" else sourceLabel
                )
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchSingleCoinbaseRestTicker(spec: InstrumentSpec): Boolean {
        val cbSym = spec.coinbaseSymbol ?: return false
        return try {
            val req = Request.Builder()
                .url("https://api.exchange.coinbase.com/products/$cbSym/ticker")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val tick = parseCoinbaseRestTicker(resp.body?.string().orEmpty()) ?: return false
                val prev = _quotes.value[spec.symbol]
                val prevClose = prevCloseCache[spec.symbol]
                val pct = if (prevClose != null && prevClose > 0.0) {
                    ((tick.last - prevClose) / prevClose) * 100.0
                } else {
                    prev?.change24hPct ?: 0.0
                }
                upsertQuote(
                    spec = spec,
                    bid = tick.bid,
                    ask = tick.ask,
                    last = tick.last,
                    changePct = pct,
                    high24h = prev?.high24h ?: tick.last,
                    low24h = prev?.low24h ?: tick.last,
                    volume24h = tick.volume24h ?: prev?.volume24h ?: 0.0,
                    sourceLabel = if (spec.spotPair != null) "SPOT XAU/PAXG" else if (coinbaseWsConnected) "COINBASE WS" else "COINBASE 1S"
                )
                _apiHealth.value = _apiHealth.value.copy(
                    binanceConnected = true,
                    lastFeedSyncMs = System.currentTimeMillis()
                )
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchSingleKrakenTicker(spec: InstrumentSpec): Boolean {
        val kPair = spec.krakenPair ?: return false
        return try {
            val req = Request.Builder()
                .url("https://api.kraken.com/0/public/Ticker?pair=$kPair")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val ticks = parseKrakenTickers(resp.body?.string().orEmpty())
                val tick = ticks.values.firstOrNull() ?: return false
                val prev = _quotes.value[spec.symbol]
                upsertQuote(
                    spec = spec,
                    bid = tick.bid,
                    ask = tick.ask,
                    last = tick.last,
                    changePct = tick.changePct ?: prev?.change24hPct ?: 0.0,
                    high24h = tick.high24h ?: prev?.high24h ?: tick.last,
                    low24h = tick.low24h ?: prev?.low24h ?: tick.last,
                    volume24h = tick.volume24h ?: prev?.volume24h ?: 0.0,
                    sourceLabel = "KRAKEN 1S"
                )
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun refreshBinanceBookTickersFast() {
        if (!binanceGeoBlocked) {
            val ok = try {
                val cryptoSyms = InstrumentCatalog.allInstruments
                    .filter { it.category == MarketCategory.CRYPTO }
                    .mapNotNull { it.binanceSymbol }
                    .distinct()
                val symbolsJson = JSONArray(cryptoSyms).toString()
                val url = "https://api.binance.com/api/v3/ticker/bookTicker?symbols=${java.net.URLEncoder.encode(symbolsJson, "UTF-8")}"
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        handleBinanceHttpBlock(resp.code)
                        false
                    } else {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val sym = obj.optString("symbol")
                            val bid = obj.optString("bidPrice").toDoubleOrNull() ?: continue
                            val ask = obj.optString("askPrice").toDoubleOrNull() ?: continue
                            val mid = (bid + ask) / 2.0
                            InstrumentCatalog.allInstruments
                                .filter { it.category == MarketCategory.CRYPTO && it.binanceSymbol.equals(sym, ignoreCase = true) }
                                .forEach { spec ->
                                    val prev = _quotes.value[spec.symbol]
                                    upsertQuote(
                                        spec = spec,
                                        bid = bid,
                                        ask = ask,
                                        last = mid,
                                        changePct = prev?.change24hPct ?: 0.0,
                                        high24h = prev?.high24h ?: mid,
                                        low24h = prev?.low24h ?: mid,
                                        volume24h = prev?.volume24h ?: 0.0,
                                        sourceLabel = "BINANCE 1S"
                                    )
                                }
                        }
                        _apiHealth.value = _apiHealth.value.copy(
                            binanceConnected = true,
                            lastFeedSyncMs = System.currentTimeMillis()
                        )
                        true
                    }
                }
            } catch (_: Exception) {
                false
            }
            if (ok) return
        }

        refreshCryptoFallbackBatch(onlyMissingOrStale = coinbaseWsConnected)
    }

    private suspend fun refreshBinanceRestTickers() {
        if (!binanceGeoBlocked) {
            val ok = try {
                val cryptoSyms = InstrumentCatalog.allInstruments
                    .filter { it.category == MarketCategory.CRYPTO }
                    .mapNotNull { it.binanceSymbol }
                    .distinct()
                val symbolsJson = JSONArray(cryptoSyms).toString()
                val url = "https://api.binance.com/api/v3/ticker/24hr?symbols=${java.net.URLEncoder.encode(symbolsJson, "UTF-8")}"
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        handleBinanceHttpBlock(resp.code)
                        false
                    } else {
                        val body = resp.body?.string() ?: return@use false
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val sym = obj.optString("symbol")
                            val last = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                            val bid = obj.optString("bidPrice").toDoubleOrNull() ?: last
                            val ask = obj.optString("askPrice").toDoubleOrNull() ?: last
                            val pct = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0
                            val high = obj.optString("highPrice").toDoubleOrNull() ?: last
                            val low = obj.optString("lowPrice").toDoubleOrNull() ?: last
                            val vol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0

                            InstrumentCatalog.allInstruments
                                .filter { it.category == MarketCategory.CRYPTO && it.binanceSymbol.equals(sym, ignoreCase = true) }
                                .forEach { spec ->
                                    upsertQuote(spec, bid, ask, last, pct, high, low, vol, "BINANCE LIVE")
                                }
                        }
                        _apiHealth.value = _apiHealth.value.copy(
                            binanceConnected = true,
                            lastFeedSyncMs = System.currentTimeMillis()
                        )
                        true
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Binance REST poll failed: ${e.message}")
                false
            }
            if (ok) return
        }

        refreshCryptoFallbackBatch(onlyMissingOrStale = false)
    }

    private suspend fun refreshCryptoFallbackBatch(onlyMissingOrStale: Boolean = false) = coroutineScope {
        if (!coinbaseWsConnected && coinbaseWebSocket == null) {
            connectCoinbaseWebSocket()
        }

        var krakenUpdated = 0
        if (!onlyMissingOrStale) {
            try {
            val krakenPairs = InstrumentCatalog.allInstruments
                .filter { it.category == MarketCategory.CRYPTO && it.krakenPair != null }
                .mapNotNull { it.krakenPair }
                .distinct()
                .joinToString(",")
            if (krakenPairs.isNotBlank()) {
                val req = Request.Builder()
                    .url("https://api.kraken.com/0/public/Ticker?pair=$krakenPairs")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val parsed = parseKrakenTickers(resp.body?.string().orEmpty())
                        for (spec in InstrumentCatalog.allInstruments.filter { it.category == MarketCategory.CRYPTO && it.krakenPair != null }) {
                            val tick = matchKrakenResultForPair(parsed, spec.krakenPair!!) ?: continue
                            val prev = _quotes.value[spec.symbol]
                            // If Coinbase WS updated this symbol within last 2 seconds, keep WS price & only update 24h change/spark
                            val cbRecent = coinbaseWsConnected && prev != null &&
                                prev.sourceLabel == "COINBASE WS" &&
                                (System.currentTimeMillis() - prev.updatedAtMs) < 2500L
                            if (!cbRecent) {
                                upsertQuote(
                                    spec = spec,
                                    bid = tick.bid,
                                    ask = tick.ask,
                                    last = tick.last,
                                    changePct = tick.changePct ?: prev?.change24hPct ?: 0.0,
                                    high24h = tick.high24h ?: prev?.high24h ?: tick.last,
                                    low24h = tick.low24h ?: prev?.low24h ?: tick.last,
                                    volume24h = tick.volume24h ?: prev?.volume24h ?: 0.0,
                                    sourceLabel = "KRAKEN LIVE"
                                )
                            }
                            krakenUpdated++
                        }
                    }
                }
            }
            } catch (e: Exception) {
                Log.w(TAG, "Kraken batch ticker failed: ${e.message}")
            }
        }

        // Fill any remaining crypto pairs (e.g., BNBUSDT, or if Kraken missed anything) via Binance.US -> Coinbase REST -> Yahoo
        val now = System.currentTimeMillis()
        val staleCryptos = InstrumentCatalog.allInstruments.filter { spec ->
            spec.category == MarketCategory.CRYPTO &&
                ((_quotes.value[spec.symbol]?.updatedAtMs ?: 0L) < now - 2500L)
        }
        if (staleCryptos.isNotEmpty()) {
            staleCryptos.map { spec ->
                async(Dispatchers.IO) {
                    if (spec.coinbaseSymbol != null && fetchSingleCoinbaseRestTicker(spec)) return@async true
                    if (spec.binanceSymbol != null && fetchSingleBinanceBookTicker(spec, "https://api.binance.us", "BINANCE.US 1S")) return@async true
                    fetchSingleYahooQuote(spec)
                }
            }.awaitAll()
        }

        val anyCryptoFresh = InstrumentCatalog.allInstruments
            .filter { it.category == MarketCategory.CRYPTO }
            .any { (_quotes.value[it.symbol]?.updatedAtMs ?: 0L) >= now - 8000L }
        if (krakenUpdated > 0 || anyCryptoFresh || coinbaseWsConnected) {
            _apiHealth.value = _apiHealth.value.copy(
                binanceConnected = true,
                lastFeedSyncMs = System.currentTimeMillis(),
                statusNote = if (coinbaseWsConnected) "Coinbase WS + Spot FX Live (1s ticks)" else "Kraken + Spot FX Live (1s ticks)"
            )
        }
    }

    private suspend fun refreshMultiAssetQuotes() = coroutineScope {
        val nonCrypto = InstrumentCatalog.allInstruments.filter {
            it.category != MarketCategory.CRYPTO
        }
        val results = nonCrypto.map { spec ->
            async(Dispatchers.IO) {
                if (mt5BridgeUrl.isNotBlank() && _apiHealth.value.mt5BridgeConnected) {
                    val existing = _quotes.value[spec.symbol]
                    if (existing != null && existing.sourceLabel == "MT5 BRIDGE" && (System.currentTimeMillis() - existing.updatedAtMs) < 5000L) {
                        return@async true
                    }
                }

                if (spec.spotPair != null) {
                    val spotOk = fetchSwissquoteSpotQuote(spec)
                    // Seed prevClose & sparkline from Yahoo spot without overwriting fresher Swissquote BBO bid/ask
                    if (prevCloseCache[spec.symbol] == null || sparklineCache[spec.symbol].isNullOrEmpty()) {
                        fetchYahooMetaAndSparklineOnly(spec)
                    }
                    if (spotOk) return@async true
                    // If Swissquote temporarily failed, fall back to Yahoo spot (XAUUSD=X / EURUSD=X) -> Coinbase PAXG-USD
                    if (fetchSingleYahooQuote(spec)) return@async true
                    if (spec.coinbaseSymbol != null) return@async fetchSingleCoinbaseRestTicker(spec)
                    return@async false
                } else {
                    fetchSingleYahooQuote(spec)
                }
            }
        }.awaitAll()

        val multiSuccess = results.any { it }
        if (!multiSuccess) {
            fetchFrankfurterFxFallback()
        } else {
            _apiHealth.value = _apiHealth.value.copy(
                multiAssetFeedConnected = true,
                lastFeedSyncMs = System.currentTimeMillis()
            )
        }
    }

    private fun fetchSwissquoteSpotQuote(spec: InstrumentSpec): Boolean {
        val spotPair = spec.spotPair ?: return false
        return try {
            val req = Request.Builder()
                .url("https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/$spotPair")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val tick = parseSwissquoteBbo(resp.body?.string().orEmpty()) ?: return false
                val prev = _quotes.value[spec.symbol]
                val prevClose = prevCloseCache[spec.symbol]
                val pct = if (prevClose != null && prevClose > 0.0) {
                    ((tick.last - prevClose) / prevClose) * 100.0
                } else {
                    prev?.change24hPct ?: 0.0
                }
                spotUpdatedAtCache[spec.symbol] = System.currentTimeMillis()
                upsertQuote(
                    spec = spec,
                    bid = tick.bid,
                    ask = tick.ask,
                    last = tick.last,
                    changePct = pct,
                    high24h = prev?.high24h ?: tick.last,
                    low24h = prev?.low24h ?: tick.last,
                    volume24h = prev?.volume24h ?: 0.0,
                    sourceLabel = "LIVE SPOT FX",
                    overrideSparkline = sparklineCache[spec.symbol]
                )
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchYahooMetaAndSparklineOnly(spec: InstrumentSpec) {
        val yahooSym = spec.yahooSymbol ?: return
        try {
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/${java.net.URLEncoder.encode(yahooSym, "UTF-8")}?interval=1m&range=1d"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val root = JSONObject(resp.body?.string().orEmpty())
                val result = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return
                val meta = result.optJSONObject("meta") ?: return
                val prevClose = meta.optDouble("chartPreviousClose", Double.NaN)
                    .takeIf { !it.isNaN() && it > 0.0 }
                    ?: meta.optDouble("previousClose", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                if (prevClose != null) {
                    prevCloseCache[spec.symbol] = prevClose
                }
                val spark = extractYahooSparkline(result)
                if (spark.isNotEmpty()) {
                    sparklineCache[spec.symbol] = spark
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun fetchSingleYahooQuote(spec: InstrumentSpec): Boolean {
        val yahooSym = spec.yahooSymbol ?: return false
        return try {
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/${java.net.URLEncoder.encode(yahooSym, "UTF-8")}?interval=1m&range=1d"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val body = resp.body?.string() ?: return false
                val chart = JSONObject(body).optJSONObject("chart") ?: return false
                val result = chart.optJSONArray("result")?.optJSONObject(0) ?: return false
                val meta = result.optJSONObject("meta") ?: return false

                val price = meta.optDouble("regularMarketPrice", Double.NaN)
                if (price.isNaN() || price <= 0.0) return false
                val prevClose = meta.optDouble("chartPreviousClose", price)
                    .takeIf { !it.isNaN() && it > 0.0 } ?: price
                prevCloseCache[spec.symbol] = prevClose

                val pct = ((price - prevClose) / prevClose) * 100.0
                val halfSpread = (spec.defaultSpreadPips * spec.pipSize) * 0.5
                val high = meta.optDouble("regularMarketDayHigh", price).takeIf { !it.isNaN() && it > 0 } ?: price
                val low = meta.optDouble("regularMarketDayLow", price).takeIf { !it.isNaN() && it > 0 } ?: price
                val vol = meta.optDouble("regularMarketVolume", 0.0).takeIf { !it.isNaN() } ?: 0.0

                val spark = extractYahooSparkline(result)
                if (spark.isNotEmpty()) {
                    sparklineCache[spec.symbol] = spark
                }

                // Do not overwrite fresher Swissquote Spot FX BBO quote within 10s
                val lastSpot = spotUpdatedAtCache[spec.symbol] ?: 0L
                if (spec.spotPair != null && (System.currentTimeMillis() - lastSpot) < 10_000L) {
                    return true
                }

                upsertQuote(
                    spec = spec,
                    bid = price - halfSpread,
                    ask = price + halfSpread,
                    last = price,
                    changePct = pct,
                    high24h = high,
                    low24h = low,
                    volume24h = vol,
                    sourceLabel = if (spec.category == MarketCategory.CRYPTO) "YAHOO 1S" else "LIVE FX/CFD",
                    overrideSparkline = spark
                )
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchFrankfurterFxFallback() {
        try {
            val req = Request.Builder()
                .url("https://api.frankfurter.app/latest?from=USD&to=EUR,GBP,JPY,AUD,CAD,CHF")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val body = resp.body?.string() ?: return
                val rates = JSONObject(body).optJSONObject("rates") ?: return
                val eur = rates.optDouble("EUR", 0.0)
                val gbp = rates.optDouble("GBP", 0.0)
                val jpy = rates.optDouble("JPY", 0.0)
                val aud = rates.optDouble("AUD", 0.0)
                val cad = rates.optDouble("CAD", 0.0)
                val chf = rates.optDouble("CHF", 0.0)

                val mapped = mapOf(
                    "EURUSD" to if (eur > 0) 1.0 / eur else 0.0,
                    "GBPUSD" to if (gbp > 0) 1.0 / gbp else 0.0,
                    "USDJPY" to jpy,
                    "AUDUSD" to if (aud > 0) 1.0 / aud else 0.0,
                    "USDCAD" to cad,
                    "USDCHF" to chf
                )
                mapped.forEach { (sym, px) ->
                    if (px > 0.0) {
                        val spec = InstrumentCatalog.find(sym)
                        val half = spec.defaultSpreadPips * spec.pipSize * 0.5
                        upsertQuote(spec, px - half, px + half, px, 0.0, px, px, 0.0, "FX SPOT")
                    }
                }
                _apiHealth.value = _apiHealth.value.copy(
                    multiAssetFeedConnected = true,
                    lastFeedSyncMs = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Frankfurter fallback failed", e)
        }
    }

    private fun pollMt5BridgeTicks() {
        val base = mt5BridgeUrl
        if (base.isBlank()) return
        try {
            val symbols = InstrumentCatalog.allInstruments.joinToString(",") { it.mt5Symbol }
            val builder = Request.Builder().url("$base/ticks?symbols=$symbols")
            if (mt5Token.isNotBlank()) {
                builder.header("Authorization", "Bearer $mt5Token")
            }
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    _apiHealth.value = _apiHealth.value.copy(mt5BridgeConnected = false)
                    return
                }
                val body = resp.body?.string() ?: return
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val mt5Sym = obj.optString("symbol")
                    val bid = obj.optDouble("bid", Double.NaN)
                    val ask = obj.optDouble("ask", Double.NaN)
                    if (bid.isNaN() || ask.isNaN()) continue
                    val last = (bid + ask) / 2.0
                    val pct = obj.optDouble("changePct", 0.0)
                    InstrumentCatalog.allInstruments
                        .firstOrNull { it.mt5Symbol.equals(mt5Sym, ignoreCase = true) || it.symbol.equals(mt5Sym, ignoreCase = true) }
                        ?.let { spec ->
                            upsertQuote(spec, bid, ask, last, pct, last, last, 0.0, "MT5 BRIDGE")
                        }
                }
                _apiHealth.value = _apiHealth.value.copy(
                    mt5BridgeConnected = true,
                    lastFeedSyncMs = System.currentTimeMillis(),
                    statusNote = "MT5 Bridge + Real-Time WS Live"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "MT5 bridge poll failed: ${e.message}")
            _apiHealth.value = _apiHealth.value.copy(mt5BridgeConnected = false)
        }
    }

    private fun extractYahooSparkline(result: JSONObject): List<Double> {
        return try {
            val indicators = result.optJSONObject("indicators") ?: return emptyList()
            val quoteObj = indicators.optJSONArray("quote")?.optJSONObject(0) ?: return emptyList()
            val closeArr = quoteObj.optJSONArray("close") ?: return emptyList()
            val list = ArrayList<Double>()
            for (i in max(0, closeArr.length() - 32) until closeArr.length()) {
                val v = closeArr.optDouble(i, Double.NaN)
                if (!v.isNaN() && v > 0.0) list.add(v)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun upsertQuote(
        spec: InstrumentSpec,
        bid: Double,
        ask: Double,
        last: Double,
        changePct: Double,
        high24h: Double,
        low24h: Double,
        volume24h: Double,
        sourceLabel: String,
        overrideSparkline: List<Double>? = null
    ) {
        val currentMap = _quotes.value.toMutableMap()
        val prev = currentMap[spec.symbol]
        val spark = when {
            !overrideSparkline.isNullOrEmpty() -> overrideSparkline
            prev != null && prev.sparkline.size > 1 -> (prev.sparkline + last).takeLast(32)
            else -> sparklineCache[spec.symbol]?.let { (it + last).takeLast(32) } ?: listOf(last)
        }
        currentMap[spec.symbol] = MarketQuote(
            spec = spec,
            bid = bid,
            ask = ask,
            lastPrice = last,
            previousPrice = prev?.lastPrice ?: last,
            change24hPct = changePct,
            high24h = max(high24h, last),
            low24h = if (low24h > 0) min(low24h, last) else last,
            volume24h = volume24h,
            sparkline = spark,
            sourceLabel = sourceLabel,
            updatedAtMs = System.currentTimeMillis(),
            isLive = true,
            isStale = false
        )
        _quotes.value = currentMap
    }

    private fun evaluateStaleness() {
        val now = System.currentTimeMillis()
        val currentMap = _quotes.value
        if (currentMap.isEmpty()) return
        var changed = false
        val updated = currentMap.mapValues { (_, quote) ->
            val stale = (now - quote.updatedAtMs) > staleThresholdMs
            if (stale != quote.isStale) {
                changed = true
                quote.copy(isStale = stale, isLive = !stale)
            } else {
                quote
            }
        }
        if (changed) {
            _quotes.value = updated
        }
    }

    suspend fun fetchCandles(
        symbol: String,
        timeframe: Timeframe,
        limit: Int = 180
    ): Result<List<CandleBar>> = withContext(Dispatchers.IO) {
        val spec = InstrumentCatalog.find(symbol)
        val cacheKey = "${spec.symbol}_${timeframe.name}"

        // 1. Try MT5 Bridge historical bars if configured
        if (mt5BridgeUrl.isNotBlank() && spec.category != MarketCategory.CRYPTO) {
            try {
                val req = Request.Builder()
                    .url("$mt5BridgeUrl/candles?symbol=${spec.mt5Symbol}&tf=${timeframe.label}&limit=$limit")
                    .apply { if (mt5Token.isNotBlank()) header("Authorization", "Bearer $mt5Token") }
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        val list = (0 until arr.length()).map { i ->
                            val o = arr.getJSONObject(i)
                            CandleBar(
                                timestampMs = o.getLong("t"),
                                open = o.getDouble("o"),
                                high = o.getDouble("h"),
                                low = o.getDouble("l"),
                                close = o.getDouble("c"),
                                volume = o.optDouble("v", 100.0)
                            )
                        }
                        if (list.isNotEmpty()) {
                            candleCache[cacheKey] = list
                            return@withContext Result.success(list)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "MT5 candles unavailable, falling back to public feeds", e)
            }
        }

        // 2. Crypto: Binance Klines -> Kraken OHLC -> Coinbase Candles -> Binance.US -> Yahoo
        if (spec.category == MarketCategory.CRYPTO) {
            if (!binanceGeoBlocked && spec.binanceSymbol != null) {
                val binanceBars = fetchBinanceKlines(spec.binanceSymbol, timeframe.binanceInterval, limit)
                if (binanceBars.isNotEmpty()) {
                    candleCache[cacheKey] = binanceBars
                    return@withContext Result.success(binanceBars)
                }
            }
            if (spec.krakenPair != null) {
                val krakenBars = fetchKrakenOhlc(spec.krakenPair, timeframe, limit)
                if (krakenBars.size >= 30) {
                    candleCache[cacheKey] = krakenBars
                    return@withContext Result.success(krakenBars)
                }
            }
            if (spec.coinbaseSymbol != null) {
                val cbBars = fetchCoinbaseCandles(spec.coinbaseSymbol, timeframe, limit)
                if (cbBars.size >= 30) {
                    candleCache[cacheKey] = cbBars
                    return@withContext Result.success(cbBars)
                }
            }
            if (spec.binanceSymbol != null) {
                val binanceUsBars = fetchBinanceKlines(spec.binanceSymbol, timeframe.binanceInterval, limit, "https://api.binance.us")
                if (binanceUsBars.size >= 30) {
                    candleCache[cacheKey] = binanceUsBars
                    return@withContext Result.success(binanceUsBars)
                }
            }
            if (spec.yahooSymbol != null) {
                val yahooBars = fetchYahooCandles(spec.yahooSymbol, timeframe)
                if (yahooBars.isNotEmpty()) {
                    candleCache[cacheKey] = yahooBars
                    return@withContext Result.success(yahooBars)
                }
            }
        } else {
            // 3. Spot Metals (XAUUSD=X / XAGUSD=X) + Forex + Stocks + Indices via Yahoo Finance
            if (spec.yahooSymbol != null) {
                val yahooBars = fetchYahooCandles(spec.yahooSymbol, timeframe)
                if (yahooBars.size >= 30) {
                    candleCache[cacheKey] = yahooBars
                    return@withContext Result.success(yahooBars)
                }
            }

            // 4. For XAUUSD, if Yahoo Spot XAUUSD=X lacks intraday granularity, prefer 24/7 Spot Gold PAXG feeds (matches MT5 Spot price!) before futures fallback
            if (spec.symbol == "XAUUSD") {
                if (spec.krakenPair != null) {
                    val paxgKraken = fetchKrakenOhlc(spec.krakenPair, timeframe, limit)
                    if (paxgKraken.size >= 30) {
                        candleCache[cacheKey] = paxgKraken
                        return@withContext Result.success(paxgKraken)
                    }
                }
                if (spec.coinbaseSymbol != null) {
                    val paxgCb = fetchCoinbaseCandles(spec.coinbaseSymbol, timeframe, limit)
                    if (paxgCb.size >= 30) {
                        candleCache[cacheKey] = paxgCb
                        return@withContext Result.success(paxgCb)
                    }
                }
                if (!binanceGeoBlocked) {
                    val paxgBinance = fetchBinanceKlines("PAXGUSDT", timeframe.binanceInterval, limit)
                    if (paxgBinance.size >= 30) {
                        candleCache[cacheKey] = paxgBinance
                        return@withContext Result.success(paxgBinance)
                    }
                }
            }

            // 5. Last-resort futures fallback (e.g. SI=F / GC=F)
            if (spec.yahooFallbackSymbol != null) {
                val fbBars = fetchYahooCandles(spec.yahooFallbackSymbol, timeframe)
                if (fbBars.isNotEmpty()) {
                    candleCache[cacheKey] = fbBars
                    return@withContext Result.success(fbBars)
                }
            }
        }

        val cached = candleCache[cacheKey]
        if (!cached.isNullOrEmpty()) {
            return@withContext Result.success(cached)
        }
        Result.failure(IllegalStateException("Live market feed unavailable for ${spec.symbol} (${timeframe.label}). Check internet or MT5 bridge."))
    }

    private fun fetchBinanceKlines(
        binanceSym: String,
        interval: String,
        limit: Int,
        baseUrl: String = "https://api.binance.com"
    ): List<CandleBar> {
        return try {
            val url = "$baseUrl/api/v3/klines?symbol=$binanceSym&interval=$interval&limit=$limit"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (baseUrl.contains("binance.com")) handleBinanceHttpBlock(resp.code)
                    return emptyList()
                }
                val arr = JSONArray(resp.body?.string().orEmpty())
                val bars = ArrayList<CandleBar>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONArray(i)
                    bars.add(
                        CandleBar(
                            timestampMs = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble()
                        )
                    )
                }
                bars
            }
        } catch (e: Exception) {
            Log.w(TAG, "Binance klines failed for $binanceSym: ${e.message}")
            emptyList()
        }
    }

    private fun fetchKrakenOhlc(krakenPair: String, timeframe: Timeframe, limit: Int): List<CandleBar> {
        val intervalMin = timeframe.krakenIntervalMin ?: return emptyList()
        return try {
            val url = "https://api.kraken.com/0/public/OHLC?pair=$krakenPair&interval=$intervalMin"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                parseKrakenOhlc(resp.body?.string().orEmpty()).takeLast(limit)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Kraken OHLC failed for $krakenPair: ${e.message}")
            emptyList()
        }
    }

    private fun fetchCoinbaseCandles(productId: String, timeframe: Timeframe, limit: Int): List<CandleBar> {
        val gran = timeframe.coinbaseGranularitySec ?: return emptyList()
        return try {
            val url = "https://api.exchange.coinbase.com/products/$productId/candles?granularity=$gran"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                parseCoinbaseCandles(resp.body?.string().orEmpty()).takeLast(limit)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Coinbase candles failed for $productId: ${e.message}")
            emptyList()
        }
    }

    private fun fetchYahooCandles(yahooSym: String, timeframe: Timeframe): List<CandleBar> {
        return try {
            val encoded = java.net.URLEncoder.encode(yahooSym, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val result = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0)
                    ?: return emptyList()
                val timestamps = result.optJSONArray("timestamp") ?: return emptyList()
                val quote = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
                    ?: return emptyList()
                val opens = quote.optJSONArray("open") ?: return emptyList()
                val highs = quote.optJSONArray("high") ?: return emptyList()
                val lows = quote.optJSONArray("low") ?: return emptyList()
                val closes = quote.optJSONArray("close") ?: return emptyList()
                val vols = quote.optJSONArray("volume")

                val bars = ArrayList<CandleBar>()
                for (i in 0 until timestamps.length()) {
                    val o = opens.optDouble(i, Double.NaN)
                    val h = highs.optDouble(i, Double.NaN)
                    val l = lows.optDouble(i, Double.NaN)
                    val c = closes.optDouble(i, Double.NaN)
                    if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN()) continue
                    val v = vols?.optDouble(i, 100.0)?.takeIf { !it.isNaN() } ?: 100.0
                    bars.add(
                        CandleBar(
                            timestampMs = timestamps.getLong(i) * 1000L,
                            open = o,
                            high = h,
                            low = l,
                            close = c,
                            volume = max(v, 1.0)
                        )
                    )
                }
                bars
            }
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo candles failed for $yahooSym: ${e.message}")
            emptyList()
        }
    }

    companion object {
        internal fun parseSwissquoteBbo(jsonText: String): ParsedQuoteTick? {
            return try {
                val arr = JSONArray(jsonText)
                if (arr.length() == 0) return null
                val item = arr.optJSONObject(0) ?: return null
                val profiles = item.optJSONArray("spreadProfilePrices") ?: return null
                if (profiles.length() == 0) return null

                var chosen: JSONObject? = null
                for (i in 0 until profiles.length()) {
                    val p = profiles.optJSONObject(i) ?: continue
                    val name = p.optString("spreadProfile")
                    if (name.equals("Standard", ignoreCase = true) || name.equals("Prime", ignoreCase = true)) {
                        chosen = p
                        break
                    }
                    if (chosen == null) chosen = p
                }
                val entry = chosen ?: return null
                val bid = entry.optDouble("bid", Double.NaN)
                val ask = entry.optDouble("ask", Double.NaN)
                if (bid.isNaN() || ask.isNaN() || bid <= 0.0 || ask <= 0.0) return null
                ParsedQuoteTick(
                    bid = bid,
                    ask = max(ask, bid),
                    last = (bid + ask) / 2.0
                )
            } catch (_: Exception) {
                null
            }
        }

        internal fun parseCoinbaseWsTicker(jsonText: String): Pair<String, ParsedQuoteTick>? {
            return try {
                val root = JSONObject(jsonText)
                if (root.optString("type") != "ticker") return null
                val productId = root.optString("product_id").takeIf { it.isNotBlank() } ?: return null
                val last = root.optString("price").toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
                val bid = root.optString("best_bid").toDoubleOrNull()?.takeIf { it > 0.0 } ?: last
                val ask = root.optString("best_ask").toDoubleOrNull()?.takeIf { it > 0.0 } ?: last
                val open24h = root.optString("open_24h").toDoubleOrNull()?.takeIf { it > 0.0 }
                val high24h = root.optString("high_24h").toDoubleOrNull()?.takeIf { it > 0.0 }
                val low24h = root.optString("low_24h").toDoubleOrNull()?.takeIf { it > 0.0 }
                val vol24h = root.optString("volume_24h").toDoubleOrNull()
                val pct = open24h?.let { ((last - it) / it) * 100.0 }
                productId to ParsedQuoteTick(
                    bid = bid,
                    ask = ask,
                    last = last,
                    changePct = pct,
                    high24h = high24h,
                    low24h = low24h,
                    volume24h = vol24h
                )
            } catch (_: Exception) {
                null
            }
        }

        internal fun parseCoinbaseRestTicker(jsonText: String): ParsedQuoteTick? {
            return try {
                val root = JSONObject(jsonText)
                val last = root.optString("price").toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
                val bid = root.optString("bid").toDoubleOrNull()?.takeIf { it > 0.0 } ?: last
                val ask = root.optString("ask").toDoubleOrNull()?.takeIf { it > 0.0 } ?: last
                val vol = root.optString("volume").toDoubleOrNull()
                ParsedQuoteTick(
                    bid = bid,
                    ask = ask,
                    last = last,
                    volume24h = vol
                )
            } catch (_: Exception) {
                null
            }
        }

        internal fun parseCoinbaseCandles(jsonText: String): List<CandleBar> {
            return try {
                val arr = JSONArray(jsonText)
                val bars = ArrayList<CandleBar>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    if (row.length() < 6) continue
                    val tsMs = row.getLong(0) * 1000L
                    val low = row.getDouble(1)
                    val high = row.getDouble(2)
                    val open = row.getDouble(3)
                    val close = row.getDouble(4)
                    val vol = max(row.getDouble(5), 1.0)
                    bars.add(CandleBar(tsMs, open, high, low, close, vol))
                }
                bars.sortedBy { it.timestampMs }
            } catch (_: Exception) {
                emptyList()
            }
        }

        internal fun parseKrakenTickers(jsonText: String): Map<String, ParsedQuoteTick> {
            return try {
                val root = JSONObject(jsonText)
                val errArr = root.optJSONArray("error")
                if (errArr != null && errArr.length() > 0 && root.optJSONObject("result") == null) {
                    return emptyMap()
                }
                val result = root.optJSONObject("result") ?: return emptyMap()
                val out = LinkedHashMap<String, ParsedQuoteTick>()
                val keys = result.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = result.optJSONObject(key) ?: continue
                    val ask = obj.optJSONArray("a")?.optString(0)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: continue
                    val bid = obj.optJSONArray("b")?.optString(0)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: continue
                    val last = obj.optJSONArray("c")?.optString(0)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: ((bid + ask) / 2.0)
                    val vol = obj.optJSONArray("v")?.optString(1)?.toDoubleOrNull()
                    val low = obj.optJSONArray("l")?.optString(1)?.toDoubleOrNull()
                    val high = obj.optJSONArray("h")?.optString(1)?.toDoubleOrNull()
                    val open = obj.optString("o").toDoubleOrNull()?.takeIf { it > 0.0 }
                    val pct = open?.let { ((last - it) / it) * 100.0 }
                    out[key] = ParsedQuoteTick(
                        bid = bid,
                        ask = ask,
                        last = last,
                        changePct = pct,
                        high24h = high,
                        low24h = low,
                        volume24h = vol
                    )
                }
                out
            } catch (_: Exception) {
                emptyMap()
            }
        }

        internal fun matchKrakenResultForPair(map: Map<String, ParsedQuoteTick>, pair: String): ParsedQuoteTick? {
            if (map.isEmpty()) return null
            map[pair]?.let { return it }
            val aliases = when (pair.uppercase()) {
                "XBTUSD" -> listOf("XXBTZUSD", "XBTUSD")
                "ETHUSD" -> listOf("XETHZUSD", "ETHUSD")
                "XRPUSD" -> listOf("XXRPZUSD", "XRPUSD")
                else -> listOf(pair.uppercase(), "X${pair.uppercase()}")
            }
            for (alias in aliases) {
                map[alias]?.let { return it }
            }
            return map.entries.firstOrNull { (k, _) ->
                k.contains(pair.removeSuffix("USD"), ignoreCase = true)
            }?.value
        }

        internal fun parseKrakenOhlc(jsonText: String): List<CandleBar> {
            return try {
                val root = JSONObject(jsonText)
                val result = root.optJSONObject("result") ?: return emptyList()
                val keys = result.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "last") continue
                    val arr = result.optJSONArray(key) ?: continue
                    val bars = ArrayList<CandleBar>(arr.length())
                    for (i in 0 until arr.length()) {
                        val row = arr.optJSONArray(i) ?: continue
                        if (row.length() < 7) continue
                        val tsMs = row.getLong(0) * 1000L
                        val open = row.getString(1).toDouble()
                        val high = row.getString(2).toDouble()
                        val low = row.getString(3).toDouble()
                        val close = row.getString(4).toDouble()
                        val vol = max(row.getString(6).toDoubleOrNull() ?: 1.0, 1.0)
                        bars.add(CandleBar(tsMs, open, high, low, close, vol))
                    }
                    return bars.sortedBy { it.timestampMs }
                }
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
