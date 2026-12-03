package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BacktestRecordEntity
import com.example.data.market.InstrumentCatalog
import com.example.model.BacktestConfig
import com.example.model.RiskSettings
import com.example.model.Timeframe
import com.example.ui.components.MiniSparklineChart
import com.example.ui.components.MonoValueText
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.TradingCard
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedContainer
import com.example.ui.theme.BearRedDeep
import com.example.ui.theme.BgBlack
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.CardBorder
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.BacktestUiState
import kotlin.math.abs

@Composable
fun RiskManagementScreen(
    riskSettings: RiskSettings,
    accountEquity: Double,
    openPositionsCount: Int,
    onBack: () -> Unit,
    onUpdateRisk: (RiskSettings) -> Unit,
    onEmergencyStopAll: () -> Unit
) {
    var calcEntry by remember { mutableStateOf("68600") }
    var calcStopLoss by remember { mutableStateOf("68200") }

    val entryNum = calcEntry.toDoubleOrNull() ?: 0.0
    val slNum = calcStopLoss.toDoubleOrNull() ?: 0.0
    val riskDollars = accountEquity * (riskSettings.riskPerTradePct / 100.0)
    val slDist = abs(entryNum - slNum)
    val recommendedUnits = if (slDist > 0.0) riskDollars / slDist else 0.0
    val slValid = entryNum > 0.0 && slNum > 0.0 && slDist > 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(title = "Risk Management", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = GoldPrimary) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Risk Management Agent Veto Authority", color = GoldPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "Automatically rejects any AI or manual order that violates risk per trade, daily loss, max drawdown, open position cap, or stop-loss validation.",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RiskSliderItem(
                            title = "Risk per Trade",
                            valueLabel = "${"%.1f".format(riskSettings.riskPerTradePct)}%",
                            value = riskSettings.riskPerTradePct.toFloat(),
                            range = 0.25f..5.0f
                        ) { onUpdateRisk(riskSettings.copy(riskPerTradePct = (it * 2).toInt() / 2.0)) }

                        RiskSliderItem(
                            title = "Max Daily Loss",
                            valueLabel = "${"%.1f".format(riskSettings.maxDailyLossPct)}%",
                            value = riskSettings.maxDailyLossPct.toFloat(),
                            range = 1.0f..15.0f
                        ) { onUpdateRisk(riskSettings.copy(maxDailyLossPct = it.toInt().toDouble())) }

                        RiskSliderItem(
                            title = "Max Account Drawdown",
                            valueLabel = "${"%.1f".format(riskSettings.maxDrawdownPct)}%",
                            value = riskSettings.maxDrawdownPct.toFloat(),
                            range = 3.0f..30.0f
                        ) { onUpdateRisk(riskSettings.copy(maxDrawdownPct = it.toInt().toDouble())) }

                        RiskSliderItem(
                            title = "Max Open Positions ($openPositionsCount active)",
                            valueLabel = "${riskSettings.maxOpenPositions}",
                            value = riskSettings.maxOpenPositions.toFloat(),
                            range = 1f..20f
                        ) { onUpdateRisk(riskSettings.copy(maxOpenPositions = it.toInt())) }

                        RiskSliderItem(
                            title = "Max Total Exposure",
                            valueLabel = "${"%.0f".format(riskSettings.maxExposurePct)}%",
                            value = riskSettings.maxExposurePct.toFloat(),
                            range = 5.0f..100.0f
                        ) { onUpdateRisk(riskSettings.copy(maxExposurePct = it.toInt().toDouble())) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mandatory Stop-Loss Validation", color = TextPrimary, fontSize = 13.sp)
                            Switch(
                                checked = riskSettings.requireStopLoss,
                                onCheckedChange = { onUpdateRisk(riskSettings.copy(requireStopLoss = it)) },
                                colors = SwitchDefaults.colors(checkedTrackColor = BullGreenBright)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Dynamic Trailing Stop", color = TextPrimary, fontSize = 13.sp)
                            Switch(
                                checked = riskSettings.trailingStopEnabled,
                                onCheckedChange = { onUpdateRisk(riskSettings.copy(trailingStopEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedTrackColor = BullGreenBright)
                            )
                        }
                    }
                }
            }

            // Position Size Calculator
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Position-Size & Stop-Loss Calculator", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = calcEntry,
                                onValueChange = { calcEntry = it },
                                label = { Text("Entry Price") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = calcStopLoss,
                                onValueChange = { calcStopLoss = it },
                                label = { Text("Stop Loss") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Max Risk ($)", color = TextSecondary, fontSize = 12.sp)
                            MonoValueText("$${"%,.2f".format(riskDollars)}", color = GoldPrimary, fontSizeSp = 14)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Recommended Position Size", color = TextSecondary, fontSize = 12.sp)
                            MonoValueText("${"%.4f".format(recommendedUnits)} units", color = BullGreenBright, fontSizeSp = 14)
                        }
                        Text(
                            text = if (slValid) "Stop-loss validation passed (distance ${"%.4f".format(slDist)})." else "Enter valid entry & stop-loss prices.",
                            color = if (slValid) BullGreenBright else BearRed,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = onEmergencyStopAll,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("risk_stop_all_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BearRedDeep, contentColor = TextPrimary)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("EMERGENCY STOP ALL", fontWeight = FontWeight.ExtraBold)
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun RiskSliderItem(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = TextPrimary, fontSize = 13.sp)
            MonoValueText(valueLabel, color = GoldPrimary, fontSizeSp = 13)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = GoldPrimary, activeTrackColor = GoldPrimary)
        )
    }
}

