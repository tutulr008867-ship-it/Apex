package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PersistedTradingState
import com.example.model.AgentRole
import com.example.model.AiOrchestrationState
import com.example.model.BacktestReport
import com.example.model.OperatingMode
import com.example.model.RiskSettings
import com.example.model.SignalAction
import com.example.model.Timeframe
import com.example.model.TradingEnvironment
import com.example.ui.components.AppRoutes
import com.example.ui.components.EnterGeminiApiKeyDialog
import com.example.ui.components.LiveStatusDot
import com.example.ui.components.MiniSparklineChart
import com.example.ui.components.MonoValueText
import com.example.ui.components.PasteGoogleServicesJsonDialog
import com.example.ui.components.SignalPillBadge
import com.example.ui.components.TradingCard
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedContainer
import com.example.ui.theme.BearRedDeep
import com.example.ui.theme.BgBlack
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardNavy
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.OrangeAccent
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.BacktestUiState

@Composable
fun ElevenAiAgentsScreen(
    state: AiOrchestrationState,
    selectedSymbol: String,
    selectedTimeframe: Timeframe,
    isEmergencyStopped: Boolean,
    currentGeminiApiKey: String = "",
    onBack: () -> Unit,
    onRunElevenAgents: (String, Timeframe) -> Unit,
    onEmergencyStopAll: () -> Unit,
    onSaveGeminiApiKey: (String) -> Unit = {},
    onImportGoogleServicesJson: (String) -> Unit = {},
    onImportGoogleServicesUri: (Uri) -> Unit = {}
) {
    var expandedAgentIndex by remember { mutableStateOf<Int?>(AgentRole.CHIEF_AI.index) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var showGeminiKeyDialog by remember { mutableStateOf(false) }
    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportGoogleServicesUri(uri)
        }
    }

    if (showPasteJsonDialog) {
        PasteGoogleServicesJsonDialog(
            onDismiss = { showPasteJsonDialog = false },
            onConfirmJson = onImportGoogleServicesJson
        )
    }

    if (showGeminiKeyDialog) {
        EnterGeminiApiKeyDialog(
            currentKey = currentGeminiApiKey,
            onDismiss = { showGeminiKeyDialog = false },
            onConfirmKey = onSaveGeminiApiKey
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header (matching Screenshot 2 Phone 3)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("agents_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Text("AI Agents", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                }
                LiveStatusDot(isLive = !isEmergencyStopped, label = if (isEmergencyStopped) "Halted" else "Live")
            }
        }

        // Run Gemini 11-Agent Synthesis Action Bar
        item {
            Button(
                onClick = { onRunElevenAgents(selectedSymbol, selectedTimeframe) },
                enabled = !state.isAnalyzing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_eleven_agents_btn"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = BgBlack)
            ) {
                if (state.isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = BgBlack, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("11 Agents Collaborating on $selectedSymbol...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analyze $selectedSymbol (${selectedTimeframe.label}) via 11 AI Agents", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.errorMessage != null) {
            val needsAuthSetup = state.errorMessage.contains("google-services.json", ignoreCase = true) ||
                state.errorMessage.contains("Gemini API", ignoreCase = true) ||
                state.errorMessage.contains("App Check", ignoreCase = true) ||
                state.errorMessage.contains("403", ignoreCase = true)
            item {
                TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = BearRed, containerColor = BearRedContainer) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AI Agent Error", color = BearRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(state.errorMessage, color = TextPrimary, fontSize = 12.sp)
                        if (needsAuthSetup) {
                            Button(
                                onClick = { showGeminiKeyDialog = true },
                                modifier = Modifier.fillMaxWidth().testTag("agents_enter_gemini_key_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = BgBlack)
                            ) {
                                Text("Enter Gemini API Key (No JSON Needed)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { jsonPickerLauncher.launch(arrayOf("application/json", "*/*")) },
                                    modifier = Modifier.weight(1f).testTag("agents_pick_json_btn"),
                                    border = BorderStroke(1.dp, GoldPrimary)
                                ) {
                                    Text("Pick JSON File", color = GoldPrimary, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { showPasteJsonDialog = true },
                                    modifier = Modifier.weight(1f).testTag("agents_paste_json_btn"),
                                    border = BorderStroke(1.dp, GoldPrimary)
                                ) {
                                    Text("Paste JSON", color = GoldPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.chiefSummary.isNotBlank()) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = GoldPrimary) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Chief AI Consensus (${state.symbol} ${state.timeframe.label})", color = GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(state.chiefSummary, color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // 11 Specialized AI Agents List (matching Screenshot 2 Phone 3)
        items(state.agentReports, key = { it.role.index }) { report ->
            val badgeColor = colorForAgent(report.role)
            val expanded = expandedAgentIndex == report.role.index
            TradingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expandedAgentIndex = if (expanded) null else report.role.index }
                    .testTag("agent_row_${report.role.index}")
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconForAgent(report.role),
                                    contentDescription = report.role.title,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = report.role.title,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = report.keyMetric,
                                    color = if (report.isVetoActive) BearRed else TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (report.confidence > 0) {
                                SignalPillBadge(report.stance)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Icon(
                                imageVector = if (report.isVetoActive) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                                contentDescription = if (report.isVetoActive) "Veto Active" else "Online",
                                tint = if (report.isVetoActive) BearRed else BullGreenBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (expanded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = report.summary,
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // System Status & Stop All (matching Screenshot 2 Phone 3)
        item {
            Spacer(modifier = Modifier.height(4.dp))
            TradingCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("System Status", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    LiveStatusDot(
                        isLive = !isEmergencyStopped,
                        label = if (isEmergencyStopped) "Emergency Halted" else "All Systems Online"
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onEmergencyStopAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("agents_stop_all_btn"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BearRedDeep, contentColor = TextPrimary)
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Stop All", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

private fun colorForAgent(role: AgentRole): Color = when (role) {
    AgentRole.MARKET_RESEARCH -> ElectricBlue
    AgentRole.TECHNICAL_ANALYSIS -> PurpleAccent
    AgentRole.FUNDAMENTAL_ANALYSIS -> OrangeAccent
    AgentRole.NEWS_INTELLIGENCE -> BullGreen
    AgentRole.TREND_DETECTION -> ElectricBlue
    AgentRole.LIQUIDITY_ANALYSIS -> CyanAccent
    AgentRole.STRATEGY_DEVELOPMENT -> BullGreenBright
    AgentRole.RISK_MANAGEMENT -> OrangeAccent
    AgentRole.BACKTESTING -> ElectricBlue
    AgentRole.TRADE_EXECUTION -> PurpleAccent
    AgentRole.CHIEF_AI -> GoldPrimary
}

@Composable
fun AutomatedTradingScreen(
    persistedState: PersistedTradingState,
    backtestState: BacktestUiState,
    onSetMode: (OperatingMode) -> Unit,
    onUpdateRisk: (RiskSettings) -> Unit,
    onEmergencyStopAll: () -> Unit,
    onResumeSafety: () -> Unit,
    onActivateLive: () -> Pair<Boolean, String>,
    onSwitchPaper: () -> Unit,
    onOpenBacktestLab: () -> Unit,
    onOpenRiskManager: () -> Unit
) {
    var showLiveConfirmDialog by remember { mutableStateOf(false) }
    var liveErrorMsg by remember { mutableStateOf<String?>(null) }

    val risk = persistedState.riskSettings
    val isAuto = persistedState.operatingMode == OperatingMode.AUTO_TRADING
    val btReport: BacktestReport? = (backtestState as? BacktestUiState.Success)?.report

    if (showLiveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLiveConfirmDialog = false },
            containerColor = CardNavy,
            title = { Text("Activate Live Trading?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Live Trading executes orders via your configured broker/exchange APIs. Ensure withdrawal permissions are disabled on exchange keys and you have validated your strategy in Paper Mode.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (ok, msg) = onActivateLive()
                        showLiveConfirmDialog = false
                        if (!ok) liveErrorMsg = msg
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BullGreen)
                ) {
                    Text("Confirm Live Mode", color = TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLiveConfirmDialog = false }) {
                    Text("Stay in Paper Mode", color = GoldPrimary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Master Toggle Switch (matching Screenshot 1 Phone 4)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Automated Trading", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text(
                        text = "Environment: ${persistedState.environment.name} MODE",
                        color = if (persistedState.environment == TradingEnvironment.LIVE) BearRed else GoldPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Switch(
                    checked = isAuto && !persistedState.isEmergencyStopped,
                    onCheckedChange = { checked ->
                        onSetMode(if (checked) OperatingMode.AUTO_TRADING else OperatingMode.SIGNAL_ONLY)
                    },
                    modifier = Modifier.testTag("auto_trading_master_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextPrimary,
                        checkedTrackColor = BullGreenBright
                    )
                )
            }
        }

        // Mode A / Mode B Segmented Toggle (matching Screenshot 1 Phone 4)
        item {
            Surface(
                color = CardNavy,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (!isAuto) GoldPrimary else Color.Transparent)
                            .clickable { onSetMode(OperatingMode.SIGNAL_ONLY) }
                            .padding(vertical = 10.dp)
                            .testTag("mode_signal_only_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Signal Only",
                            color = if (!isAuto) BgBlack else TextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isAuto) GoldPrimary else Color.Transparent)
                            .clickable { onSetMode(OperatingMode.AUTO_TRADING) }
                            .padding(vertical = 10.dp)
                            .testTag("mode_auto_trading_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Auto Trading",
                            color = if (isAuto) BgBlack else TextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }

        // Paper vs Live Safety Switch
        item {
            TradingCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (persistedState.environment == TradingEnvironment.PAPER) "Paper Trading Active" else "Live Broker Execution",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (persistedState.demoValidationPassed) "Demo validation passed • Ready" else "Run 1 paper trade or backtest to unlock Live",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    if (persistedState.environment == TradingEnvironment.PAPER) {
                        OutlinedButton(
                            onClick = { showLiveConfirmDialog = true },
                            border = BorderStroke(1.dp, GoldPrimary)
                        ) {
                            Text("Enable Live", color = GoldPrimary, fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onSwitchPaper,
                            border = BorderStroke(1.dp, BullGreenBright)
                        ) {
                            Text("Switch Paper", color = BullGreenBright, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (liveErrorMsg != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(liveErrorMsg!!, color = BearRed, fontSize = 12.sp)
            }
        }

        // Risk Management Card with Dropdowns (matching Screenshot 1 Phone 4)
        item {
            TradingCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Risk Management", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Full Controls →",
                            color = GoldPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable { onOpenRiskManager() }
                        )
                    }
                    RiskDropdownRow(
                        label = "Risk per Trade",
                        valueText = "${risk.riskPerTradePct}%",
                        options = listOf(0.5, 1.0, 1.5, 2.0, 3.0),
                        formatOption = { "${it}%" },
                        onSelect = { onUpdateRisk(risk.copy(riskPerTradePct = it)) }
                    )
                    RiskDropdownRow(
                        label = "Max Daily Loss",
                        valueText = "${risk.maxDailyLossPct}%",
                        options = listOf(2.0, 3.0, 5.0, 8.0, 10.0),
                        formatOption = { "${it}%" },
                        onSelect = { onUpdateRisk(risk.copy(maxDailyLossPct = it)) }
                    )
                    RiskDropdownRow(
                        label = "Max Open Positions",
                        valueText = risk.maxOpenPositions.toString(),
                        options = listOf(2, 3, 5, 8, 12),
                        formatOption = { it.toString() },
                        onSelect = { onUpdateRisk(risk.copy(maxOpenPositions = it)) }
                    )
                }
            }
        }

        // Backtesting Results Card (matching Screenshot 1 Phone 4)
        item {
            TradingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenBacktestLab() }
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Backtesting Results", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        Text("Run 10,000 Sims →", color = GoldPrimary, fontSize = 12.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BacktestStatTile(
                            label = "Simulations",
                            value = btReport?.simulationsCount?.let { "%,d".format(it) } ?: "10,000",
                            valueColor = GoldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        BacktestStatTile(
                            label = "Win Rate",
                            value = btReport?.let { "${"%.1f".format(it.winRatePct)}%" } ?: "Run Test",
                            valueColor = BullGreenBright,
                            modifier = Modifier.weight(1f)
                        )
                        BacktestStatTile(
                            label = "Profit Factor",
                            value = btReport?.let { "${"%.2f".format(it.profitFactor)}" } ?: "--",
                            valueColor = GoldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (btReport != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatLine("Total Profit", "${if (btReport.totalProfitUsd >= 0) "+" else ""}$${"%,.2f".format(btReport.totalProfitUsd)}", if (btReport.totalProfitUsd >= 0) BullGreenBright else BearRed)
                                StatLine("Max Drawdown", "${"%.1f".format(btReport.maxDrawdownPct)}%", TextPrimary)
                                StatLine("Average R/R", "1:${"%.1f".format(btReport.averageRiskReward)}", TextPrimary)
                                StatLine("Sharpe Ratio", "${"%.2f".format(btReport.sharpeRatio)}", TextPrimary)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            MiniSparklineChart(
                                points = btReport.equityCurve,
                                isBullish = btReport.totalProfitUsd >= 0,
                                modifier = Modifier
                                    .width(110.dp)
                                    .height(64.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "Tap to run a real 10,000-simulation causal historical backtest with spreads, fees & slippage.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // STOP ALL Emergency Button + Status Shield (matching Screenshot 1 Phone 4)
        item {
            if (!persistedState.isEmergencyStopped) {
                Button(
                    onClick = onEmergencyStopAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("emergency_stop_all_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BearRedDeep, contentColor = TextPrimary)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Emergency Stop All", modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("STOP ALL", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 0.8.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = BullGreenBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Trading is Active and Protected", color = BullGreenBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onResumeSafety,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BullGreen, contentColor = TextPrimary)
                ) {
                    Text("Re-Arm Trading Safety Guard", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "EMERGENCY STOP ACTIVE — All automated orders halted.",
                    color = BearRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun <T> RiskDropdownRow(
    label: String,
    valueText: String,
    options: List<T>,
    formatOption: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 13.sp)
        Box {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = true },
                color = BgBlack,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonoValueText(valueText, color = TextPrimary, fontSizeSp = 13)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = CardNavy
            ) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(formatOption(opt), color = TextPrimary) },
                        onClick = {
                            expanded = false
                            onSelect(opt)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BacktestStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = BgBlack.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = TextSecondary, fontSize = 11.sp)
            Spacer(modifier = Modifier.height(4.dp))
            MonoValueText(text = value, color = valueColor, fontSizeSp = 16)
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextSecondary, fontSize = 12.sp)
        MonoValueText(text = value, color = valueColor, fontSizeSp = 12)
    }
}
