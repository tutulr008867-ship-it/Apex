package com.example.model

enum class MarketCategory(val label: String) {
    ALL("All"),
    CRYPTO("Crypto"),
    FOREX("Forex"),
    METALS("Metals"),
    STOCKS("Stocks"),
    INDICES("Indices")
}

enum class Timeframe(
    val label: String,
    val binanceInterval: String,
    val yahooInterval: String,
    val yahooRange: String,
    val intervalMs: Long,
    val krakenIntervalMin: Int? = null,
    val coinbaseGranularitySec: Int? = null
) {
    M1("M1", "1m", "1m", "1d", 60_000L, krakenIntervalMin = 1, coinbaseGranularitySec = 60),
    M5("M5", "5m", "5m", "5d", 300_000L, krakenIntervalMin = 5, coinbaseGranularitySec = 300),
    M15("M15", "15m", "15m", "5d", 900_000L, krakenIntervalMin = 15, coinbaseGranularitySec = 900),
    M30("M30", "30m", "30m", "1mo", 1_800_000L, krakenIntervalMin = 30),
    H1("H1", "1h", "60m", "1mo", 3_600_000L, krakenIntervalMin = 60, coinbaseGranularitySec = 3600),
    H4("H4", "4h", "60m", "3mo", 14_400_000L, krakenIntervalMin = 240),
    D1("D1", "1d", "1d", "1y", 86_400_000L, krakenIntervalMin = 1440, coinbaseGranularitySec = 86400),
    W1("W1", "1w", "1wk", "2y", 604_800_000L, krakenIntervalMin = 10080),
    MN1("MN1", "1M", "1mo", "5y", 2_592_000_000L)
}

enum class SignalAction(val label: String) {
    BUY("BUY"),
    SELL("SELL"),
    HOLD("HOLD"),
    NO_TRADE("NO TRADE")
}

enum class OperatingMode {
    SIGNAL_ONLY,
    AUTO_TRADING
}

enum class TradingEnvironment {
    PAPER,
    LIVE
}

enum class ScannerFilterType(val label: String) {
    ALL("All Setups"),
    BULLISH("Strong Bullish"),
    BEARISH("Strong Bearish"),
    BREAKOUT("Breakouts"),
    REVERSAL("Reversals"),
    HIGH_VOLUME("High Volume"),
    LIQUIDITY_SWEEP("Liquidity Sweeps"),
    HIGH_RISK("High Risk")
}

data class InstrumentSpec(
    val symbol: String,
    val displayName: String,
    val category: MarketCategory,
    val decimals: Int,
    val pipSize: Double,
    val binanceSymbol: String? = null,
    val yahooSymbol: String? = null,
    val mt5Symbol: String = symbol,
    val defaultSpreadPips: Double = 1.5,
    val coinbaseSymbol: String? = null,
    val krakenPair: String? = null,
    val spotPair: String? = null,
    val yahooFallbackSymbol: String? = null
)

