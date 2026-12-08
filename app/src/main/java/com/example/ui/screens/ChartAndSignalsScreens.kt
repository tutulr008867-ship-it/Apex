package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.market.InstrumentCatalog
import com.example.model.IndicatorCategory
import com.example.model.MarketQuote
import com.example.model.SignalAction
import com.example.model.Timeframe
import com.example.model.TradingSignal
import com.example.ui.components.CandlestickProChart
import com.example.ui.components.LiveStatusDot
import com.example.ui.components.MacdSubChart
import com.example.ui.components.MonoValueText
import com.example.ui.components.RsiSubChart
import com.example.ui.components.SignalPillBadge
import com.example.ui.components.TradingCard
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedContainer
import com.example.ui.theme.BgBlack
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBorder
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.BullGreenContainer
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardNavy
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ChartUiState

@Composable
fun LiveTradingChartScreen(
    selectedSymbol: String,
    selectedTimeframe: Timeframe,
    chartState: ChartUiState,
    quotes: Map<String, MarketQuote>,
    liveClockMs: Long,
    watchlist: Set<String>,
    signals: List<TradingSignal>,
    isAiAnalyzing: Boolean,
    onBack: () -> Unit,
    onSelectSymbol: (String) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onToggleWatchlist: (String) -> Unit,
    onExecuteSignal: (TradingSignal) -> Unit,
    onRunAiAgents: (String, Timeframe) -> Unit,
    formatPrice: (String, Double) -> String
) {
    var symbolDropdownOpen by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showBollinger by remember { mutableStateOf(false) }
    var showVwap by remember { mutableStateOf(true) }
    var showFib by remember { mutableStateOf(false) }
    var showEma26 by remember { mutableStateOf(true) }
    var showSupertrend by remember { mutableStateOf(false) }
    var selectedIndicatorCategory by remember { mutableStateOf<IndicatorCategory?>(null) }

    val quote = quotes[selectedSymbol]
    val spec = InstrumentCatalog.find(selectedSymbol)
    val isStarred = watchlist.contains(selectedSymbol)

    val matchingSignal = signals.firstOrNull { it.symbol == selectedSymbol && it.isAiVerified }
        ?: signals.firstOrNull { it.symbol == selectedSymbol }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header (matching Screenshot 1 Phone 2)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chart_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { symbolDropdownOpen = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("chart_symbol_selector"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedSymbol,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select Pair", tint = TextSecondary)
                    }
                    DropdownMenu(
                        expanded = symbolDropdownOpen,
                        onDismissRequest = { symbolDropdownOpen = false },
                        containerColor = CardNavy
                    ) {
                        InstrumentCatalog.allInstruments.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${item.symbol} • ${item.category.label}",
                                        color = if (item.symbol == selectedSymbol) GoldPrimary else TextPrimary
                                    )
                                },
                                onClick = {
                                    symbolDropdownOpen = false
                                    onSelectSymbol(item.symbol)
                                }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onToggleWatchlist(selectedSymbol) }) {
                        Icon(
                            imageVector = if (isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Favorite Pair",
                            tint = GoldPrimary
                        )
                    }
                    IconButton(onClick = { isFullscreen = !isFullscreen }) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Toggle Fullscreen Chart",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        // Live Bid/Ask MetaTrader Strip + 1s Candle Countdown
        item {
            val tfMs = selectedTimeframe.intervalMs
            val remSec = ((tfMs - (liveClockMs % tfMs)) / 1000L).coerceAtLeast(0L)
            val countdown = if (remSec >= 3600L) {
                "%02d:%02d:%02d".format(remSec / 3600, (remSec % 3600) / 60, remSec % 60)
            } else {
                "%02d:%02d".format(remSec / 60, remSec % 60)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MonoValueText(
                            text = quote?.let { formatPrice(selectedSymbol, it.lastPrice) } ?: "--",
                            color = if (quote?.isTickUp != false) BullGreenBright else BearRed,
                            fontSizeSp = 20
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        quote?.let {
                            val sign = if (it.change24hPct >= 0) "+" else ""
                            Text(
                                text = "$sign${"%.2f".format(it.change24hPct)}%",
                                color = if (it.change24hPct >= 0) BullGreenBright else BearRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    LiveStatusDot(
                        isLive = quote?.isStale == false,
                        label = "${quote?.sourceLabel ?: "SYNCING"} • ${formatTimeShort(liveClockMs)}"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = quote?.let {
                            "Bid ${formatPrice(selectedSymbol, it.bid)}  |  Ask ${formatPrice(selectedSymbol, it.ask)}"
                        } ?: "Bid --  |  Ask --",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Bar close $countdown",
                        color = GoldPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Timeframe Bar M1 .. MN1 (matching Screenshot 1 Phone 2)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Timeframe.entries) { tf ->
                    val selected = tf == selectedTimeframe
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectTimeframe(tf) }
                            .testTag("tf_chip_${tf.label}"),
                        color = if (selected) GoldContainer else CardNavy,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) GoldPrimary else CardBorder)
                    ) {
                        Text(
                            text = tf.label,
                            color = if (selected) GoldPrimary else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Chart + RSI + MACD Section
        item {
            when (chartState) {
                is ChartUiState.Loading -> {
                    TradingCard(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = GoldPrimary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Loading live $selectedSymbol candles...", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
                is ChartUiState.Error -> {
                    TradingCard(modifier = Modifier.fillMaxWidth(), borderColor = BearRed) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Market Feed Error", color = BearRed, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(chartState.message, color = TextSecondary, fontSize = 13.sp)
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = { onSelectSymbol(selectedSymbol) }) {
                                Text("Retry Feed", color = GoldPrimary)
                            }
                        }
                    }
                }
                is ChartUiState.Ready -> {
                    val tech = chartState.technical
                    TradingCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            // Overlay toggles
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item { IndicatorToggleChip("EMA 9/21", true) {} }
                                item { IndicatorToggleChip("EMA 26", showEma26) { showEma26 = !showEma26 } }
                                item { IndicatorToggleChip("Supertrend", showSupertrend) { showSupertrend = !showSupertrend } }
                                item { IndicatorToggleChip("BB", showBollinger) { showBollinger = !showBollinger } }
                                item { IndicatorToggleChip("VWAP", showVwap) { showVwap = !showVwap } }
                                item { IndicatorToggleChip("Fib", showFib) { showFib = !showFib } }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            CandlestickProChart(
                                bars = chartState.bars,
                                technical = tech,
                                showEma = true,
                                showEma26 = showEma26,
                                showBollinger = showBollinger,
                                showVwap = showVwap,
                                showFib = showFib,
                                showSupertrend = showSupertrend,
                                decimals = spec.decimals,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isFullscreen) 320.dp else 210.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("RSI (14)", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                MonoValueText(
                                    text = "${"%.1f".format(tech.rsi14)}",
                                    color = TextPrimary,
                                    fontSizeSp = 11
                                )
                            }
                            RsiSubChart(rsiSeries = tech.rsiSeries)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("MACD (12, 26, 9)", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                MonoValueText(
                                    text = "${"%.4f".format(tech.macdLine)}",
                                    color = if (tech.macdHistogram >= 0) BullGreenBright else BearRed,
                                    fontSizeSp = 11
                                )
                            }
                            MacdSubChart(
                                macdLine = tech.macdLineSeries,
                                signalLine = tech.macdSignalSeries,
                                hist = tech.macdHistSeries
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Full 26-Indicator Technical Matrix
                    val bullCount = tech.indicators.count { it.signal == SignalAction.BUY }
                    val bearCount = tech.indicators.count { it.signal == SignalAction.SELL }
                    val holdCount = tech.indicators.count { it.signal == SignalAction.HOLD || it.signal == SignalAction.NO_TRADE }
                    val filteredIndicators = if (selectedIndicatorCategory == null) {
                        tech.indicators
                    } else {
                        tech.indicators.filter { it.category == selectedIndicatorCategory }
                    }
                    TradingCard(modifier = Modifier.fillMaxWidth().testTag("indicators_26_matrix_card")) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${tech.indicators.size}-Indicator Technical Matrix",
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "$bullCount BUY • $bearCount SELL • $holdCount HOLD",
                                    color = TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    IndicatorToggleChip(
                                        label = "All (${tech.indicators.size})",
                                        active = selectedIndicatorCategory == null
                                    ) { selectedIndicatorCategory = null }
                                }
                                items(IndicatorCategory.entries) { cat ->
                                    IndicatorToggleChip(
                                        label = cat.label,
                                        active = selectedIndicatorCategory == cat
                                    ) { selectedIndicatorCategory = cat }
                                }
                            }

                            filteredIndicators.forEach { item ->
                                val sigColor = when (item.signal) {
                                    SignalAction.BUY -> BullGreenBright
                                    SignalAction.SELL -> BearRed
                                    else -> GoldPrimary
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.index}. ${item.name}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = item.valueText,
                                        color = TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = item.signal.label,
                                        color = sigColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            TechRow("Liquidity", tech.liquidityZone)
                            TechRow("Volume", tech.volumeProfile)
                            TechRow("Support / Resist", "${tech.supportLevels.firstOrNull()?.let { formatPrice(selectedSymbol, it) } ?: "-"} / ${tech.resistanceLevels.firstOrNull()?.let { formatPrice(selectedSymbol, it) } ?: "-"}")
                        }
                    }
                }
            }
        }

        // Featured Green/Red Signal Breakdown Card (matching Screenshot 1 Phone 2)
        if (matchingSignal != null) {
            item {
                DetailedSignalCard(
                    signal = matchingSignal,
                    isAiAnalyzing = isAiAnalyzing,
                    formatPrice = formatPrice,
                    onExecute = { onExecuteSignal(matchingSignal) },
                    onAskAiAgents = { onRunAiAgents(selectedSymbol, selectedTimeframe) }
                )
            }
        }
    }
}

