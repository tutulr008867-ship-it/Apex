package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.NotificationEntity
import com.example.data.local.PersistedTradingState
import com.example.data.local.TradeLogEntity
import com.example.model.ApiConnectionConfig
import com.example.model.ApiHealthStatus
import com.example.model.OpenPosition
import com.example.model.SignalAction
import com.example.ui.components.AppRoutes
import com.example.ui.components.LiveStatusDot
import com.example.ui.components.MonoValueText
import com.example.ui.components.PasteGoogleServicesJsonDialog
import com.example.ui.components.SignalPillBadge
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.TradingCard
import com.example.ui.components.formatDateTimeShort
import com.example.ui.theme.BearRed
import com.example.ui.theme.BgBlack
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.CardBorder
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TradeHistoryScreen(
    tradeLogs: List<TradeLogEntity>,
    onBack: () -> Unit,
    formatPrice: (String, Double) -> String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(title = "Trade History (${tradeLogs.size})", onBack = onBack)

        if (tradeLogs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No trades executed yet. Open a signal or enable Auto Trading.", color = TextSecondary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(tradeLogs, key = { it.id }) { trade ->
                    val isPnlPos = trade.pnlUsd >= 0
                    TradingCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(trade.symbol, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SignalPillBadge(if (trade.side == "SELL") SignalAction.SELL else SignalAction.BUY)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${trade.environment} • ${trade.status}", color = GoldPrimary, fontSize = 10.sp)
                                }
                                MonoValueText(
                                    text = "${if (isPnlPos) "+" else ""}${"%.2f".format(trade.pnlUsd)} USD",
                                    color = if (isPnlPos) BullGreenBright else BearRed,
                                    fontSizeSp = 14
                                )
                            }
                            Text(
                                text = "Entry ${formatPrice(trade.symbol, trade.entryPrice)} • Exit ${trade.exitPrice?.let { formatPrice(trade.symbol, it) } ?: "Active"} • SL ${formatPrice(trade.symbol, trade.stopLoss)}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "${trade.sourceAgent} • ${trade.note} • ${formatDateTimeShort(trade.openedAtMs)}",
                                color = TextMuted,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PortfolioScreen(
    persistedState: PersistedTradingState,
    openPositions: List<OpenPosition>,
    accountEquity: Double,
    todayPnlUsd: Double,
    onBack: () -> Unit,
    onClosePosition: (String) -> Unit,
    onOpenChart: (String) -> Unit,
    formatPrice: (String, Double) -> String
) {
    val unrealized = openPositions.sumOf { it.unrealizedPnl }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(title = "Portfolio & Balance", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = GoldPrimary) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${persistedState.environment.name} Account Equity", color = TextSecondary, fontSize = 12.sp)
                        MonoValueText(
                            text = "$${"%,.2f".format(accountEquity)}",
                            color = TextPrimary,
                            fontSizeSp = 28
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Cash Balance", color = TextSecondary, fontSize = 11.sp)
                                MonoValueText("$${"%,.2f".format(persistedState.paperBalanceUsd)}", fontSizeSp = 13)
                            }
                            Column {
                                Text("Unrealized P/L", color = TextSecondary, fontSize = 11.sp)
                                MonoValueText(
                                    text = "${if (unrealized >= 0) "+" else ""}${"%.2f".format(unrealized)}",
                                    color = if (unrealized >= 0) BullGreenBright else BearRed,
                                    fontSizeSp = 13
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total P/L", color = TextSecondary, fontSize = 11.sp)
                                MonoValueText(
                                    text = "${if (todayPnlUsd >= 0) "+" else ""}${"%.2f".format(todayPnlUsd)}",
                                    color = if (todayPnlUsd >= 0) BullGreenBright else BearRed,
                                    fontSizeSp = 13
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text("Open Positions (${openPositions.size})", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            }

            if (openPositions.isEmpty()) {
                item {
                    TradingCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No open positions. Execute a signal from Live Chart or enable Auto Trading.",
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp),
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(openPositions, key = { it.id }) { pos ->
                    val pnl = pos.unrealizedPnl
                    TradingCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenChart(pos.symbol) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(pos.symbol, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SignalPillBadge(pos.side)
                                }
                                MonoValueText(
                                    text = "${if (pnl >= 0) "+" else ""}${"%.2f".format(pnl)} USD",
                                    color = if (pnl >= 0) BullGreenBright else BearRed,
                                    fontSizeSp = 15
                                )
                            }
                            Text(
                                text = "Entry ${formatPrice(pos.symbol, pos.entryPrice)} • Mark ${formatPrice(pos.symbol, pos.currentPrice)} • SL ${formatPrice(pos.symbol, pos.stopLoss)}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Units: ${"%.4f".format(pos.units)} • ${pos.sourceAgent}", color = TextMuted, fontSize = 11.sp)
                                OutlinedButton(
                                    onClick = { onClosePosition(pos.id) },
                                    border = BorderStroke(1.dp, BearRed)
                                ) {
                                    Text("Close Position", color = BearRed, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<NotificationEntity>,
    pushAlertsEnabled: Boolean,
    onBack: () -> Unit,
    onTogglePushAlerts: (Boolean) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenChart: (String) -> Unit
) {
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onTogglePushAlerts(granted)
    }

    LaunchedEffect(Unit) {
        onMarkAllRead()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(title = "Signal Notifications", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Push Alerts for High-Confidence Signals", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Notifies when BUY/SELL consensus >= 72% appears", color = TextSecondary, fontSize = 11.sp)
                        }
                        Switch(
                            checked = pushAlertsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onTogglePushAlerts(enable)
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = BullGreenBright)
                        )
                    }
                }
            }

            if (notifications.isEmpty()) {
                item {
                    TradingCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No alerts yet. High-confidence signals and Risk Agent vetoes appear here.",
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(notifications, key = { it.id }) { alert ->
                    TradingCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = alert.symbol != null) {
                                alert.symbol?.let(onOpenChart)
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = alert.title,
                                    color = if (alert.type == "RISK_VETO") BearRed else GoldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(formatDateTimeShort(alert.createdAtMs), color = TextMuted, fontSize = 10.sp)
                            }
                            Text(alert.message, color = TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAndConnectionsScreen(
    apiConfig: ApiConnectionConfig,
    apiHealth: ApiHealthStatus,
    isFirebaseConfigured: Boolean = true,
    onBack: () -> Unit,
    onSaveConfig: (ApiConnectionConfig) -> Unit,
    onImportGoogleServicesJson: (String) -> Unit = {},
    onImportGoogleServicesUri: (Uri) -> Unit = {}
) {
    var binanceKey by remember(apiConfig) { mutableStateOf(apiConfig.binanceApiKey) }
    var binanceSecret by remember(apiConfig) { mutableStateOf(apiConfig.binanceApiSecret) }
    var noWithdrawChecked by remember(apiConfig) { mutableStateOf(apiConfig.binanceWithdrawalsDisabledConfirmed) }
    var mt5Url by remember(apiConfig) { mutableStateOf(apiConfig.mt5BridgeUrl) }
    var mt5Login by remember(apiConfig) { mutableStateOf(apiConfig.mt5AccountLogin) }
    var mt5Token by remember(apiConfig) { mutableStateOf(apiConfig.mt5BridgeToken) }
    var stockKey by remember(apiConfig) { mutableStateOf(apiConfig.stockApiKey) }
    var stockSecret by remember(apiConfig) { mutableStateOf(apiConfig.stockApiSecret) }
    var tvEnabled by remember(apiConfig) { mutableStateOf(apiConfig.tradingViewWidgetEnabled) }
    var geminiKey by remember(apiConfig) { mutableStateOf(apiConfig.geminiApiKey) }
    var showPasteFirebaseDialog by remember { mutableStateOf(false) }

    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportGoogleServicesUri(uri)
        }
    }

    if (showPasteFirebaseDialog) {
        PasteGoogleServicesJsonDialog(
            onDismiss = { showPasteFirebaseDialog = false },
            onConfirmJson = onImportGoogleServicesJson
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(title = "Settings & API Connections", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = BullGreenBright) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = BullGreenBright, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hardware-Backed AES-256-GCM Encryption", color = BullGreenBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(
                            text = "All API credentials are encrypted using Android Keystore before storage. No login is required to open the app. Always disable withdrawal permissions on exchange keys.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        LiveStatusDot(
                            isLive = apiHealth.binanceConnected || apiHealth.multiAssetFeedConnected,
                            label = apiHealth.statusNote
                        )
                    }
                }
            }

            item {
                val aiReady = geminiKey.isNotBlank() || isFirebaseConfigured
                TradingCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (aiReady) BullGreenBright else BearRed
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("11 AI Agents Engine", color = GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            LiveStatusDot(
                                isLive = aiReady,
                                label = when {
                                    geminiKey.isNotBlank() -> "Gemini Key"
                                    isFirebaseConfigured -> "Firebase Active"
                                    else -> "Setup Needed"
                                }
                            )
                        }
                        Text(
                            text = "Optional Gemini API key (free at aistudio.google.com) lets the 11 AI Agents run without google-services.json, or import google-services.json below.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = geminiKey,
                            onValueChange = { geminiKey = it },
                            label = { Text("Gemini API Key (Optional, Encrypted)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_gemini_api_key_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { jsonPickerLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f).testTag("settings_pick_firebase_json_btn"),
                                border = BorderStroke(1.dp, GoldPrimary)
                            ) {
                                Text("Pick JSON File", color = GoldPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showPasteFirebaseDialog = true },
                                modifier = Modifier.weight(1f).testTag("settings_paste_firebase_json_btn"),
                                border = BorderStroke(1.dp, GoldPrimary)
                            ) {
                                Text("Paste JSON", color = GoldPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Binance Connection
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Binance Spot / Futures API", color = GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        OutlinedTextField(
                            value = binanceKey,
                            onValueChange = { binanceKey = it },
                            label = { Text("Binance API Key (Read + Trade Only)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = binanceSecret,
                            onValueChange = { binanceSecret = it },
                            label = { Text("Binance API Secret") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = noWithdrawChecked,
                                onCheckedChange = { noWithdrawChecked = it },
                                colors = CheckboxDefaults.colors(checkedColor = BullGreenBright)
                            )
                            Text("I confirm withdrawal permissions are DISABLED on this key.", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            // MetaTrader 5 Bridge Connection
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("MetaTrader 5 (MT5) Broker Bridge", color = GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Optional: Connect your MT5 Python/REST bridge URL for 1:1 broker Forex, Gold (XAUUSD) & CFD quotes and order execution.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = mt5Url,
                            onValueChange = { mt5Url = it },
                            label = { Text("MT5 Bridge HTTPS URL (e.g. https://mt5.yourhost.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = mt5Login,
                            onValueChange = { mt5Login = it },
                            label = { Text("MT5 Account Login ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = mt5Token,
                            onValueChange = { mt5Token = it },
                            label = { Text("MT5 Bridge Bearer Token") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Stock / Index Broker API & TradingView
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Stocks & Indices Broker API", color = GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        OutlinedTextField(
                            value = stockKey,
                            onValueChange = { stockKey = it },
                            label = { Text("Alpaca / Broker API Key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = stockSecret,
                            onValueChange = { stockSecret = it },
                            label = { Text("Broker Secret Key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("TradingView Chart Indicator Sync", color = TextPrimary, fontSize = 13.sp)
                            Switch(
                                checked = tvEnabled,
                                onCheckedChange = { tvEnabled = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = BullGreenBright)
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveConfig(
                            apiConfig.copy(
                                binanceApiKey = binanceKey,
                                binanceApiSecret = binanceSecret,
                                binanceWithdrawalsDisabledConfirmed = noWithdrawChecked,
                                mt5BridgeUrl = mt5Url,
                                mt5AccountLogin = mt5Login,
                                mt5BridgeToken = mt5Token,
                                stockApiKey = stockKey,
                                stockApiSecret = stockSecret,
                                tradingViewWidgetEnabled = tvEnabled,
                                geminiApiKey = geminiKey.trim()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_api_config_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = BgBlack)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Encrypt & Save Connections", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
fun MoreHubScreen(
    unreadNotifications: Int,
    onNavigate: (String) -> Unit
) {
    val entries = listOf(
        Triple("Market Overview (All Pairs)", Icons.Filled.CandlestickChart, AppRoutes.MARKETS),
        Triple("Eleven AI Trading Agents", Icons.Filled.SmartToy, AppRoutes.AGENTS),
        Triple("Risk Management & Sizing", Icons.Filled.Shield, AppRoutes.RISK),
        Triple("Backtesting Lab (10,000 Sims)", Icons.Filled.Assessment, AppRoutes.BACKTEST),
        Triple("Portfolio & Account Balance", Icons.Filled.AccountBalanceWallet, AppRoutes.PORTFOLIO),
        Triple("Trade History Log", Icons.Filled.History, AppRoutes.HISTORY),
        Triple("Signal Notifications ($unreadNotifications unread)", Icons.Filled.Notifications, AppRoutes.NOTIFICATIONS),
        Triple("Settings & API Connections", Icons.Filled.Settings, AppRoutes.SETTINGS)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Command Center Modules", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
            Text("Direct access to all 14 trading & AI subsystems", color = TextSecondary, fontSize = 12.sp)
        }
        items(entries) { (title, icon, route) ->
            TradingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onNavigate(route) }
                    .testTag("more_item_$route")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = title, tint = GoldPrimary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(title, color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
                }
            }
        }
    }
}