data class CandleBar(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class MarketQuote(
    val spec: InstrumentSpec,
    val bid: Double,
    val ask: Double,
    val lastPrice: Double,
    val previousPrice: Double,
    val change24hPct: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val sparkline: List<Double>,
    val sourceLabel: String,
    val updatedAtMs: Long,
    val isLive: Boolean,
    val isStale: Boolean = false
) {
    val spread: Double get() = (ask - bid).coerceAtLeast(0.0)
    val isTickUp: Boolean get() = lastPrice >= previousPrice
}

enum class IndicatorCategory(val label: String) {
    TREND("Trend"),
    MOMENTUM("Momentum"),
    VOLATILITY("Volatility"),
    VOLUME("Volume"),
    STRUCTURE("Structure")
}

data class TechnicalIndicatorItem(
    val index: Int,
    val name: String,
    val category: IndicatorCategory,
    val valueText: String,
    val signal: SignalAction
)

data class TechnicalSnapshot(
    val symbol: String,
    val timeframe: Timeframe,
    val currentPrice: Double,
    val rsi14: Double,
    val rsiSeries: List<Double>,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val macdLineSeries: List<Double>,
    val macdSignalSeries: List<Double>,
    val macdHistSeries: List<Double>,
    val ema9Series: List<Double>,
    val ema21Series: List<Double>,
    val ema26Series: List<Double> = emptyList(),
    val ema50Series: List<Double>,
    val ema200: Double,
    val sma20: Double,
    val sma50: Double,
    val sma100: Double = 0.0,
    val bbUpper: Double,
    val bbMiddle: Double,
    val bbLower: Double,
    val vwap: Double,
    val atr14: Double,
    val stochK: Double,
    val stochD: Double,
    val adx14: Double,
    val cci20: Double = 0.0,
    val williamsR14: Double = -50.0,
    val mfi14: Double = 50.0,
    val obvBullish: Boolean = true,
    val roc12: Double = 0.0,
    val stochRsi14: Double = 50.0,
    val supertrendLevel: Double = 0.0,
    val supertrendBullish: Boolean = true,
    val ichimokuTenkan: Double = 0.0,
    val ichimokuKijun: Double = 0.0,
    val ichimokuSpanA: Double = 0.0,
    val ichimokuSpanB: Double = 0.0,
    val ichimokuBias: String = "Neutral",
    val parabolicSar: Double = 0.0,
    val parabolicSarBullish: Boolean = true,
    val cmf20: Double = 0.0,
    val keltnerUpper: Double = 0.0,
    val keltnerLower: Double = 0.0,
    val donchianUpper: Double = 0.0,
    val donchianLower: Double = 0.0,
    val momentum10: Double = 0.0,
    val pivotP: Double = 0.0,
    val pivotR1: Double = 0.0,
    val pivotS1: Double = 0.0,
    val indicators: List<TechnicalIndicatorItem> = emptyList(),
    val fibLevels: Map<String, Double>,
    val supportLevels: List<Double>,
    val resistanceLevels: List<Double>,
    val candlestickPattern: String,
    val marketStructure: String,
    val liquidityZone: String,
    val volumeProfile: String,
    val trendDirection: String,
    val consensusAction: SignalAction,
    val consensusConfidence: Int,
    val bullishScore: Int,
    val bearishScore: Int,
    val recommendedEntryLow: Double,
    val recommendedEntryHigh: Double,
    val recommendedStopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val tp3: Double,
    val riskRewardRatio: Double,
    val technicalSummary: String,
    val invalidationCondition: String
)

data class TradingSignal(
    val id: String,
    val symbol: String,
    val category: MarketCategory,
    val timeframe: Timeframe,
    val action: SignalAction,
    val entryLow: Double,
    val entryHigh: Double,
    val stopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val tp3: Double,
    val riskReward: Double,
    val confidence: Int,
    val marketDirection: String,
    val technicalExplanation: String,
    val fundamentalNewsImpact: String,
    val invalidationConditions: String,
    val createdAtMs: Long,
    val isAiVerified: Boolean = false,
    val riskAgentApproved: Boolean = true,
    val riskAgentNote: String = "Within account risk parameters",
    val sourceTag: String = "Consensus"
)

data class ScannerOpportunity(
    val symbol: String,
    val category: MarketCategory,
    val timeframe: Timeframe,
    val action: SignalAction,
    val confidence: Int,
    val setupType: ScannerFilterType,
    val setupReason: String,
    val sparkline: List<Double>,
    val lastPrice: Double,
    val changePct: Double
)

enum class AgentRole(
    val index: Int,
    val title: String,
    val shortTitle: String,
    val specialty: String
) {
    MARKET_RESEARCH(1, "Market Research Agent", "Market Research", "Cross-asset regime, session flow & volatility context"),
    TECHNICAL_ANALYSIS(2, "Technical Analysis Agent", "Technical Analysis", "RSI, MACD, EMA/SMA, BB, VWAP, ATR, Stoch, ADX & patterns"),
    FUNDAMENTAL_ANALYSIS(3, "Fundamental Analysis Agent", "Fundamental Analysis", "Macro yields, central bank bias, earnings & crypto flow"),
    NEWS_INTELLIGENCE(4, "News Intelligence Agent", "News Intelligence", "Event risk, economic calendar & headline sentiment"),
    TREND_DETECTION(5, "Trend Detection Agent", "Trend Detection", "Multi-timeframe alignment & BOS/CHoCH market structure"),
    LIQUIDITY_ANALYSIS(6, "Liquidity Analysis Agent", "Liquidity Agent", "Order blocks, stop hunts, sweeps & imbalance zones"),
    STRATEGY_DEVELOPMENT(7, "Strategy Development Agent", "Strategy Agent", "Confluence playbook selection & entry/exit tuning"),
    RISK_MANAGEMENT(8, "Risk Management Agent", "Risk Management", "Veto authority: position sizing, SL, daily loss & drawdown"),
    BACKTESTING(9, "Backtesting Agent", "Backtesting", "Historical expectancy, win rate & Monte Carlo stability"),
    TRADE_EXECUTION(10, "Trade Execution Agent", "Execution", "Spread/slippage check, duplicate guard & order routing"),
    CHIEF_AI(11, "Chief AI Trading Agent", "Chief AI Agent", "Final multi-agent synthesis & authoritative decision")
}

data class AiAgentReport(
    val role: AgentRole,
    val stance: SignalAction,
    val confidence: Int,
    val summary: String,
    val keyMetric: String,
    val isOnline: Boolean = true,
    val isVetoActive: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class AiOrchestrationState(
    val isAnalyzing: Boolean = false,
    val symbol: String = "BTCUSDT",
    val timeframe: Timeframe = Timeframe.M15,
    val agentReports: List<AiAgentReport> = emptyList(),
    val chiefSummary: String = "",
    val errorMessage: String? = null,
    val lastCompletedAtMs: Long? = null
)

data class RiskSettings(
    val riskPerTradePct: Double = 1.0,
    val maxDailyLossPct: Double = 5.0,
    val maxDrawdownPct: Double = 12.0,
    val maxOpenPositions: Int = 5,
    val maxExposurePct: Double = 30.0,
    val requireStopLoss: Boolean = true,
    val trailingStopEnabled: Boolean = true,
    val staleDataThresholdSec: Int = 20
)

data class OpenPosition(
    val id: String,
    val symbol: String,
    val side: SignalAction,
    val entryPrice: Double,
    val currentPrice: Double,
    val units: Double,
    val stopLoss: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val takeProfit3: Double,
    val trailingStopDistance: Double?,
    val openedAtMs: Long,
    val environment: TradingEnvironment,
    val sourceAgent: String
) {
    val unrealizedPnl: Double
        get() = when (side) {
            SignalAction.BUY -> (currentPrice - entryPrice) * units
            SignalAction.SELL -> (entryPrice - currentPrice) * units
            else -> 0.0
        }

    val riskDollars: Double
        get() = kotlin.math.abs(entryPrice - stopLoss) * units
}

data class BacktestConfig(
    val symbol: String = "BTCUSDT",
    val timeframe: Timeframe = Timeframe.M15,
    val simulationsCount: Int = 10_000,
    val spreadBps: Double = 4.0,
    val feeBps: Double = 5.0,
    val slippageBps: Double = 2.5,
    val fundingBpsPerDay: Double = 1.0,
    val riskPerTradePct: Double = 1.0,
    val initialCapital: Double = 10_000.0
)

data class BacktestReport(
    val symbol: String,
    val timeframe: Timeframe,
    val simulationsCount: Int,
    val historicalBarsUsed: Int,
    val tradesCount: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val maxDrawdownPct: Double,
    val totalProfitUsd: Double,
    val averageRiskReward: Double,
    val sharpeRatio: Double,
    val averageTradeDurationBars: Double,
    val equityCurve: List<Double>,
    val isSimulatedDisclaimer: String = "Simulated historical & Monte Carlo backtest with realistic spreads, fees, slippage, and zero look-ahead bias. Past or simulated results do not guarantee live profits.",
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class ApiConnectionConfig(
    val binanceApiKey: String = "",
    val binanceApiSecret: String = "",
    val binanceWithdrawalsDisabledConfirmed: Boolean = true,
    val mt5BridgeUrl: String = "",
    val mt5AccountLogin: String = "",
    val mt5BridgeToken: String = "",
    val stockBrokerProvider: String = "Alpaca / Polygon",
    val stockApiKey: String = "",
    val stockApiSecret: String = "",
    val tradingViewWidgetEnabled: Boolean = true,
    val geminiApiKey: String = ""
)

data class ApiHealthStatus(
    val binanceConnected: Boolean = true,
    val mt5BridgeConnected: Boolean = false,
    val multiAssetFeedConnected: Boolean = false,
    val aiLogicReady: Boolean = true,
    val lastFeedSyncMs: Long = 0L,
    val statusNote: String = "Connecting to live market streams..."
)
