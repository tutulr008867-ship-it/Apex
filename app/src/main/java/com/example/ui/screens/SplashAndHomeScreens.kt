package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.market.InstrumentCatalog
import com.example.model.AgentRole
import com.example.model.ApiHealthStatus
import com.example.model.MarketQuote
import com.example.model.ScannerOpportunity
import com.example.model.SignalAction
import com.example.ui.components.AppRoutes
import com.example.ui.components.GoldBarHistogramChart
import com.example.ui.components.LiveStatusDot
import com.example.ui.components.MiniSparklineChart
import com.example.ui.components.MonoValueText
import com.example.ui.components.SplashGlobeBackdrop
import com.example.ui.components.TradingCard
import com.example.ui.theme.BearRed
import com.example.ui.theme.BgBlack
import com.example.ui.theme.BgNavy
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardNavy
import com.example.ui.theme.CardNavyElevated
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    var targetProgress by remember { mutableFloatStateOf(0.15f) }
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 1500),
        label = "splash_progress"
    )

    LaunchedEffect(Unit) {
        targetProgress = 1.0f
        delay(1750L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(BgBlack, Color(0xFF071124), BgBlack))
            )
    ) {
        SplashGlobeBackdrop(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(id = R.drawable.img_splash_bull),
                    contentDescription = "AI Trading Command Center emblem",
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(28.dp)),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "AI TRADING",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp),
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "COMMAND CENTER",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                    color = GoldPrimary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Smarter Analysis.\nBetter Trading.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CardNavy)
                        .border(1.dp, CardBorder, RoundedCornerShape(999.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(listOf(BullGreen, BullGreenBright))
                            )
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Loading...",
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun HomeDashboardScreen(
    quotes: Map<String, MarketQuote>,
    apiHealth: ApiHealthStatus,
    opportunities: List<ScannerOpportunity>,
    chartsScanned: Int,
    todayPnlUsd: Double,
    accountEquity: Double,
    unreadNotifications: Int,
    isAutoTrading: Boolean,
    isEmergencyStopped: Boolean,
    onOpenChart: (String) -> Unit,
    onNavigate: (String) -> Unit,
    formatPrice: (String, Double) -> String
) {
    val featuredSymbols = listOf("BTCUSDT", "XAUUSD", "TSLA", "EURUSD")
    val bullishCount = opportunities.count { it.action == SignalAction.BUY }
    val bearishCount = opportunities.count { it.action == SignalAction.SELL }
    val pnlPct = if (accountEquity > 0) (todayPnlUsd / accountEquity) * 100.0 else 0.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand Header Bar (matching Screenshot 1 Phone 1)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GoldContainer)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = "AI Trading Brand",
                            tint = GoldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "AI TRADING",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "COMMAND CENTER",
                            color = GoldPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onNavigate(AppRoutes.NOTIFICATIONS) },
                        modifier = Modifier.testTag("home_notifications_btn")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotifications > 0) {
                                    Badge(containerColor = BearRed) {
                                        Text(
                                            text = unreadNotifications.coerceAtMost(99).toString(),
                                            color = TextPrimary,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = "Notifications",
                                tint = TextPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = { onNavigate(AppRoutes.SETTINGS) },
                        modifier = Modifier.testTag("home_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Settings and API Connections",
                            tint = TextPrimary
                        )
                    }
                }
            }
        }

        // Live 1s Ticker Cards Row (BTCUSDT, XAUUSD, TSLA, EURUSD)
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(featuredSymbols, key = { it }) { symbol ->
                    val quote = quotes[symbol]
                    val spec = InstrumentCatalog.find(symbol)
                    val isUp = (quote?.change24hPct ?: 0.0) >= 0.0
                    TradingCard(
                        modifier = Modifier
                            .width(136.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenChart(symbol) }
                            .testTag("ticker_card_$symbol")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = symbol,
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = quote?.sourceLabel?.take(6) ?: spec.category.label,
                                    color = TextMuted,
                                    fontSize = 9.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            MonoValueText(
                                text = quote?.let { formatPrice(symbol, it.lastPrice) } ?: "Syncing...",
                                color = when {
                                    quote == null -> TextPrimary
                                    quote.lastPrice > quote.previousPrice -> BullGreenBright
                                    quote.lastPrice < quote.previousPrice -> BearRed
                                    else -> TextPrimary
                                },
                                fontSizeSp = 15
                            )
                            Text(
                                text = quote?.let {
                                    val sign = if (it.change24hPct >= 0) "+" else ""
                                    "$sign${"%.2f".format(it.change24hPct)}%"
                                } ?: "--%",
                                color = if (isUp) BullGreenBright else BearRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            MiniSparklineChart(
                                points = quote?.sparkline ?: emptyList(),
                                isBullish = isUp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                            )
                        }
                    }
                }
            }
        }

        // Market Overview Card (matching Screenshot 1 Phone 1)
        item {
            TradingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onNavigate(AppRoutes.MARKETS) }
                    .testTag("market_overview_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Market Overview",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        LiveStatusDot(
                            isLive = apiHealth.binanceConnected || apiHealth.multiAssetFeedConnected,
                            label = if (apiHealth.mt5BridgeConnected) "MT5 + WS Live" else "Live 1s Feed"
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = "Bullish",
                                tint = BullGreenBright,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Bullish", color = TextSecondary, fontSize = 12.sp)
                                MonoValueText(
                                    text = bullishCount.toString(),
                                    color = TextPrimary,
                                    fontSizeSp = 20
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(36.dp)
                                .background(CardBorder)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.TrendingDown,
                                contentDescription = "Bearish",
                                tint = BearRed,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Bearish", color = TextSecondary, fontSize = 12.sp)
                                MonoValueText(
                                    text = bearishCount.toString(),
                                    color = TextPrimary,
                                    fontSizeSp = 20
                                )
                            }
                        }
                    }
                }
            }
        }

        // Today's P/L + Charts Scanned Row (matching Screenshot 1 Phone 1)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TradingCard(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNavigate(AppRoutes.PORTFOLIO) }
                        .testTag("today_pnl_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Today's P/L", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        val pnlPos = todayPnlUsd >= 0
                        MonoValueText(
                            text = "${if (pnlPos) "+" else "-"}$${"%,.2f".format(kotlin.math.abs(todayPnlUsd))}",
                            color = if (pnlPos) BullGreenBright else BearRed,
                            fontSizeSp = 19
                        )
                        Text(
                            text = "(${if (pnlPos) "+" else ""}${"%.2f".format(pnlPct)}%)",
                            color = if (pnlPos) BullGreenBright else BearRed,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        MiniSparklineChart(
                            points = listOf(100.0, 102.0, 101.4, 104.5, 103.8, 107.2, 109.0 + pnlPct),
                            isBullish = pnlPos,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                        )
                    }
                }

                TradingCard(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNavigate(AppRoutes.SCANNER) }
                        .testTag("charts_scanned_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Charts Scanned", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        MonoValueText(
                            text = "${chartsScanned}+",
                            color = GoldPrimary,
                            fontSizeSp = 22
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        GoldBarHistogramChart(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        )
                    }
                }
            }
        }

        // Eleven AI Agents Grid Card (matching Screenshot 1 Phone 1)
        item {
            TradingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onNavigate(AppRoutes.AGENTS) }
                    .testTag("home_ai_agents_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AI Agents (11)",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        LiveStatusDot(isLive = true, label = "Live")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    val rows = AgentRole.entries.chunked(4)
                    rows.forEach { rowAgents ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            rowAgents.forEach { agent ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onNavigate(AppRoutes.AGENTS) }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(GoldContainer)
                                            .border(1.2.dp, GoldPrimary.copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = iconForAgent(agent),
                                            contentDescription = agent.title,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = agent.shortTitle,
                                        color = TextSecondary,
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        lineHeight = 12.sp,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Module Grid (matching Screenshot 2 Phone 2)
        item {
            val quickLinks = listOf(
                Triple("Markets", Icons.Filled.CandlestickChart, AppRoutes.MARKETS),
                Triple("Backtest", Icons.Filled.Assessment, AppRoutes.BACKTEST),
                Triple("Risk Manager", Icons.Filled.Shield, AppRoutes.RISK),
                Triple("Portfolio", Icons.Filled.AccountBalanceWallet, AppRoutes.PORTFOLIO),
                Triple("Trade History", Icons.Filled.History, AppRoutes.HISTORY),
                Triple("Settings", Icons.Filled.Settings, AppRoutes.SETTINGS)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickLinks.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (label, icon, route) ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNavigate(route) },
                                color = CardNavyElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (route == AppRoutes.RISK) BullGreenBright else GoldPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = label,
                                        color = TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary Start / Automated Trading CTA (matching Screenshot 2 Phone 2)
        item {
            Button(
                onClick = { onNavigate(AppRoutes.TRADE) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("home_start_trading_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isEmergencyStopped) BearRed else BullGreenBright,
                    contentColor = BgBlack
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isEmergencyStopped -> "Trading Halted — Review Safety"
                        isAutoTrading -> "Auto Trading Active — Manage"
                        else -> "Start Trading"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

fun iconForAgent(role: AgentRole): ImageVector = when (role) {
    AgentRole.MARKET_RESEARCH -> Icons.Filled.Search
    AgentRole.TECHNICAL_ANALYSIS -> Icons.Filled.QueryStats
    AgentRole.FUNDAMENTAL_ANALYSIS -> Icons.Filled.AccountBalance
    AgentRole.NEWS_INTELLIGENCE -> Icons.Filled.Newspaper
    AgentRole.TREND_DETECTION -> Icons.AutoMirrored.Filled.TrendingUp
    AgentRole.LIQUIDITY_ANALYSIS -> Icons.Filled.WaterDrop
    AgentRole.STRATEGY_DEVELOPMENT -> Icons.Filled.Lightbulb
    AgentRole.RISK_MANAGEMENT -> Icons.Filled.Security
    AgentRole.BACKTESTING -> Icons.Filled.Timeline
    AgentRole.TRADE_EXECUTION -> Icons.Filled.Bolt
    AgentRole.CHIEF_AI -> Icons.Filled.SmartToy
}