@Composable
private fun IndicatorToggleChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        color = if (active) GoldContainer else BgBlack,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (active) GoldPrimary else CardBorder)
    ) {
        Text(
            text = label,
            color = if (active) GoldPrimary else TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TechRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextSecondary, fontSize = 11.sp)
        Text(value, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun DetailedSignalCard(
    signal: TradingSignal,
    isAiAnalyzing: Boolean,
    formatPrice: (String, Double) -> String,
    onExecute: () -> Unit,
    onAskAiAgents: () -> Unit
) {
    val isBull = signal.action == SignalAction.BUY
    val isBear = signal.action == SignalAction.SELL
    val cardBorder = when {
        isBull -> BullGreenBorder
        isBear -> BearRed
        else -> CardBorder
    }
    val cardBg = when {
        isBull -> BullGreenContainer
        isBear -> BearRedContainer
        else -> CardNavy
    }

    TradingCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = cardBorder,
        containerColor = cardBg
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isBear) Icons.AutoMirrored.Filled.TrendingDown else Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = if (isBear) BearRed else BullGreenBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${signal.action.label} SIGNAL",
                        color = if (isBear) BearRed else if (isBull) BullGreenBright else GoldPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp
                    )
                }
                Surface(
                    color = BgBlack.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, cardBorder)
                ) {
                    Text(
                        text = "Confidence: ${signal.confidence}%",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SignalPriceLine("Entry Zone", "${formatPrice(signal.symbol, signal.entryLow)} - ${formatPrice(signal.symbol, signal.entryHigh)}")
                    SignalPriceLine("Stop Loss", formatPrice(signal.symbol, signal.stopLoss))
                    SignalPriceLine("Take Profit 1", formatPrice(signal.symbol, signal.tp1))
                    SignalPriceLine("Take Profit 2", formatPrice(signal.symbol, signal.tp2))
                    SignalPriceLine("Take Profit 3", formatPrice(signal.symbol, signal.tp3))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("R/R Ratio", color = TextSecondary, fontSize = 11.sp)
                    MonoValueText(
                        text = "1:${"%.1f".format(signal.riskReward)}",
                        color = GoldPrimary,
                        fontSizeSp = 22
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(signal.timeframe.label, color = TextSecondary, fontSize = 11.sp)
                    Text(formatTimeShort(signal.createdAtMs), color = TextMuted, fontSize = 10.sp)
                }
            }

            Text(
                text = "Trend: ${signal.marketDirection} • ${signal.sourceTag}",
                color = if (isBear) BearRed else BullGreenBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Reason: ${signal.technicalExplanation}",
                color = TextPrimary,
                fontSize = 12.sp
            )
            Text(
                text = "Fundamentals & News: ${signal.fundamentalNewsImpact}",
                color = TextSecondary,
                fontSize = 11.sp
            )
            Text(
                text = "Invalidation: ${signal.invalidationConditions}",
                color = GoldPrimary,
                fontSize = 11.sp
            )
            Text(
                text = signal.riskAgentNote,
                color = if (signal.riskAgentApproved) BullGreenBright else BearRed,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExecute,
                    enabled = (isBull || isBear) && signal.riskAgentApproved,
                    modifier = Modifier.weight(1f).testTag("execute_signal_${signal.symbol}"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isBear) BearRed else BullGreen,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Execute ${signal.action.label}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onAskAiAgents,
                    enabled = !isAiAnalyzing,
                    modifier = Modifier.weight(1f).testTag("ask_11_agents_${signal.symbol}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, GoldPrimary)
                ) {
                    if (isAiAnalyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = GoldPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.SmartToy, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("11 AI Agents", color = GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalPriceLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$label:", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(88.dp))
        MonoValueText(text = value, color = TextPrimary, fontSizeSp = 12)
    }
}

@Composable
fun AiSignalsScreen(
    signals: List<TradingSignal>,
    isAiAnalyzing: Boolean,
    onOpenChart: (String) -> Unit,
    onExecuteSignal: (TradingSignal) -> Unit,
    onRunAiAgents: (String, Timeframe) -> Unit,
    formatPrice: (String, Double) -> String
) {
    var selectedFilter by remember { mutableStateOf<SignalAction?>(null) }
    val filtered = if (selectedFilter == null) signals else signals.filter { it.action == selectedFilter }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("AI Trading Signals", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text("Live multi-timeframe technical & 11-agent consensus", color = TextSecondary, fontSize = 12.sp)
                }
                LiveStatusDot(isLive = true, label = "${signals.size} Active")
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("All (${signals.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldContainer,
                            selectedLabelColor = GoldPrimary
                        )
                    )
                }
                items(SignalAction.entries) { action ->
                    FilterChip(
                        selected = selectedFilter == action,
                        onClick = { selectedFilter = action },
                        label = { Text(action.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldContainer,
                            selectedLabelColor = GoldPrimary
                        )
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No signals match the selected filter yet.", color = TextSecondary)
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { sig ->
                TradingCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenChart(sig.symbol) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sig.symbol, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${sig.timeframe.label} • ${sig.category.label}", color = TextSecondary, fontSize = 11.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SignalPillBadge(sig.action)
                                Spacer(modifier = Modifier.width(8.dp))
                                MonoValueText("${sig.confidence}%", color = GoldPrimary, fontSizeSp = 13)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Entry ${formatPrice(sig.symbol, sig.entryLow)}", color = TextSecondary, fontSize = 11.sp)
                            Text("SL ${formatPrice(sig.symbol, sig.stopLoss)}", color = BearRed, fontSize = 11.sp)
                            Text("TP1 ${formatPrice(sig.symbol, sig.tp1)}", color = BullGreenBright, fontSize = 11.sp)
                            Text("R/R 1:${"%.1f".format(sig.riskReward)}", color = GoldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Text(sig.technicalExplanation, color = TextSecondary, fontSize = 12.sp)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenChart(sig.symbol) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Text("Open Chart", color = TextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onRunAiAgents(sig.symbol, sig.timeframe) },
                                enabled = !isAiAnalyzing,
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, GoldPrimary)
                            ) {
                                Text(if (sig.isAiVerified) "AI Verified" else "Ask 11 Agents", color = GoldPrimary, fontSize = 12.sp)
                            }
                            if (sig.action == SignalAction.BUY || sig.action == SignalAction.SELL) {
                                Button(
                                    onClick = { onExecuteSignal(sig) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (sig.action == SignalAction.BUY) BullGreen else BearRed
                                    )
                                ) {
                                    Text(sig.action.label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
