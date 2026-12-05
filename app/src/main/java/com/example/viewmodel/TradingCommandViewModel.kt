package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AgentOrchestratorRepository
import com.example.ai.FirebaseConfigImporter
import com.example.data.backtest.BacktestEngine
import com.example.data.local.BacktestRecordEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PersistedTradingState
import com.example.data.local.SecureCredentialStore
import com.example.data.local.SignalRecordEntity
import com.example.data.local.TradeLogEntity
import com.example.data.local.TradingDatabase
import com.example.data.local.TradingPreferencesStore
import com.example.data.market.InstrumentCatalog
import com.example.data.market.MarketDataRepository
import com.example.data.market.TechnicalAnalysisEngine
import com.example.model.AgentRole
import com.example.model.AiAgentReport
import com.example.model.AiOrchestrationState
import com.example.model.ApiConnectionConfig
import com.example.model.ApiHealthStatus
import com.example.model.BacktestConfig
import com.example.model.BacktestReport
import com.example.model.CandleBar
import com.example.model.MarketCategory
import com.example.model.MarketQuote
import com.example.model.OpenPosition
import com.example.model.OperatingMode
import com.example.model.RiskSettings
import com.example.model.ScannerFilterType
import com.example.model.ScannerOpportunity
import com.example.model.SignalAction
import com.example.model.TechnicalSnapshot
import com.example.model.Timeframe
import com.example.model.TradingEnvironment
import com.example.model.TradingSignal
import com.example.notifications.SignalNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val TAG = "TradingViewModel"

sealed interface ChartUiState {
    data object Loading : ChartUiState
    data class Ready(
        val symbol: String,
        val timeframe: Timeframe,
        val bars: List<CandleBar>,
        val technical: TechnicalSnapshot
    ) : ChartUiState
    data class Error(val message: String) : ChartUiState
}

sealed interface BacktestUiState {
    data object Idle : BacktestUiState
    data object Running : BacktestUiState
    data class Success(val report: BacktestReport) : BacktestUiState
    data class Error(val message: String) : BacktestUiState
}

class TradingCommandViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = TradingDatabase.getInstance(application).tradingDao()
    private val prefsStore = TradingPreferencesStore(application)
    private val credentialStore = SecureCredentialStore(application)
    private val marketRepo = MarketDataRepository()
    private val aiOrchestrator = AgentOrchestratorRepository(application)

    private val _isFirebaseConfigured = MutableStateFlow(
        FirebaseConfigImporter.isFirebaseConfigured(application)
    )
    val isFirebaseConfigured: StateFlow<Boolean> = _isFirebaseConfigured.asStateFlow()

    val quotes: StateFlow<Map<String, MarketQuote>> = marketRepo.quotes
    val apiHealth: StateFlow<ApiHealthStatus> = marketRepo.apiHealth

    val persistedState: StateFlow<PersistedTradingState> = prefsStore.stateFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersistedTradingState())

    val tradeLogs: StateFlow<List<TradeLogEntity>> = dao.observeTradeLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<NotificationEntity>> = dao.observeNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedBacktests: StateFlow<List<BacktestRecordEntity>> = dao.observeBacktests()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedSymbol = MutableStateFlow("BTCUSDT")
    val selectedSymbol: StateFlow<String> = _selectedSymbol.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(Timeframe.M15)
    val selectedTimeframe: StateFlow<Timeframe> = _selectedTimeframe.asStateFlow()

    private val _chartState = MutableStateFlow<ChartUiState>(ChartUiState.Loading)
    val chartState: StateFlow<ChartUiState> = _chartState.asStateFlow()

    private val _signals = MutableStateFlow<List<TradingSignal>>(emptyList())
    val signals: StateFlow<List<TradingSignal>> = _signals.asStateFlow()

    private val _scannerOpportunities = MutableStateFlow<List<ScannerOpportunity>>(emptyList())
    val scannerOpportunities: StateFlow<List<ScannerOpportunity>> = _scannerOpportunities.asStateFlow()

    private val _chartsScannedCount = MutableStateFlow(0)
    val chartsScannedCount: StateFlow<Int> = _chartsScannedCount.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _openPositions = MutableStateFlow<List<OpenPosition>>(emptyList())
    val openPositions: StateFlow<List<OpenPosition>> = _openPositions.asStateFlow()

    private val _agentOrchestration = MutableStateFlow(
        AiOrchestrationState(
            agentReports = AgentRole.entries.map { role ->
                AiAgentReport(
                    role = role,
                    stance = SignalAction.HOLD,
                    confidence = 0,
                    summary = role.specialty,
                    keyMetric = "READY",
                    isOnline = true
                )
            }
        )
    )
    val agentOrchestration: StateFlow<AiOrchestrationState> = _agentOrchestration.asStateFlow()

    private val _backtestState = MutableStateFlow<BacktestUiState>(BacktestUiState.Idle)
    val backtestState: StateFlow<BacktestUiState> = _backtestState.asStateFlow()

    private val _apiConfig = MutableStateFlow(credentialStore.loadConfig())
    val apiConfig: StateFlow<ApiConnectionConfig> = _apiConfig.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _liveClockMs = MutableStateFlow(System.currentTimeMillis())
    val liveClockMs: StateFlow<Long> = _liveClockMs.asStateFlow()

    private val notifiedSignalKeys = mutableSetOf<String>()

    val unreadNotificationCount: StateFlow<Int> = combine(notifications) { list ->
        list.first().count { !it.isRead }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        SignalNotificationHelper.ensureChannel(application)
        val initialCreds = _apiConfig.value
        marketRepo.updateBridgeConfig(
            url = initialCreds.mt5BridgeUrl,
            token = initialCreds.mt5BridgeToken,
            staleSec = persistedState.value.riskSettings.staleDataThresholdSec
        )
        marketRepo.startRealTimeFeeds()

        loadChart(_selectedSymbol.value, _selectedTimeframe.value)
        runMarketScan()
        observeRealTimeTicksForPositionsAndChart()
        startLive1SecondClock()
    }

    private fun startLive1SecondClock() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _liveClockMs.value = System.currentTimeMillis()
            }
        }
        viewModelScope.launch {
            marketRepo.liveKlineTicks.collect { (sym, liveBar) ->
                val chart = _chartState.value
                if (chart is ChartUiState.Ready && chart.symbol == sym && chart.bars.isNotEmpty()) {
                    val lastBar = chart.bars.last()
                    val updatedBars = if (liveBar.timestampMs > lastBar.timestampMs) {
                        (chart.bars + liveBar).takeLast(200)
                    } else {
                        chart.bars.dropLast(1) + liveBar
                    }
                    val updatedTech = TechnicalAnalysisEngine.analyze(chart.symbol, chart.timeframe, updatedBars)
                    if (updatedTech != null) {
                        _chartState.value = chart.copy(bars = updatedBars, technical = updatedTech)
                    }
                }
            }
        }
    }

    private fun observeRealTimeTicksForPositionsAndChart() {
        viewModelScope.launch {
            quotes.collect { quoteMap ->
                // 1. Update active chart's live candle on every 1s tick (with bucket rollover)
                val chart = _chartState.value
                if (chart is ChartUiState.Ready) {
                    val liveQuote = quoteMap[chart.symbol]
                    if (liveQuote != null && chart.bars.isNotEmpty()) {
                        val lastBar = chart.bars.last()
                        val tfMs = chart.timeframe.intervalMs
                        val nowBucket = (System.currentTimeMillis() / tfMs) * tfMs
                        val lastBucket = (lastBar.timestampMs / tfMs) * tfMs

                        val updatedBars: List<CandleBar>? = when {
                            nowBucket > lastBucket -> {
                                val newBar = CandleBar(
                                    timestampMs = nowBucket,
                                    open = lastBar.close,
                                    high = max(lastBar.close, liveQuote.lastPrice),
                                    low = min(lastBar.close, liveQuote.lastPrice),
                                    close = liveQuote.lastPrice,
                                    volume = 1.0
                                )
                                (chart.bars + newBar).takeLast(200)
                            }
                            abs(lastBar.close - liveQuote.lastPrice) > 1e-8 -> {
                                val updatedLast = lastBar.copy(
                                    close = liveQuote.lastPrice,
                                    high = max(lastBar.high, liveQuote.lastPrice),
                                    low = min(lastBar.low, liveQuote.lastPrice)
                                )
                                chart.bars.dropLast(1) + updatedLast
                            }
                            else -> null
                        }

                        if (updatedBars != null) {
                            val updatedTech = TechnicalAnalysisEngine.analyze(chart.symbol, chart.timeframe, updatedBars)
                            if (updatedTech != null) {
                                _chartState.value = chart.copy(bars = updatedBars, technical = updatedTech)
                            }
                        }
                    }
                }

                // 2. Mark-to-market open positions & enforce SL/TP/Trailing stops
                val currentPositions = _openPositions.value
                if (currentPositions.isNotEmpty()) {
                    val settings = persistedState.value.riskSettings
                    val remaining = mutableListOf<OpenPosition>()
                    for (pos in currentPositions) {
                        val q = quoteMap[pos.symbol]
                        if (q == null) {
                            remaining.add(pos)
                            continue
                        }
                        val markPrice = if (pos.side == SignalAction.BUY) q.bid else q.ask
                        var updatedSl = pos.stopLoss

                        // Trailing stop ratchet
                        if (settings.trailingStopEnabled && pos.trailingStopDistance != null) {
                            if (pos.side == SignalAction.BUY) {
                                val candidateSl = markPrice - pos.trailingStopDistance
                                if (candidateSl > updatedSl) updatedSl = candidateSl
                            } else {
                                val candidateSl = markPrice + pos.trailingStopDistance
                                if (candidateSl < updatedSl) updatedSl = candidateSl
                            }
                        }

                        val hitSl = if (pos.side == SignalAction.BUY) markPrice <= updatedSl else markPrice >= updatedSl
                        val hitTp = if (pos.side == SignalAction.BUY) markPrice >= pos.takeProfit2 else markPrice <= pos.takeProfit2

                        if (hitSl || hitTp) {
                            val reason = if (hitTp) "TP2 Hit" else "Stop Loss / Trailing Stop Hit"
                            finalizeClosePosition(pos.copy(currentPrice = markPrice, stopLoss = updatedSl), markPrice, reason)
                        } else {
                            remaining.add(pos.copy(currentPrice = markPrice, stopLoss = updatedSl))
                        }
                    }
                    _openPositions.value = remaining
                }

                // 3. Auto Trading Mode B evaluation
                val state = persistedState.value
                if (state.operatingMode == OperatingMode.AUTO_TRADING && !state.isEmergencyStopped) {
                    evaluateAutoTradingTriggers(quoteMap, state)
                }
            }
        }
    }

    private suspend fun evaluateAutoTradingTriggers(
        quoteMap: Map<String, MarketQuote>,
        state: PersistedTradingState
    ) {
        val candidate = _signals.value.firstOrNull {
            (it.action == SignalAction.BUY || it.action == SignalAction.SELL) &&
                it.confidence >= 72 &&
                it.riskAgentApproved &&
                _openPositions.value.none { open -> open.symbol == it.symbol }
        } ?: return

        val quote = quoteMap[candidate.symbol] ?: return
        if (quote.isStale) return
        if (_openPositions.value.size >= state.riskSettings.maxOpenPositions) return

        executeTradeFromSignal(candidate, isAuto = true)
    }

    fun selectSymbolAndTimeframe(symbol: String, timeframe: Timeframe = _selectedTimeframe.value) {
        _selectedSymbol.value = symbol
        _selectedTimeframe.value = timeframe
        loadChart(symbol, timeframe)
    }

    fun selectTimeframe(timeframe: Timeframe) {
        _selectedTimeframe.value = timeframe
        loadChart(_selectedSymbol.value, timeframe)
    }

    fun loadChart(symbol: String, timeframe: Timeframe) {
        marketRepo.setActiveChartSubscription(symbol, timeframe)
        viewModelScope.launch {
            _chartState.value = ChartUiState.Loading
            val res = marketRepo.fetchCandles(symbol, timeframe, limit = 180)
            res.fold(
                onSuccess = { bars ->
                    val tech = TechnicalAnalysisEngine.analyze(symbol, timeframe, bars)
                    if (tech != null) {
                        _chartState.value = ChartUiState.Ready(symbol, timeframe, bars, tech)
                        recordSignalFromTechnical(tech)
                    } else {
                        _chartState.value = ChartUiState.Error("Insufficient historical candles to compute indicators for $symbol.")
                    }
                },
                onFailure = { err ->
                    _chartState.value = ChartUiState.Error(err.message ?: "Unable to fetch market chart data.")
                }
            )
        }
    }

    fun runMarketScan() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val foundOpportunities = mutableListOf<ScannerOpportunity>()
            val generatedSignals = mutableListOf<TradingSignal>()
            val scanTimeframe = _selectedTimeframe.value

            for (spec in InstrumentCatalog.allInstruments) {
                val res = marketRepo.fetchCandles(spec.symbol, scanTimeframe, limit = 100)
                res.onSuccess { bars ->
                    _chartsScannedCount.value += 1
                    val snap = TechnicalAnalysisEngine.analyze(spec.symbol, scanTimeframe, bars)
                    if (snap != null) {
                        val setupType = classifyScannerSetup(snap, bars)
                        val spark = bars.takeLast(24).map { it.close }
                        val firstClose = bars.firstOrNull()?.close ?: snap.currentPrice
                        val pct = if (firstClose > 0) ((snap.currentPrice - firstClose) / firstClose) * 100.0 else 0.0

                        foundOpportunities.add(
                            ScannerOpportunity(
                                symbol = spec.symbol,
                                category = spec.category,
                                timeframe = scanTimeframe,
                                action = snap.consensusAction,
                                confidence = snap.consensusConfidence,
                                setupType = setupType,
                                setupReason = snap.technicalSummary,
                                sparkline = spark,
                                lastPrice = snap.currentPrice,
                                changePct = pct
                            )
                        )

                        val signal = buildSignalFromSnapshot(snap)
                        generatedSignals.add(signal)
                    }
                }
                delay(40L)
            }

            if (foundOpportunities.isNotEmpty()) {
                _scannerOpportunities.value = foundOpportunities.sortedByDescending { it.confidence }
                val existingAi = _signals.value.filter { it.isAiVerified }
                val merged = (existingAi + generatedSignals)
                    .distinctBy { "${it.symbol}_${it.timeframe}_${it.isAiVerified}" }
                    .sortedByDescending { it.confidence }
                _signals.value = merged

                // Trigger notification for strongest new signal
                merged.firstOrNull {
                    (it.action == SignalAction.BUY || it.action == SignalAction.SELL) && it.confidence >= 72
                }?.let { topSig ->
                    maybeNotifySignal(topSig)
                }
            }
            _isScanning.value = false
        }
    }

    private fun classifyScannerSetup(snap: TechnicalSnapshot, bars: List<CandleBar>): ScannerFilterType {
        return when {
            snap.atr14 / snap.currentPrice > 0.025 -> ScannerFilterType.HIGH_RISK
            snap.liquidityZone.contains("Sweep") || snap.liquidityZone.contains("Liquidity Pool") ->
                ScannerFilterType.LIQUIDITY_SWEEP
            snap.volumeProfile.contains("High Volume") -> ScannerFilterType.HIGH_VOLUME
            snap.candlestickPattern.contains("Engulfing") || snap.candlestickPattern.contains("Hammer") ||
                snap.candlestickPattern.contains("Shooting Star") -> ScannerFilterType.REVERSAL
            snap.marketStructure.contains("BOS") -> ScannerFilterType.BREAKOUT
            snap.consensusAction == SignalAction.BUY -> ScannerFilterType.BULLISH
            snap.consensusAction == SignalAction.SELL -> ScannerFilterType.BEARISH
            else -> ScannerFilterType.ALL
        }
    }

    private fun buildSignalFromSnapshot(snap: TechnicalSnapshot): TradingSignal {
        val spec = InstrumentCatalog.find(snap.symbol)
        val riskApproved = evaluateRiskApproval(snap.symbol, snap.recommendedStopLoss, snap.currentPrice)
        return TradingSignal(
            id = "${snap.symbol}_${snap.timeframe.label}",
            symbol = snap.symbol,
            category = spec.category,
            timeframe = snap.timeframe,
            action = if (riskApproved.first) snap.consensusAction else SignalAction.NO_TRADE,
            entryLow = snap.recommendedEntryLow,
            entryHigh = snap.recommendedEntryHigh,
            stopLoss = snap.recommendedStopLoss,
            tp1 = snap.tp1,
            tp2 = snap.tp2,
            tp3 = snap.tp3,
            riskReward = snap.riskRewardRatio,
            confidence = snap.consensusConfidence,
            marketDirection = snap.trendDirection,
            technicalExplanation = snap.technicalSummary,
            fundamentalNewsImpact = "Multi-indicator live technical consensus (${snap.bullishScore} Bull vs ${snap.bearishScore} Bear points). Run 11 AI Agents for deep macro synthesis.",
            invalidationConditions = snap.invalidationCondition,
            createdAtMs = System.currentTimeMillis(),
            isAiVerified = false,
            riskAgentApproved = riskApproved.first,
            riskAgentNote = riskApproved.second,
            sourceTag = "Technical Consensus"
        )
    }

    private fun recordSignalFromTechnical(snap: TechnicalSnapshot) {
        val sig = buildSignalFromSnapshot(snap)
        val updated = (_signals.value.filterNot { it.symbol == sig.symbol && !it.isAiVerified } + sig)
            .sortedByDescending { it.confidence }
        _signals.value = updated
        if ((sig.action == SignalAction.BUY || sig.action == SignalAction.SELL) && sig.confidence >= 74) {
            maybeNotifySignal(sig)
        }
    }

    private fun maybeNotifySignal(sig: TradingSignal) {
        val key = "${sig.symbol}_${sig.timeframe.label}_${sig.action.name}"
        if (!notifiedSignalKeys.add(key)) return

        viewModelScope.launch {
            val title = "${sig.action.label} Signal: ${sig.symbol} (${sig.timeframe.label})"
            val body = "Confidence ${sig.confidence}% | Entry ${formatPrice(sig.symbol, sig.entryLow)} | SL ${formatPrice(sig.symbol, sig.stopLoss)} | TP1 ${formatPrice(sig.symbol, sig.tp1)}"
            dao.insertNotification(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    message = body,
                    type = "SIGNAL",
                    symbol = sig.symbol,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            if (persistedState.value.pushAlertsEnabled) {
                SignalNotificationHelper.postSignalNotification(
                    context = getApplication(),
                    title = title,
                    body = body,
                    notificationId = key.hashCode()
                )
            }
        }
    }

    fun runElevenAiAgents(symbol: String = _selectedSymbol.value, timeframe: Timeframe = _selectedTimeframe.value) {
        viewModelScope.launch {
            _agentOrchestration.value = _agentOrchestration.value.copy(
                isAnalyzing = true,
                symbol = symbol,
                timeframe = timeframe,
                errorMessage = null
            )
            try {
                val quote = quotes.value[symbol] ?: run {
                    // Attempt fetch if quote isn't cached yet
                    val barsRes = marketRepo.fetchCandles(symbol, timeframe, 120)
                    val bars = barsRes.getOrThrow()
                    val last = bars.last().close
                    val spec = InstrumentCatalog.find(symbol)
                    MarketQuote(
                        spec = spec,
                        bid = last,
                        ask = last,
                        lastPrice = last,
                        previousPrice = last,
                        change24hPct = 0.0,
                        high24h = bars.maxOf { it.high },
                        low24h = bars.minOf { it.low },
                        volume24h = bars.sumOf { it.volume },
                        sparkline = bars.takeLast(24).map { it.close },
                        sourceLabel = "LIVE FEED",
                        updatedAtMs = System.currentTimeMillis(),
                        isLive = true
                    )
                }

                val chartReady = _chartState.value as? ChartUiState.Ready
                val tech = if (chartReady != null && chartReady.symbol == symbol && chartReady.timeframe == timeframe) {
                    chartReady.technical
                } else {
                    val bars = marketRepo.fetchCandles(symbol, timeframe, 150).getOrThrow()
                    TechnicalAnalysisEngine.analyze(symbol, timeframe, bars)
                        ?: throw IllegalStateException("Insufficient candles for AI agent analysis.")
                }

                val state = persistedState.value
                val dailyPnl = computeTodayPnl()
                val latestBt = (backtestState.value as? BacktestUiState.Success)?.report

                val output = aiOrchestrator.evaluateElevenAgents(
                    quote = quote,
                    technical = tech,
                    riskSettings = state.riskSettings,
                    openPositions = _openPositions.value,
                    accountEquity = currentAccountEquity(),
                    dailyPnl = dailyPnl,
                    isEmergencyStopped = state.isEmergencyStopped,
                    latestBacktest = latestBt,
                    geminiApiKey = _apiConfig.value.geminiApiKey
                )

                _agentOrchestration.value = AiOrchestrationState(
                    isAnalyzing = false,
                    symbol = symbol,
                    timeframe = timeframe,
                    agentReports = output.reports,
                    chiefSummary = output.chiefSummary,
                    errorMessage = null,
                    lastCompletedAtMs = System.currentTimeMillis()
                )

                // Store AI-verified signal
                val updatedSignals = listOf(output.signal) + _signals.value.filterNot {
                    it.symbol == output.signal.symbol && it.isAiVerified
                }
                _signals.value = updatedSignals

                dao.insertSignal(
                    SignalRecordEntity(
                        id = output.signal.id,
                        symbol = output.signal.symbol,
                        category = output.signal.category.label,
                        timeframe = output.signal.timeframe.label,
                        action = output.signal.action.label,
                        entryLow = output.signal.entryLow,
                        entryHigh = output.signal.entryHigh,
                        stopLoss = output.signal.stopLoss,
                        tp1 = output.signal.tp1,
                        tp2 = output.signal.tp2,
                        tp3 = output.signal.tp3,
                        riskReward = output.signal.riskReward,
                        confidence = output.signal.confidence,
                        marketDirection = output.signal.marketDirection,
                        technicalExplanation = output.signal.technicalExplanation,
                        fundamentalNewsImpact = output.signal.fundamentalNewsImpact,
                        invalidationConditions = output.signal.invalidationConditions,
                        isAiVerified = true,
                        riskAgentApproved = output.signal.riskAgentApproved,
                        riskAgentNote = output.signal.riskAgentNote,
                        createdAtMs = output.signal.createdAtMs
                    )
                )

                maybeNotifySignal(output.signal)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "11 AI agents timed out", e)
                _agentOrchestration.value = _agentOrchestration.value.copy(
                    isAnalyzing = false,
                    errorMessage = "11-Agent AI analysis timed out. Please retry."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "11 AI agents failed", e)
                _agentOrchestration.value = _agentOrchestration.value.copy(
                    isAnalyzing = false,
                    errorMessage = e.localizedMessage ?: "AI agent orchestration failed."
                )
            }
        }
    }

    private fun evaluateRiskApproval(symbol: String, stopLoss: Double, entryPrice: Double): Pair<Boolean, String> {
        val state = persistedState.value
        val risk = state.riskSettings
        if (state.isEmergencyStopped) return false to "Emergency STOP ALL active"
        if (risk.requireStopLoss && (stopLoss <= 0.0 || abs(entryPrice - stopLoss) < 1e-8)) {
            return false to "Invalid or missing Stop Loss"
        }
        if (_openPositions.value.size >= risk.maxOpenPositions) {
            return false to "Max open positions (${risk.maxOpenPositions}) reached"
        }
        if (_openPositions.value.any { it.symbol == symbol }) {
            return false to "Duplicate order blocked for $symbol"
        }
        val equity = currentAccountEquity().coerceAtLeast(1.0)
        val dailyLossPct = (-computeTodayPnl() / equity) * 100.0
        if (dailyLossPct >= risk.maxDailyLossPct) {
            return false to "Daily loss cap (${risk.maxDailyLossPct}%) exceeded"
        }
        val ddPct = ((state.startingBalanceUsd - equity) / state.startingBalanceUsd) * 100.0
        if (ddPct >= risk.maxDrawdownPct) {
            return false to "Max account drawdown (${risk.maxDrawdownPct}%) exceeded"
        }
        val quote = quotes.value[symbol]
        if (quote?.isStale == true) {
            return false to "Stale market feed (> ${risk.staleDataThresholdSec}s)"
        }
        return true to "Approved by Risk Management Agent"
    }

    fun executeTradeFromSignal(signal: TradingSignal, isAuto: Boolean = false) {
        viewModelScope.launch {
            if (signal.action != SignalAction.BUY && signal.action != SignalAction.SELL) {
                _statusBanner.value = "Execution blocked: ${signal.action.label} is not an actionable entry."
                return@launch
            }
            val quote = quotes.value[signal.symbol]
            val entry = if (quote != null) {
                if (signal.action == SignalAction.BUY) quote.ask else quote.bid
            } else {
                (signal.entryLow + signal.entryHigh) / 2.0
            }

            val approval = evaluateRiskApproval(signal.symbol, signal.stopLoss, entry)
            if (!approval.first) {
                _statusBanner.value = "Risk Agent Veto: ${approval.second}"
                dao.insertNotification(
                    NotificationEntity(
                        id = UUID.randomUUID().toString(),
                        title = "Risk Agent Vetoed ${signal.symbol}",
                        message = approval.second,
                        type = "RISK_VETO",
                        symbol = signal.symbol,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                return@launch
            }

            val state = persistedState.value
            if (state.environment == TradingEnvironment.LIVE && !hasValidLiveCredentials()) {
                _statusBanner.value = "Live Trading blocked: Configure exchange/MT5 API keys in Settings first."
                return@launch
            }

            val equity = currentAccountEquity()
            val riskDollars = equity * (state.riskSettings.riskPerTradePct / 100.0)
            val stopDist = abs(entry - signal.stopLoss).coerceAtLeast(entry * 0.001)
            val maxNotional = equity * (state.riskSettings.maxExposurePct / 100.0)
            val rawUnits = riskDollars / stopDist
            val units = min(rawUnits, maxNotional / entry.coerceAtLeast(1e-6))

            val pos = OpenPosition(
                id = UUID.randomUUID().toString(),
                symbol = signal.symbol,
                side = signal.action,
                entryPrice = entry,
                currentPrice = entry,
                units = units,
                stopLoss = signal.stopLoss,
                takeProfit1 = signal.tp1,
                takeProfit2 = signal.tp2,
                takeProfit3 = signal.tp3,
                trailingStopDistance = if (state.riskSettings.trailingStopEnabled) stopDist else null,
                openedAtMs = System.currentTimeMillis(),
                environment = state.environment,
                sourceAgent = if (isAuto) "Auto Execution Agent" else signal.sourceTag
            )

            _openPositions.value = _openPositions.value + pos
            dao.insertTradeLog(
                TradeLogEntity(
                    id = pos.id,
                    symbol = pos.symbol,
                    side = pos.side.label,
                    entryPrice = pos.entryPrice,
                    exitPrice = null,
                    units = pos.units,
                    stopLoss = pos.stopLoss,
                    takeProfit1 = pos.takeProfit1,
                    takeProfit2 = pos.takeProfit2,
                    takeProfit3 = pos.takeProfit3,
                    pnlUsd = 0.0,
                    feesUsd = entry * units * 0.0005,
                    status = "OPEN",
                    environment = state.environment.name,
                    sourceAgent = pos.sourceAgent,
                    note = "Opened with SL ${formatPrice(pos.symbol, pos.stopLoss)}",
                    openedAtMs = pos.openedAtMs,
                    closedAtMs = null
                )
            )
            dao.insertNotification(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    title = "${state.environment.name} ${pos.side.label} Executed: ${pos.symbol}",
                    message = "Entry ${formatPrice(pos.symbol, entry)} | Risk ${state.riskSettings.riskPerTradePct}%",
                    type = "EXECUTION",
                    symbol = pos.symbol,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            _statusBanner.value = "${state.environment.name} ${pos.side.label} opened on ${pos.symbol} @ ${formatPrice(pos.symbol, entry)}"
        }
    }

    fun closePositionManually(positionId: String) {
        viewModelScope.launch {
            val pos = _openPositions.value.firstOrNull { it.id == positionId } ?: return@launch
            val q = quotes.value[pos.symbol]
            val exitPrice = q?.let { if (pos.side == SignalAction.BUY) it.bid else it.ask } ?: pos.currentPrice
            _openPositions.value = _openPositions.value.filterNot { it.id == positionId }
            finalizeClosePosition(pos, exitPrice, "Manual Close")
        }
    }

    private suspend fun finalizeClosePosition(pos: OpenPosition, exitPrice: Double, reason: String) {
        val grossPnl = if (pos.side == SignalAction.BUY) {
            (exitPrice - pos.entryPrice) * pos.units
        } else {
            (pos.entryPrice - exitPrice) * pos.units
        }
        val fees = (pos.entryPrice + exitPrice) * pos.units * 0.0004
        val netPnl = grossPnl - fees

        if (pos.environment == TradingEnvironment.PAPER) {
            prefsStore.updatePaperBalance(persistedState.value.paperBalanceUsd + netPnl)
            prefsStore.setDemoValidationPassed(true)
        }

        dao.insertTradeLog(
            TradeLogEntity(
                id = pos.id,
                symbol = pos.symbol,
                side = pos.side.label,
                entryPrice = pos.entryPrice,
                exitPrice = exitPrice,
                units = pos.units,
                stopLoss = pos.stopLoss,
                takeProfit1 = pos.takeProfit1,
                takeProfit2 = pos.takeProfit2,
                takeProfit3 = pos.takeProfit3,
                pnlUsd = netPnl,
                feesUsd = fees,
                status = "CLOSED",
                environment = pos.environment.name,
                sourceAgent = pos.sourceAgent,
                note = reason,
                openedAtMs = pos.openedAtMs,
                closedAtMs = System.currentTimeMillis()
            )
        )
        dao.insertNotification(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                title = "Closed ${pos.symbol} (${pos.side.label})",
                message = "$reason | Net P/L: ${if (netPnl >= 0) "+" else ""}${"%.2f".format(netPnl)} USD",
                type = "EXECUTION",
                symbol = pos.symbol,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    fun triggerEmergencyStopAll() {
        viewModelScope.launch {
            prefsStore.setEmergencyStopped(true)
            prefsStore.setOperatingMode(OperatingMode.SIGNAL_ONLY)
            val toClose = _openPositions.value
            _openPositions.value = emptyList()
            for (pos in toClose) {
                val q = quotes.value[pos.symbol]
                val exit = q?.lastPrice ?: pos.currentPrice
                finalizeClosePosition(pos, exit, "Emergency STOP ALL")
            }
            dao.insertNotification(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    title = "EMERGENCY STOP ALL TRIGGERED",
                    message = "Automated trading disabled and ${toClose.size} open position(s) closed immediately.",
                    type = "RISK_VETO",
                    symbol = null,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            _statusBanner.value = "EMERGENCY STOP ALL: Automated trading halted & positions closed."
        }
    }

    fun resumeTradingSafety() {
        viewModelScope.launch {
            prefsStore.setEmergencyStopped(false)
            _statusBanner.value = "Safety guard armed. Trading ready in ${persistedState.value.environment.name} mode."
        }
    }

    fun setOperatingMode(mode: OperatingMode) {
        viewModelScope.launch {
            if (mode == OperatingMode.AUTO_TRADING && persistedState.value.isEmergencyStopped) {
                prefsStore.setEmergencyStopped(false)
            }
            prefsStore.setOperatingMode(mode)
        }
    }

    fun attemptActivateLiveTrading(): Pair<Boolean, String> {
        val state = persistedState.value
        if (!state.demoValidationPassed) {
            return false to "Complete at least one paper trade or demo backtest validation before enabling Live Trading."
        }
        if (!hasValidLiveCredentials()) {
            return false to "Configure at least one Broker / Exchange API connection in Settings first."
        }
        viewModelScope.launch {
            prefsStore.setEnvironment(TradingEnvironment.LIVE)
        }
        return true to "Live Trading activated with Risk Management guardrails."
    }

    fun switchToPaperTrading() {
        viewModelScope.launch {
            prefsStore.setEnvironment(TradingEnvironment.PAPER)
        }
    }

    private fun hasValidLiveCredentials(): Boolean {
        val c = _apiConfig.value
        return (c.binanceApiKey.isNotBlank() && c.binanceApiSecret.isNotBlank() && c.binanceWithdrawalsDisabledConfirmed) ||
            c.mt5BridgeUrl.isNotBlank() ||
            (c.stockApiKey.isNotBlank() && c.stockApiSecret.isNotBlank())
    }

    fun updateRiskSettings(newSettings: RiskSettings) {
        viewModelScope.launch {
            prefsStore.updateRiskSettings(newSettings)
            marketRepo.updateBridgeConfig(
                url = _apiConfig.value.mt5BridgeUrl,
                token = _apiConfig.value.mt5BridgeToken,
                staleSec = newSettings.staleDataThresholdSec
            )
        }
    }

    fun saveApiConfig(config: ApiConnectionConfig) {
        credentialStore.saveConfig(config)
        _apiConfig.value = config
        marketRepo.updateBridgeConfig(
            url = config.mt5BridgeUrl,
            token = config.mt5BridgeToken,
            staleSec = persistedState.value.riskSettings.staleDataThresholdSec
        )
        _statusBanner.value = "API credentials encrypted & saved in Android Keystore."
    }

    fun saveGeminiApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        val updated = _apiConfig.value.copy(geminiApiKey = cleaned)
        credentialStore.saveConfig(updated)
        _apiConfig.value = updated
        _agentOrchestration.value = _agentOrchestration.value.copy(errorMessage = null)
        _statusBanner.value = if (cleaned.isNotEmpty()) {
            "Gemini API key encrypted & saved. Tap Analyze to run 11 AI Agents."
        } else {
            "Gemini API key cleared."
        }
    }

    fun importGoogleServicesJson(rawJson: String) {
        val result = FirebaseConfigImporter.saveAndInitialize(getApplication(), rawJson)
        result.fold(
            onSuccess = { projectId ->
                _isFirebaseConfigured.value = true
                _agentOrchestration.value = _agentOrchestration.value.copy(errorMessage = null)
                _statusBanner.value = "Firebase config imported ($projectId). Tap Analyze to run 11 AI Agents."
            },
            onFailure = { err ->
                _statusBanner.value = "Invalid google-services.json: ${err.message}"
            }
        )
    }

    fun importGoogleServicesFromUri(uri: Uri) {
        FirebaseConfigImporter.readUriText(getApplication(), uri).fold(
            onSuccess = { text -> importGoogleServicesJson(text) },
            onFailure = { err ->
                _statusBanner.value = "Could not read file: ${err.message}"
            }
        )
    }

    fun runBacktest(config: BacktestConfig) {
        viewModelScope.launch {
            _backtestState.value = BacktestUiState.Running
            val barsRes = marketRepo.fetchCandles(config.symbol, config.timeframe, limit = 300)
            barsRes.fold(
                onSuccess = { bars ->
                    val btRes = BacktestEngine.runBacktest(bars, config)
                    btRes.fold(
                        onSuccess = { report ->
                            _backtestState.value = BacktestUiState.Success(report)
                            prefsStore.setDemoValidationPassed(true)
                            dao.insertBacktest(
                                BacktestRecordEntity(
                                    id = UUID.randomUUID().toString(),
                                    symbol = report.symbol,
                                    timeframe = report.timeframe.label,
                                    simulationsCount = report.simulationsCount,
                                    tradesCount = report.tradesCount,
                                    winRatePct = report.winRatePct,
                                    profitFactor = report.profitFactor,
                                    maxDrawdownPct = report.maxDrawdownPct,
                                    totalProfitUsd = report.totalProfitUsd,
                                    averageRiskReward = report.averageRiskReward,
                                    sharpeRatio = report.sharpeRatio,
                                    createdAtMs = report.generatedAtMs
                                )
                            )
                        },
                        onFailure = { err ->
                            _backtestState.value = BacktestUiState.Error(err.message ?: "Backtest failed.")
                        }
                    )
                },
                onFailure = { err ->
                    _backtestState.value = BacktestUiState.Error(err.message ?: "Could not load historical bars.")
                }
            )
        }
    }

    fun toggleWatchlist(symbol: String) {
        viewModelScope.launch { prefsStore.toggleWatchlist(symbol) }
    }

    fun setPushAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setPushAlertsEnabled(enabled) }
    }

    fun markNotificationsRead() {
        viewModelScope.launch { dao.markAllNotificationsRead() }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun currentAccountEquity(): Double {
        val unrealized = _openPositions.value.sumOf { it.unrealizedPnl }
        return persistedState.value.paperBalanceUsd + unrealized
    }

    fun computeTodayPnl(): Double {
        val realized = persistedState.value.paperBalanceUsd - persistedState.value.startingBalanceUsd
        val unrealized = _openPositions.value.sumOf { it.unrealizedPnl }
        return realized + unrealized
    }

    fun formatPrice(symbol: String, value: Double): String {
        val decimals = InstrumentCatalog.find(symbol).decimals
        return when (decimals) {
            5 -> "%.5f".format(value)
            4 -> "%.4f".format(value)
            3 -> "%.3f".format(value)
            else -> "%,.2f".format(value)
        }
    }
}
