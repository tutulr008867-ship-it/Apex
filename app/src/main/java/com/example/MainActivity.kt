package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.model.OperatingMode
import com.example.ui.components.AppRoutes
import com.example.ui.components.TradingBottomNavBar
import com.example.ui.screens.AiSignalsScreen
import com.example.ui.screens.AutomatedTradingScreen
import com.example.ui.screens.BacktestingScreen
import com.example.ui.screens.ElevenAiAgentsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LiveTradingChartScreen
import com.example.ui.screens.MarketOverviewScreen
import com.example.ui.screens.MarketScannerScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.screens.RiskManagementScreen
import com.example.ui.screens.SettingsAndConnectionsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TradeHistoryScreen
import com.example.ui.theme.BgBlack
import com.example.ui.theme.CardNavy
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TradingCommandTheme
import com.example.viewmodel.TradingCommandViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            TradingCommandTheme {
                TradingCommandApp()
            }
        }
    }
}

@Composable
fun TradingCommandApp(
    viewModel: TradingCommandViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.SPLASH

    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val apiHealth by viewModel.apiHealth.collectAsStateWithLifecycle()
    val persistedState by viewModel.persistedState.collectAsStateWithLifecycle()
    val selectedSymbol by viewModel.selectedSymbol.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val chartState by viewModel.chartState.collectAsStateWithLifecycle()
    val signals by viewModel.signals.collectAsStateWithLifecycle()
    val opportunities by viewModel.scannerOpportunities.collectAsStateWithLifecycle()
    val chartsScanned by viewModel.chartsScannedCount.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val openPositions by viewModel.openPositions.collectAsStateWithLifecycle()
    val agentState by viewModel.agentOrchestration.collectAsStateWithLifecycle()
    val backtestState by viewModel.backtestState.collectAsStateWithLifecycle()
    val savedBacktests by viewModel.savedBacktests.collectAsStateWithLifecycle()
    val tradeLogs by viewModel.tradeLogs.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val apiConfig by viewModel.apiConfig.collectAsStateWithLifecycle()
    val isFirebaseConfigured by viewModel.isFirebaseConfigured.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val liveClockMs by viewModel.liveClockMs.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val showBottomBar = currentRoute != AppRoutes.SPLASH
    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            launchSingleTop = true
        }
    }
    val openChartFor: (String) -> Unit = { sym ->
        viewModel.selectSymbolAndTimeframe(sym, selectedTimeframe)
        navController.navigate(AppRoutes.CHART) {
            launchSingleTop = true
        }
    }

    Scaffold(
        containerColor = BgBlack,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = CardNavy,
                    contentColor = TextPrimary,
                    actionColor = GoldPrimary
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                TradingBottomNavBar(
                    currentRoute = currentRoute,
                    onNavigate = { tabRoute ->
                        navController.navigate(tabRoute) {
                            popUpTo(AppRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = AppRoutes.SPLASH
            ) {
                composable(AppRoutes.SPLASH) {
                    SplashScreen(
                        onFinished = {
                            navController.navigate(AppRoutes.HOME) {
                                popUpTo(AppRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }

                composable(AppRoutes.HOME) {
                    HomeDashboardScreen(
                        quotes = quotes,
                        apiHealth = apiHealth,
                        opportunities = opportunities,
                        chartsScanned = chartsScanned,
                        todayPnlUsd = viewModel.computeTodayPnl(),
                        accountEquity = viewModel.currentAccountEquity(),
                        unreadNotifications = unreadCount,
                        isAutoTrading = persistedState.operatingMode == OperatingMode.AUTO_TRADING,
                        isEmergencyStopped = persistedState.isEmergencyStopped,
                        onOpenChart = openChartFor,
                        onNavigate = navigateTo,
                        formatPrice = viewModel::formatPrice
                    )
                }

                composable(AppRoutes.MARKETS) {
                    MarketOverviewScreen(
                        quotes = quotes,
                        onBack = { navController.popBackStack() },
                        onOpenChart = openChartFor,
                        formatPrice = viewModel::formatPrice
                    )
                }

                composable(AppRoutes.CHART) {
                    LiveTradingChartScreen(
                        selectedSymbol = selectedSymbol,
                        selectedTimeframe = selectedTimeframe,
                        chartState = chartState,
                        quotes = quotes,
                        liveClockMs = liveClockMs,
                        watchlist = persistedState.watchlistSymbols,
                        signals = signals,
                        isAiAnalyzing = agentState.isAnalyzing,
                        onBack = { navController.popBackStack() },
                        onSelectSymbol = { viewModel.selectSymbolAndTimeframe(it, selectedTimeframe) },
                        onSelectTimeframe = { viewModel.selectTimeframe(it) },
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onExecuteSignal = { viewModel.executeTradeFromSignal(it) },
                        onRunAiAgents = { sym, tf ->
                            viewModel.runElevenAiAgents(sym, tf)
                            navigateTo(AppRoutes.AGENTS)
                        },
                        formatPrice = viewModel::formatPrice
                    )
                }

                composable(AppRoutes.SIGNALS) {
                    AiSignalsScreen(
                        signals = signals,
                        isAiAnalyzing = agentState.isAnalyzing,
                        onOpenChart = openChartFor,
                        onExecuteSignal = { viewModel.executeTradeFromSignal(it) },
                        onRunAiAgents = { sym, tf ->
                            viewModel.runElevenAiAgents(sym, tf)
                            navigateTo(AppRoutes.AGENTS)
                        },
                        formatPrice = viewModel::formatPrice
                    )
                }

                composable(AppRoutes.SCANNER) {
                    MarketScannerScreen(
                        opportunities = opportunities,
                        chartsScanned = chartsScanned,
                        isScanning = isScanning,
                        onRefreshScan = { viewModel.runMarketScan() },
                        onOpenChart = openChartFor
                    )
                }

                composable(AppRoutes.AGENTS) {
                    ElevenAiAgentsScreen(
                        state = agentState,
                        selectedSymbol = selectedSymbol,
                        selectedTimeframe = selectedTimeframe,
                        isEmergencyStopped = persistedState.isEmergencyStopped,
                        currentGeminiApiKey = apiConfig.geminiApiKey,
                        onBack = { navController.popBackStack() },
                        onRunElevenAgents = { sym, tf -> viewModel.runElevenAiAgents(sym, tf) },
                        onEmergencyStopAll = { viewModel.triggerEmergencyStopAll() },
                        onSaveGeminiApiKey = { viewModel.saveGeminiApiKey(it) },
                        onImportGoogleServicesJson = { viewModel.importGoogleServicesJson(it) },
                        onImportGoogleServicesUri = { viewModel.importGoogleServicesFromUri(it) }
                    )
                }

                composable(AppRoutes.TRADE) {
                    AutomatedTradingScreen(
                        persistedState = persistedState,
                        backtestState = backtestState,
                        onSetMode = { viewModel.setOperatingMode(it) },
                        onUpdateRisk = { viewModel.updateRiskSettings(it) },
                        onEmergencyStopAll = { viewModel.triggerEmergencyStopAll() },
                        onResumeSafety = { viewModel.resumeTradingSafety() },
                        onActivateLive = { viewModel.attemptActivateLiveTrading() },
                        onSwitchPaper = { viewModel.switchToPaperTrading() },
                        onOpenBacktestLab = { navigateTo(AppRoutes.BACKTEST) },
                        onOpenRiskManager = { navigateTo(AppRoutes.RISK) }
                    )
                }

                composable(AppRoutes.RISK) {
                    RiskManagementScreen(
                        riskSettings = persistedState.riskSettings,
                        accountEquity = viewModel.currentAccountEquity(),
                        openPositionsCount = openPositions.size,
                        onBack = { navController.popBackStack() },
                        onUpdateRisk = { viewModel.updateRiskSettings(it) },
                        onEmergencyStopAll = { viewModel.triggerEmergencyStopAll() }
                    )
                }

                composable(AppRoutes.BACKTEST) {
                    BacktestingScreen(
                        backtestState = backtestState,
                        savedBacktests = savedBacktests,
                        defaultSymbol = selectedSymbol,
                        onBack = { navController.popBackStack() },
                        onRunBacktest = { viewModel.runBacktest(it) }
                    )
                }

                composable(AppRoutes.HISTORY) {
                    TradeHistoryScreen(
                        tradeLogs = tradeLogs,
                        onBack = { navController.popBackStack() },
                        formatPrice = viewModel::formatPrice
                    )
                }

                composable(AppRoutes.PORTFOLIO) {
                    PortfolioScreen(
                        persistedState = persistedState,
                        openPositions = openPositions,
                        accountEquity = viewModel.currentAccountEquity(),
                        todayPnlUsd = viewModel.computeTodayPnl(),
                        onBack = { navController.popBackStack() },
                        onClosePosition = { viewModel.closePositionManually(it) },
                        onOpenChart = openChartFor,
                        formatPrice = viewModel::formatPrice
                    )
                }

                composable(AppRoutes.NOTIFICATIONS) {
                    NotificationsScreen(
                        notifications = notifications,
                        pushAlertsEnabled = persistedState.pushAlertsEnabled,
                        onBack = { navController.popBackStack() },
                        onTogglePushAlerts = { viewModel.setPushAlertsEnabled(it) },
                        onMarkAllRead = { viewModel.markNotificationsRead() },
                        onOpenChart = openChartFor
                    )
                }

                composable(AppRoutes.SETTINGS) {
                    SettingsAndConnectionsScreen(
                        apiConfig = apiConfig,
                        apiHealth = apiHealth,
                        isFirebaseConfigured = isFirebaseConfigured,
                        onBack = { navController.popBackStack() },
                        onSaveConfig = { viewModel.saveApiConfig(it) },
                        onImportGoogleServicesJson = { viewModel.importGoogleServicesJson(it) },
                        onImportGoogleServicesUri = { viewModel.importGoogleServicesFromUri(it) }
                    )
                }

                composable(AppRoutes.MORE) {
                    MoreHubScreen(
                        unreadNotifications = unreadCount,
                        onNavigate = navigateTo
                    )
                }
            }
        }
    }
}