@Composable
fun BacktestingScreen(
    backtestState: BacktestUiState,
    savedBacktests: List<BacktestRecordEntity>,
    defaultSymbol: String,
    onBack: () -> Unit,
    onRunBacktest: (BacktestConfig) -> Unit
) {
    var selectedSymbol by remember { mutableStateOf(defaultSymbol) }
    var selectedTimeframe by remember { mutableStateOf(Timeframe.M15) }
    var spreadBps by remember { mutableStateOf("4.0") }
    var feeBps by remember { mutableStateOf("5.0") }
    var slippageBps by remember { mutableStateOf("2.5") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(title = "Backtesting Lab (10,000 Sims)", onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Select Market & Timeframe", color = GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(InstrumentCatalog.allInstruments.take(10)) { spec ->
                                FilterChip(
                                    selected = spec.symbol == selectedSymbol,
                                    onClick = { selectedSymbol = spec.symbol },
                                    label = { Text(spec.symbol, fontSize = 11.sp) }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1, Timeframe.H4, Timeframe.D1)) { tf ->
                                FilterChip(
                                    selected = tf == selectedTimeframe,
                                    onClick = { selectedTimeframe = tf },
                                    label = { Text(tf.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = spreadBps,
                                onValueChange = { spreadBps = it },
                                label = { Text("Spread bps") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = feeBps,
                                onValueChange = { feeBps = it },
                                label = { Text("Fee bps") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = slippageBps,
                                onValueChange = { slippageBps = it },
                                label = { Text("Slip bps") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                onRunBacktest(
                                    BacktestConfig(
                                        symbol = selectedSymbol,
                                        timeframe = selectedTimeframe,
                                        simulationsCount = 10_000,
                                        spreadBps = spreadBps.toDoubleOrNull() ?: 4.0,
                                        feeBps = feeBps.toDoubleOrNull() ?: 5.0,
                                        slippageBps = slippageBps.toDoubleOrNull() ?: 2.5
                                    )
                                )
                            },
                            enabled = backtestState !is BacktestUiState.Running,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_backtest_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = BgBlack),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (backtestState is BacktestUiState.Running) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = BgBlack, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Running 10,000 Causal Simulations...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Run 10,000-Simulation Backtest", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            when (backtestState) {
                is BacktestUiState.Error -> {
                    item {
                        TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = BearRed, containerColor = BearRedContainer) {
                            Text(backtestState.message, color = TextPrimary, modifier = Modifier.padding(14.dp), fontSize = 12.sp)
                        }
                    }
                }
                is BacktestUiState.Success -> {
                    val r = backtestState.report
                    item {
                        TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = GoldPrimary) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "${r.symbol} (${r.timeframe.label}) • ${"%,d".format(r.simulationsCount)} Simulations",
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                MiniSparklineChart(
                                    points = r.equityCurve,
                                    isBullish = r.totalProfitUsd >= 0,
                                    modifier = Modifier.fillMaxWidth().height(110.dp)
                                )
                                MetricRow("Historical Bars / Trades", "${r.historicalBarsUsed} bars / ${r.tradesCount} trades")
                                MetricRow("Win Rate", "${"%.1f".format(r.winRatePct)}%")
                                MetricRow("Profit Factor", "${"%.2f".format(r.profitFactor)}")
                                MetricRow("Max Drawdown", "${"%.1f".format(r.maxDrawdownPct)}%")
                                MetricRow("Total Simulated Profit", "${if (r.totalProfitUsd >= 0) "+" else ""}$${"%,.2f".format(r.totalProfitUsd)}")
                                MetricRow("Average R/R • Sharpe", "1:${"%.2f".format(r.averageRiskReward)} • ${"%.2f".format(r.sharpeRatio)}")
                                MetricRow("Avg Trade Duration", "${"%.1f".format(r.averageTradeDurationBars)} bars")
                                Text(r.isSimulatedDisclaimer, color = GoldPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                }
                else -> {}
            }

            if (savedBacktests.isNotEmpty()) {
                item {
                    Text("Previous Backtest Runs", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                }
                items(savedBacktests, key = { it.id }) { rec ->
                    TradingCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${rec.symbol} • ${rec.timeframe}", color = TextPrimary, fontWeight = FontWeight.Bold)
                                Text("${"%,d".format(rec.simulationsCount)} sims • WR ${"%.1f".format(rec.winRatePct)}% • PF ${"%.2f".format(rec.profitFactor)}", color = TextSecondary, fontSize = 11.sp)
                            }
                            MonoValueText(
                                text = "${if (rec.totalProfitUsd >= 0) "+" else ""}$${"%,.2f".format(rec.totalProfitUsd)}",
                                color = if (rec.totalProfitUsd >= 0) BullGreenBright else BearRed,
                                fontSizeSp = 13
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextSecondary, fontSize = 12.sp)
        MonoValueText(value, color = TextPrimary, fontSizeSp = 12)
    }
}
