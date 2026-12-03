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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.model.MarketCategory
import com.example.model.MarketQuote
import com.example.model.ScannerFilterType
import com.example.model.ScannerOpportunity
import com.example.model.SignalAction
import com.example.ui.components.LiveStatusDot
import com.example.ui.components.MiniSparklineChart
import com.example.ui.components.MonoValueText
import com.example.ui.components.SignalPillBadge
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.TradingCard
import com.example.ui.theme.BearRed
import com.example.ui.theme.BgBlack
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardNavy
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MarketOverviewScreen(
    quotes: Map<String, MarketQuote>,
    onBack: () -> Unit,
    onOpenChart: (String) -> Unit,
    formatPrice: (String, Double) -> String
) {
    var selectedCategory by remember { mutableStateOf(MarketCategory.ALL) }
    val filteredSpecs = remember(selectedCategory) {
        if (selectedCategory == MarketCategory.ALL) InstrumentCatalog.allInstruments
        else InstrumentCatalog.allInstruments.filter { it.category == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding()
    ) {
        SubScreenTopBar(
            title = "Market Overview",
            onBack = onBack,
            trailing = {
                LiveStatusDot(isLive = quotes.values.any { it.isLive && !it.isStale }, label = "1s Live")
            }
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(MarketCategory.entries) { cat ->
                FilterChip(
                    selected = cat == selectedCategory,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldContainer,
                        selectedLabelColor = GoldPrimary
                    )
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredSpecs, key = { it.symbol }) { spec ->
                val quote = quotes[spec.symbol]
                val isUp = (quote?.change24hPct ?: 0.0) >= 0.0

                TradingCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenChart(spec.symbol) }
                        .testTag("market_row_${spec.symbol}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(spec.symbol, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(spec.category.label, color = GoldPrimary, fontSize = 10.sp)
                            }
                            Text(spec.displayName, color = TextSecondary, fontSize = 11.sp)
                            Text(
                                text = quote?.let {
                                    "Bid ${formatPrice(spec.symbol, it.bid)} • Ask ${formatPrice(spec.symbol, it.ask)} • ${it.sourceLabel}"
                                } ?: "Connecting to live provider...",
                                color = if (quote?.isStale == true) BearRed else TextMuted,
                                fontSize = 10.sp
                            )
                        }

                        MiniSparklineChart(
                            points = quote?.sparkline ?: emptyList(),
                            isBullish = isUp,
                            modifier = Modifier
                                .width(64.dp)
                                .height(28.dp)
                        )

                        Column(
                            modifier = Modifier.weight(0.9f),
                            horizontalAlignment = Alignment.End
                        ) {
                            MonoValueText(
                                text = quote?.let { formatPrice(spec.symbol, it.lastPrice) } ?: "--",
                                color = if (quote?.isTickUp != false) BullGreenBright else BearRed,
                                fontSizeSp = 15
                            )
                            Text(
                                text = quote?.let {
                                    "${if (isUp) "+" else ""}${"%.2f".format(it.change24hPct)}%"
                                } ?: "--%",
                                color = if (isUp) BullGreenBright else BearRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MarketScannerScreen(
    opportunities: List<ScannerOpportunity>,
    chartsScanned: Int,
    isScanning: Boolean,
    onRefreshScan: () -> Unit,
    onOpenChart: (String) -> Unit
) {
    var showFilters by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(MarketCategory.ALL) }
    var selectedSetup by remember { mutableStateOf(ScannerFilterType.ALL) }
    var minConfidence by remember { mutableFloatStateOf(50f) }

    val filtered = remember(opportunities, selectedCategory, selectedSetup, minConfidence) {
        opportunities.filter { opp ->
            (selectedCategory == MarketCategory.ALL || opp.category == selectedCategory) &&
                (selectedSetup == ScannerFilterType.ALL || opp.setupType == selectedSetup ||
                    (selectedSetup == ScannerFilterType.BULLISH && opp.action == SignalAction.BUY) ||
                    (selectedSetup == ScannerFilterType.BEARISH && opp.action == SignalAction.SELL)) &&
                opp.confidence >= minConfidence.toInt()
        }
    }

    val bullishCount = opportunities.count { it.action == SignalAction.BUY }
    val bearishCount = opportunities.count { it.action == SignalAction.SELL }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header (matching Screenshot 1 Phone 3)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Market Scanner",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Row {
                    IconButton(onClick = onRefreshScan, enabled = !isScanning) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = GoldPrimary, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = "Rescan Markets", tint = GoldPrimary)
                        }
                    }
                    IconButton(
                        onClick = { showFilters = !showFilters },
                        modifier = Modifier.testTag("scanner_filter_btn")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Filter Scanner", tint = TextPrimary)
                    }
                }
            }
        }

        // Top Summary Card (matching Screenshot 1 Phone 3)
        item {
            TradingCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(GoldContainer)
                                .border(1.5.dp, GoldPrimary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TrackChanges,
                                contentDescription = "Charts Scanned",
                                tint = GoldPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            MonoValueText(text = "${chartsScanned}+", color = GoldPrimary, fontSizeSp = 28)
                            Text("Charts Scanned", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = BgBlack.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Bullish", color = TextSecondary, fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                MonoValueText(text = bullishCount.toString(), color = BullGreenBright, fontSizeSp = 22)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = BgBlack.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Bearish", color = TextSecondary, fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                MonoValueText(text = bearishCount.toString(), color = BearRed, fontSizeSp = 22)
                            }
                        }
                    }
                }
            }
        }

        // Expandable Filter Panel
        if (showFilters) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Market Filter", color = GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(MarketCategory.entries) { cat ->
                                FilterChip(
                                    selected = cat == selectedCategory,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Text("Setup / Strategy Filter", color = GoldPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ScannerFilterType.entries) { setup ->
                                FilterChip(
                                    selected = setup == selectedSetup,
                                    onClick = { selectedSetup = setup },
                                    label = { Text(setup.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Text("Min Confidence: ${minConfidence.toInt()}%", color = TextPrimary, fontSize = 12.sp)
                        Slider(
                            value = minConfidence,
                            onValueChange = { minConfidence = it },
                            valueRange = 35f..90f,
                            colors = SliderDefaults.colors(thumbColor = GoldPrimary, activeTrackColor = GoldPrimary)
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Top Opportunities",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        if (filtered.isEmpty()) {
            item {
                TradingCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isScanning) "Scanning live multi-market feeds..." else "No opportunities match the active filter.",
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { "${it.symbol}_${it.timeframe}" }) { opp ->
                val isBull = opp.action == SignalAction.BUY
                TradingCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenChart(opp.symbol) }
                        .testTag("scanner_opp_${opp.symbol}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(opp.symbol, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("${opp.timeframe.label} • ${opp.setupType.label}", color = TextSecondary, fontSize = 11.sp)
                        }

                        MiniSparklineChart(
                            points = opp.sparkline,
                            isBullish = isBull,
                            modifier = Modifier
                                .width(86.dp)
                                .height(30.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(horizontalAlignment = Alignment.End) {
                            SignalPillBadge(opp.action)
                            Spacer(modifier = Modifier.height(4.dp))
                            MonoValueText(text = "${opp.confidence}%", color = TextPrimary, fontSizeSp = 13)
                        }
                    }
                }
            }
        }
    }
}
