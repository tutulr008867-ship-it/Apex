package com.example.data.market

import com.example.model.CandleBar
import com.example.model.IndicatorCategory
import com.example.model.SignalAction
import com.example.model.TechnicalIndicatorItem
import com.example.model.TechnicalSnapshot
import com.example.model.Timeframe
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object TechnicalAnalysisEngine {

    fun analyze(
        symbol: String,
        timeframe: Timeframe,
        bars: List<CandleBar>
    ): TechnicalSnapshot? {
        if (bars.size < 30) return null

        val closes = bars.map { it.close }
        val volumes = bars.map { it.volume }
        val currentPrice = closes.last()

        val ema9Series = emaSeries(closes, 9)
        val ema21Series = emaSeries(closes, 21)
        val ema26Series = emaSeries(closes, 26)
        val ema50Series = emaSeries(closes, 50)
        val ema200Series = emaSeries(closes, min(200, closes.size))

        val sma20 = closes.takeLast(20).average()
        val sma50 = closes.takeLast(min(50, closes.size)).average()
        val sma100 = closes.takeLast(min(100, closes.size)).average()

        val rsiSeries = rsiSeries(closes, 14)
        val rsi14 = rsiSeries.lastOrNull() ?: 50.0

        val (macdLineSeries, macdSignalSeries, macdHistSeries) = macd(closes)
        val macdLine = macdLineSeries.lastOrNull() ?: 0.0
        val macdSignal = macdSignalSeries.lastOrNull() ?: 0.0
        val macdHistogram = macdHistSeries.lastOrNull() ?: 0.0

        // Bollinger Bands (20, 2.0)
        val bbWindow = closes.takeLast(20)
        val bbMiddle = bbWindow.average()
        val variance = bbWindow.map { (it - bbMiddle).pow(2) }.average()
        val stdDev = sqrt(variance)
        val bbUpper = bbMiddle + 2.0 * stdDev
        val bbLower = bbMiddle - 2.0 * stdDev

        // VWAP (over recent 40 bars)
        val vwapSlice = bars.takeLast(min(40, bars.size))
        val volSum = vwapSlice.sumOf { max(it.volume, 1e-6) }
        val pvSum = vwapSlice.sumOf { ((it.high + it.low + it.close) / 3.0) * max(it.volume, 1e-6) }
        val vwap = if (volSum > 0.0) pvSum / volSum else currentPrice

        // ATR(14)
        val atr14 = computeAtr(bars, 14).coerceAtLeast(currentPrice * 0.0005)

        // Stochastic (14, 3)
        val (stochK, stochD) = computeStochastic(bars, 14)

        // ADX(14)
        val (adx14, pdi14, mdi14) = computeAdxDetails(bars, 14)

        // Additional Institutional Indicators (16..26)
        val cci20 = computeCci(bars, 20)
        val williamsR14 = computeWilliamsR(bars, 14)
        val mfi14 = computeMfi(bars, 14)
        val obvBullish = computeObvBullish(bars)
        val roc12 = computeRoc(closes, 12)
        val stochRsi14 = computeStochRsi(rsiSeries, 14)
        val (supertrendLevel, supertrendBullish) = computeSupertrend(bars, 10, 3.0)
        val ichimoku = computeIchimoku(bars, currentPrice)
        val (parabolicSar, parabolicSarBullish) = computeParabolicSar(bars)
        val cmf20 = computeCmf(bars, 20)

        val ema20 = emaSeries(closes, 20).lastOrNull() ?: sma20
        val keltnerUpper = ema20 + atr14 * 1.5
        val keltnerLower = ema20 - atr14 * 1.5

        val donchianSlice = bars.takeLast(min(20, bars.size))
        val donchianUpper = donchianSlice.maxOf { it.high }
        val donchianLower = donchianSlice.minOf { it.low }
        val donchianMid = (donchianUpper + donchianLower) / 2.0

        val prev10Close = closes.getOrElse(max(0, closes.size - 11)) { currentPrice }
        val momentum10 = currentPrice - prev10Close

        val pivotSource = bars[max(0, bars.size - 2)]
        val pivotP = (pivotSource.high + pivotSource.low + pivotSource.close) / 3.0
        val pivotR1 = 2.0 * pivotP - pivotSource.low
        val pivotS1 = 2.0 * pivotP - pivotSource.high

        // Swing highs/lows for Fibonacci & Support/Resistance
        val lookbackBars = bars.takeLast(min(60, bars.size))
        val swingHigh = lookbackBars.maxOf { it.high }
        val swingLow = lookbackBars.minOf { it.low }
        val range = (swingHigh - swingLow).coerceAtLeast(atr14)

        val fibLevels = linkedMapOf(
            "0.236" to swingHigh - range * 0.236,
            "0.382" to swingHigh - range * 0.382,
            "0.500" to swingHigh - range * 0.500,
            "0.618" to swingHigh - range * 0.618,
            "0.786" to swingHigh - range * 0.786
        )

        val (supports, resistances) = detectSupportResistance(lookbackBars, currentPrice)
        val pattern = detectCandlestickPattern(bars)
        val structure = detectMarketStructure(bars)
        val liquidityZone = detectLiquidityZone(lookbackBars, currentPrice, atr14)

        val recentVol = volumes.lastOrNull() ?: 0.0
        val avgVol = volumes.takeLast(min(21, volumes.size)).dropLast(1).average().coerceAtLeast(1e-6)
        val volRatio = recentVol / avgVol
        val volumeProfile = when {
            volRatio >= 1.6 -> "High Volume Surge (${"%.1f".format(volRatio)}x avg)"
            volRatio >= 1.1 -> "Above-Average Volume (${"%.1f".format(volRatio)}x avg)"
            else -> "Normal/Low Volume (${"%.1f".format(volRatio)}x avg)"
        }

        // Transparent weighted scoring across all indicator pillars
        var bullPoints = 0
        var bearPoints = 0
        val reasons = mutableListOf<String>()

        val ema9 = ema9Series.last()
        val ema21 = ema21Series.last()
        val ema26 = ema26Series.last()
        val ema50 = ema50Series.last()
        val ema200 = ema200Series.last()

        val emaStackSignal = when {
            ema9 > ema21 && ema21 > ema26 -> {
                bullPoints += 16
                reasons.add("EMA 9>21>26 aligned")
                SignalAction.BUY
            }
            ema9 < ema21 && ema21 < ema26 -> {
                bearPoints += 16
                reasons.add("EMA 9<21<26 aligned")
                SignalAction.SELL
            }
            ema9 > ema21 -> {
                bullPoints += 10
                SignalAction.BUY
            }
            else -> {
                bearPoints += 10
                SignalAction.SELL
            }
        }

        val emaLongSignal = when {
            currentPrice > ema50 && currentPrice > ema200 -> {
                bullPoints += 14
                SignalAction.BUY
            }
            currentPrice < ema50 && currentPrice < ema200 -> {
                bearPoints += 14
                SignalAction.SELL
            }
            currentPrice > ema200 -> {
                bullPoints += 6
                SignalAction.HOLD
            }
            else -> {
                bearPoints += 6
                SignalAction.HOLD
            }
        }

        val smaSignal = when {
            currentPrice > sma20 && sma20 > sma50 -> {
                bullPoints += 8
                SignalAction.BUY
            }
            currentPrice < sma20 && sma20 < sma50 -> {
                bearPoints += 8
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val vwapSignal = if (currentPrice > vwap) {
            bullPoints += 8
            SignalAction.BUY
        } else {
            bearPoints += 8
            SignalAction.SELL
        }

        val rsiSignal = when {
            rsi14 in 52.0..72.0 -> {
                bullPoints += 12
                reasons.add("RSI ${"%.1f".format(rsi14)} bullish")
                SignalAction.BUY
            }
            rsi14 < 32.0 -> {
                bullPoints += 10
                reasons.add("RSI oversold (${"%.1f".format(rsi14)})")
                SignalAction.BUY
            }
            rsi14 in 28.0..48.0 -> {
                bearPoints += 12
                reasons.add("RSI ${"%.1f".format(rsi14)} bearish")
                SignalAction.SELL
            }
            rsi14 > 74.0 -> {
                bearPoints += 10
                reasons.add("RSI overbought (${"%.1f".format(rsi14)})")
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val macdSignalBias = when {
            macdLine > macdSignal && macdHistogram > 0 -> {
                bullPoints += 14
                reasons.add("MACD bullish")
                SignalAction.BUY
            }
            macdLine < macdSignal && macdHistogram < 0 -> {
                bearPoints += 14
                reasons.add("MACD bearish")
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val stochSignalBias = when {
            stochK > stochD && stochK < 80.0 -> {
                bullPoints += 6
                SignalAction.BUY
            }
            stochK < stochD && stochK > 20.0 -> {
                bearPoints += 6
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val adxSignalBias = when {
            adx14 >= 20.0 && pdi14 > mdi14 -> {
                bullPoints += 8
                SignalAction.BUY
            }
            adx14 >= 20.0 && mdi14 > pdi14 -> {
                bearPoints += 8
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val bbSignalBias = when {
            currentPrice <= bbLower * 1.002 -> {
                bullPoints += 6
                SignalAction.BUY
            }
            currentPrice >= bbUpper * 0.998 -> {
                bearPoints += 6
                SignalAction.SELL
            }
            currentPrice > bbMiddle -> SignalAction.BUY
            currentPrice < bbMiddle -> SignalAction.SELL
            else -> SignalAction.HOLD
        }

        val cciSignal = when {
            cci20 > 100.0 -> {
                bullPoints += 7
                SignalAction.BUY
            }
            cci20 < -100.0 -> {
                bearPoints += 7
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val williamsSignal = when {
            williamsR14 > -30.0 -> {
                bullPoints += 5
                SignalAction.BUY
            }
            williamsR14 < -70.0 -> {
                bearPoints += 5
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val mfiSignal = when {
            mfi14 in 52.0..80.0 || mfi14 < 25.0 -> {
                bullPoints += 6
                SignalAction.BUY
            }
            mfi14 in 20.0..48.0 || mfi14 > 80.0 -> {
                bearPoints += 6
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val obvSignal = if (obvBullish) {
            bullPoints += 6
            SignalAction.BUY
        } else {
            bearPoints += 6
            SignalAction.SELL
        }

        val rocSignal = when {
            roc12 > 0.15 -> {
                bullPoints += 5
                SignalAction.BUY
            }
            roc12 < -0.15 -> {
                bearPoints += 5
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val stochRsiSignal = when {
            stochRsi14 > 60.0 || stochRsi14 < 15.0 -> {
                bullPoints += 4
                SignalAction.BUY
            }
            stochRsi14 < 40.0 || stochRsi14 > 85.0 -> {
                bearPoints += 4
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val supertrendSignal = if (supertrendBullish) {
            bullPoints += 12
            reasons.add("Supertrend Bullish")
            SignalAction.BUY
        } else {
            bearPoints += 12
            reasons.add("Supertrend Bearish")
            SignalAction.SELL
        }

        val ichimokuSignal = when {
            ichimoku.bias == "Above Cloud" -> {
                bullPoints += 10
                SignalAction.BUY
            }
            ichimoku.bias == "Below Cloud" -> {
                bearPoints += 10
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val sarSignal = if (parabolicSarBullish) {
            bullPoints += 7
            SignalAction.BUY
        } else {
            bearPoints += 7
            SignalAction.SELL
        }

        val cmfSignal = when {
            cmf20 > 0.05 -> {
                bullPoints += 6
                SignalAction.BUY
            }
            cmf20 < -0.05 -> {
                bearPoints += 6
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val keltnerSignal = when {
            currentPrice > ema20 -> SignalAction.BUY
            currentPrice < ema20 -> SignalAction.SELL
            else -> SignalAction.HOLD
        }

        val donchianSignal = when {
            currentPrice >= donchianUpper - atr14 * 0.2 -> {
                bullPoints += 5
                SignalAction.BUY
            }
            currentPrice <= donchianLower + atr14 * 0.2 -> {
                bearPoints += 5
                SignalAction.SELL
            }
            currentPrice > donchianMid -> SignalAction.BUY
            else -> SignalAction.SELL
        }

        val momentumSignal = when {
            momentum10 > 0 -> {
                bullPoints += 5
                SignalAction.BUY
            }
            momentum10 < 0 -> {
                bearPoints += 5
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val pivotSignal = when {
            currentPrice > pivotP -> {
                bullPoints += 5
                SignalAction.BUY
            }
            currentPrice < pivotP -> {
                bearPoints += 5
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val volSignal = if (volRatio >= 1.25) {
            if (closes.last() >= bars.last().open) {
                bullPoints += 8
                SignalAction.BUY
            } else {
                bearPoints += 8
                SignalAction.SELL
            }
        } else {
            SignalAction.HOLD
        }

        val structureSignal = when {
            structure.contains("Bullish") -> {
                bullPoints += 8
                SignalAction.BUY
            }
            structure.contains("Bearish") -> {
                bearPoints += 8
                SignalAction.SELL
            }
            else -> SignalAction.HOLD
        }

        val fibMid = fibLevels["0.500"] ?: currentPrice
        val fibSignal = when {
            currentPrice > fibMid -> SignalAction.BUY
            currentPrice < fibMid -> SignalAction.SELL
            else -> SignalAction.HOLD
        }

        val atrPct = (atr14 / currentPrice.coerceAtLeast(1e-9)) * 100.0
        val bbWidthPct = ((bbUpper - bbLower) / bbMiddle.coerceAtLeast(1e-9)) * 100.0

        // Complete 26-Indicator List
        val indicators26 = listOf(
            TechnicalIndicatorItem(1, "RSI (14)", IndicatorCategory.MOMENTUM, "${"%.1f".format(rsi14)}", rsiSignal),
            TechnicalIndicatorItem(2, "MACD (12,26,9)", IndicatorCategory.MOMENTUM, "${"%.4f".format(macdLine)} / ${"%.4f".format(macdHistogram)}", macdSignalBias),
            TechnicalIndicatorItem(3, "EMA Stack (9/21/26)", IndicatorCategory.TREND, "${formatPriceHint(ema9)} / ${formatPriceHint(ema26)}", emaStackSignal),
            TechnicalIndicatorItem(4, "EMA 50 / 200", IndicatorCategory.TREND, "${formatPriceHint(ema50)} / ${formatPriceHint(ema200)}", emaLongSignal),
            TechnicalIndicatorItem(5, "SMA (20/50/100)", IndicatorCategory.TREND, "${formatPriceHint(sma20)} / ${formatPriceHint(sma100)}", smaSignal),
            TechnicalIndicatorItem(6, "Bollinger Bands (20,2)", IndicatorCategory.VOLATILITY, "W ${"%.2f".format(bbWidthPct)}% (${formatPriceHint(bbLower)}-${formatPriceHint(bbUpper)})", bbSignalBias),
            TechnicalIndicatorItem(7, "VWAP", IndicatorCategory.VOLUME, formatPriceHint(vwap), vwapSignal),
            TechnicalIndicatorItem(8, "ATR (14)", IndicatorCategory.VOLATILITY, "${formatPriceHint(atr14)} (${"%.2f".format(atrPct)}%)", SignalAction.HOLD),
            TechnicalIndicatorItem(9, "Stochastic (14,3)", IndicatorCategory.MOMENTUM, "%K ${"%.1f".format(stochK)} / %D ${"%.1f".format(stochD)}", stochSignalBias),
            TechnicalIndicatorItem(10, "ADX (14)", IndicatorCategory.TREND, "${"%.1f".format(adx14)} (+DI ${"%.0f".format(pdi14)}/-DI ${"%.0f".format(mdi14)})", adxSignalBias),
            TechnicalIndicatorItem(11, "CCI (20)", IndicatorCategory.MOMENTUM, "${"%.1f".format(cci20)}", cciSignal),
            TechnicalIndicatorItem(12, "Williams %R (14)", IndicatorCategory.MOMENTUM, "${"%.1f".format(williamsR14)}", williamsSignal),
            TechnicalIndicatorItem(13, "MFI (14)", IndicatorCategory.VOLUME, "${"%.1f".format(mfi14)}", mfiSignal),
            TechnicalIndicatorItem(14, "OBV Trend", IndicatorCategory.VOLUME, if (obvBullish) "Accumulation (Rising)" else "Distribution (Falling)", obvSignal),
            TechnicalIndicatorItem(15, "ROC (12)", IndicatorCategory.MOMENTUM, "${if (roc12 >= 0) "+" else ""}${"%.2f".format(roc12)}%", rocSignal),
            TechnicalIndicatorItem(16, "StochRSI (14)", IndicatorCategory.MOMENTUM, "${"%.1f".format(stochRsi14)}", stochRsiSignal),
            TechnicalIndicatorItem(17, "Supertrend (10,3)", IndicatorCategory.TREND, "${if (supertrendBullish) "UP" else "DOWN"} @ ${formatPriceHint(supertrendLevel)}", supertrendSignal),
            TechnicalIndicatorItem(18, "Ichimoku Cloud (9,26,52)", IndicatorCategory.TREND, "${ichimoku.bias} (${formatPriceHint(ichimoku.spanA)}/${formatPriceHint(ichimoku.spanB)})", ichimokuSignal),
            TechnicalIndicatorItem(19, "Parabolic SAR", IndicatorCategory.TREND, "${if (parabolicSarBullish) "Below" else "Above"} @ ${formatPriceHint(parabolicSar)}", sarSignal),
            TechnicalIndicatorItem(20, "Chaikin Money Flow (20)", IndicatorCategory.VOLUME, "${if (cmf20 >= 0) "+" else ""}${"%.3f".format(cmf20)}", cmfSignal),
            TechnicalIndicatorItem(21, "Keltner Channel (20,1.5)", IndicatorCategory.VOLATILITY, "${formatPriceHint(keltnerLower)} - ${formatPriceHint(keltnerUpper)}", keltnerSignal),
            TechnicalIndicatorItem(22, "Donchian Channel (20)", IndicatorCategory.VOLATILITY, "${formatPriceHint(donchianLower)} - ${formatPriceHint(donchianUpper)}", donchianSignal),
            TechnicalIndicatorItem(23, "Momentum (10)", IndicatorCategory.MOMENTUM, "${if (momentum10 >= 0) "+" else ""}${formatPriceHint(abs(momentum10))}", momentumSignal),
            TechnicalIndicatorItem(24, "Pivot Points (P/R1/S1)", IndicatorCategory.STRUCTURE, "P ${formatPriceHint(pivotP)} | R1 ${formatPriceHint(pivotR1)}", pivotSignal),
            TechnicalIndicatorItem(25, "Fibonacci (0.500/0.618)", IndicatorCategory.STRUCTURE, "${formatPriceHint(fibMid)} / ${formatPriceHint(fibLevels["0.618"] ?: currentPrice)}", fibSignal),
            TechnicalIndicatorItem(26, "Structure & Liquidity", IndicatorCategory.STRUCTURE, "$pattern • $structure", structureSignal.takeIf { it != SignalAction.HOLD } ?: volSignal)
        )

        val totalScore = (bullPoints + bearPoints).coerceAtLeast(1)
        val netDiff = abs(bullPoints - bearPoints)
        val rawConfidence = ((max(bullPoints, bearPoints).toDouble() / totalScore) * 100.0)
            .toInt()
            .coerceIn(35, 95)

        val consensusAction = when {
            adx14 < 14.0 && netDiff < 16 -> SignalAction.NO_TRADE
            netDiff < 12 -> SignalAction.HOLD
            bullPoints > bearPoints && rawConfidence >= 58 -> SignalAction.BUY
            bearPoints > bullPoints && rawConfidence >= 58 -> SignalAction.SELL
            else -> SignalAction.HOLD
        }

        val trendDirection = when {
            bullPoints >= bearPoints + 18 -> "Bullish"
            bearPoints >= bullPoints + 18 -> "Bearish"
            else -> "Sideways / Consolidating"
        }

        val slDist = atr14 * 1.4
        val entryLow: Double
        val entryHigh: Double
        val sl: Double
        val tp1: Double
        val tp2: Double
        val tp3: Double

        if (consensusAction == SignalAction.SELL) {
            entryLow = currentPrice - atr14 * 0.15
            entryHigh = currentPrice + atr14 * 0.25
            sl = currentPrice + slDist
            tp1 = currentPrice - slDist * 1.5
            tp2 = currentPrice - slDist * 2.5
            tp3 = currentPrice - slDist * 3.5
        } else {
            entryLow = currentPrice - atr14 * 0.25
            entryHigh = currentPrice + atr14 * 0.15
            sl = currentPrice - slDist
            tp1 = currentPrice + slDist * 1.5
            tp2 = currentPrice + slDist * 2.5
            tp3 = currentPrice + slDist * 3.5
        }

        val riskReward = (abs(tp2 - currentPrice) / abs(currentPrice - sl).coerceAtLeast(1e-9))
            .coerceIn(1.2, 5.0)

        val summary = "${reasons.take(3).joinToString(", ")}; $pattern; $volumeProfile."
        val invalidation = if (consensusAction == SignalAction.SELL) {
            "Invalidate if ${timeframe.label} candle closes above ${formatPriceHint(sl)} or MACD flips positive."
        } else {
            "Invalidate if ${timeframe.label} candle closes below ${formatPriceHint(sl)} or RSI drops under 40."
        }

        return TechnicalSnapshot(
            symbol = symbol,
            timeframe = timeframe,
            currentPrice = currentPrice,
            rsi14 = rsi14,
            rsiSeries = rsiSeries,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHistogram,
            macdLineSeries = macdLineSeries,
            macdSignalSeries = macdSignalSeries,
            macdHistSeries = macdHistSeries,
            ema9Series = ema9Series,
            ema21Series = ema21Series,
            ema26Series = ema26Series,
            ema50Series = ema50Series,
            ema200 = ema200,
            sma20 = sma20,
            sma50 = sma50,
            sma100 = sma100,
            bbUpper = bbUpper,
            bbMiddle = bbMiddle,
            bbLower = bbLower,
            vwap = vwap,
            atr14 = atr14,
            stochK = stochK,
            stochD = stochD,
            adx14 = adx14,
            cci20 = cci20,
            williamsR14 = williamsR14,
            mfi14 = mfi14,
            obvBullish = obvBullish,
            roc12 = roc12,
            stochRsi14 = stochRsi14,
            supertrendLevel = supertrendLevel,
            supertrendBullish = supertrendBullish,
            ichimokuTenkan = ichimoku.tenkan,
            ichimokuKijun = ichimoku.kijun,
            ichimokuSpanA = ichimoku.spanA,
            ichimokuSpanB = ichimoku.spanB,
            ichimokuBias = ichimoku.bias,
            parabolicSar = parabolicSar,
            parabolicSarBullish = parabolicSarBullish,
            cmf20 = cmf20,
            keltnerUpper = keltnerUpper,
            keltnerLower = keltnerLower,
            donchianUpper = donchianUpper,
            donchianLower = donchianLower,
            momentum10 = momentum10,
            pivotP = pivotP,
            pivotR1 = pivotR1,
            pivotS1 = pivotS1,
            indicators = indicators26,
            fibLevels = fibLevels,
            supportLevels = supports,
            resistanceLevels = resistances,
            candlestickPattern = pattern,
            marketStructure = structure,
            liquidityZone = liquidityZone,
            volumeProfile = volumeProfile,
            trendDirection = trendDirection,
            consensusAction = consensusAction,
            consensusConfidence = rawConfidence,
            bullishScore = bullPoints,
            bearishScore = bearPoints,
            recommendedEntryLow = entryLow,
            recommendedEntryHigh = entryHigh,
            recommendedStopLoss = sl,
            tp1 = tp1,
            tp2 = tp2,
            tp3 = tp3,
            riskRewardRatio = riskReward,
            technicalSummary = summary,
            invalidationCondition = invalidation
        )
    }

    private fun formatPriceHint(value: Double): String {
        return when {
            value >= 1000 -> "%,.2f".format(value)
            value >= 10 -> "%.2f".format(value)
            else -> "%.4f".format(value)
        }
    }

    fun emaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1)
        val result = ArrayList<Double>(values.size)
        var ema = values.first()
        result.add(ema)
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result.add(ema)
        }
        return result
    }

    private fun rsiSeries(closes: List<Double>, period: Int): List<Double> {
        if (closes.size <= period) return List(closes.size) { 50.0 }
        val result = MutableList(closes.size) { 50.0 }
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in period + 1 until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return result
    }

    private fun macd(closes: List<Double>): Triple<List<Double>, List<Double>, List<Double>> {
        val ema12 = emaSeries(closes, 12)
        val ema26 = emaSeries(closes, 26)
        val macdLine = closes.indices.map { ema12[it] - ema26[it] }
        val signalLine = emaSeries(macdLine, 9)
        val hist = closes.indices.map { macdLine[it] - signalLine[it] }
        return Triple(macdLine, signalLine, hist)
    }

    fun computeAtr(bars: List<CandleBar>, period: Int): Double {
        if (bars.size < 2) return 0.0
        val trs = ArrayList<Double>(bars.size - 1)
        for (i in 1 until bars.size) {
            val cur = bars[i]
            val prevClose = bars[i - 1].close
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
            trs.add(tr)
        }
        return trs.takeLast(min(period, trs.size)).average()
    }

    private fun computeStochastic(bars: List<CandleBar>, period: Int): Pair<Double, Double> {
        if (bars.size < period + 3) return 50.0 to 50.0
        val ks = ArrayList<Double>()
        for (i in period - 1 until bars.size) {
            val window = bars.subList(i - period + 1, i + 1)
            val lowest = window.minOf { it.low }
            val highest = window.maxOf { it.high }
            val denom = (highest - lowest).coerceAtLeast(1e-9)
            ks.add(((bars[i].close - lowest) / denom) * 100.0)
        }
        val k = ks.lastOrNull() ?: 50.0
        val d = ks.takeLast(3).average()
        return k to d
    }

    private fun computeAdxDetails(bars: List<CandleBar>, period: Int): Triple<Double, Double, Double> {
        if (bars.size < period + 2) return Triple(20.0, 25.0, 25.0)
        val plusDm = ArrayList<Double>()
        val minusDm = ArrayList<Double>()
        val trList = ArrayList<Double>()
        for (i in 1 until bars.size) {
            val upMove = bars[i].high - bars[i - 1].high
            val downMove = bars[i - 1].low - bars[i].low
            plusDm.add(if (upMove > downMove && upMove > 0) upMove else 0.0)
            minusDm.add(if (downMove > upMove && downMove > 0) downMove else 0.0)
            trList.add(
                max(
                    bars[i].high - bars[i].low,
                    max(abs(bars[i].high - bars[i - 1].close), abs(bars[i].low - bars[i - 1].close))
                )
            )
        }
        val atr = trList.takeLast(period).average().coerceAtLeast(1e-9)
        val pdi = (plusDm.takeLast(period).average() / atr) * 100.0
        val mdi = (minusDm.takeLast(period).average() / atr) * 100.0
        val sum = (pdi + mdi).coerceAtLeast(1e-9)
        val adx = ((abs(pdi - mdi) / sum) * 100.0).coerceIn(5.0, 75.0)
        return Triple(adx, pdi, mdi)
    }

    private fun computeCci(bars: List<CandleBar>, period: Int): Double {
        val slice = bars.takeLast(min(period, bars.size))
        if (slice.isEmpty()) return 0.0
        val tps = slice.map { (it.high + it.low + it.close) / 3.0 }
        val smaTp = tps.average()
        val meanDev = tps.map { abs(it - smaTp) }.average().coerceAtLeast(1e-9)
        return ((tps.last() - smaTp) / (0.015 * meanDev)).coerceIn(-350.0, 350.0)
    }

    private fun computeWilliamsR(bars: List<CandleBar>, period: Int): Double {
        val slice = bars.takeLast(min(period, bars.size))
        val highest = slice.maxOf { it.high }
        val lowest = slice.minOf { it.low }
        val denom = (highest - lowest).coerceAtLeast(1e-9)
        return (((highest - slice.last().close) / denom) * -100.0).coerceIn(-100.0, 0.0)
    }

    private fun computeMfi(bars: List<CandleBar>, period: Int): Double {
        if (bars.size < period + 1) return 50.0
        val slice = bars.takeLast(period + 1)
        var posFlow = 0.0
        var negFlow = 0.0
        for (i in 1 until slice.size) {
            val tpPrev = (slice[i - 1].high + slice[i - 1].low + slice[i - 1].close) / 3.0
            val tpCur = (slice[i].high + slice[i].low + slice[i].close) / 3.0
            val rawFlow = tpCur * max(slice[i].volume, 1e-6)
            if (tpCur >= tpPrev) posFlow += rawFlow else negFlow += rawFlow
        }
        if (negFlow <= 1e-9) return 100.0
        val ratio = posFlow / negFlow
        return (100.0 - (100.0 / (1.0 + ratio))).coerceIn(0.0, 100.0)
    }

    private fun computeObvBullish(bars: List<CandleBar>): Boolean {
        if (bars.size < 12) return true
        val obv = ArrayList<Double>(bars.size)
        var acc = 0.0
        obv.add(acc)
        for (i in 1 until bars.size) {
            val vol = max(bars[i].volume, 1.0)
            acc += when {
                bars[i].close > bars[i - 1].close -> vol
                bars[i].close < bars[i - 1].close -> -vol
                else -> 0.0
            }
            obv.add(acc)
        }
        val obvEma = obv.takeLast(10).average()
        return obv.last() >= obvEma
    }

    private fun computeRoc(closes: List<Double>, period: Int): Double {
        if (closes.size <= period) return 0.0
        val base = closes[closes.size - 1 - period].coerceAtLeast(1e-9)
        return ((closes.last() - base) / base) * 100.0
    }

    private fun computeStochRsi(rsiSeries: List<Double>, period: Int): Double {
        val slice = rsiSeries.takeLast(min(period, rsiSeries.size))
        if (slice.isEmpty()) return 50.0
        val minRsi = slice.minOrNull() ?: 50.0
        val maxRsi = slice.maxOrNull() ?: 50.0
        val span = maxRsi - minRsi
        if (span < 1e-6) return 50.0
        return (((slice.last() - minRsi) / span) * 100.0).coerceIn(0.0, 100.0)
    }

    private fun computeSupertrend(bars: List<CandleBar>, period: Int, multiplier: Double): Pair<Double, Boolean> {
        if (bars.size < period + 2) return bars.last().close to true
        var prevUpper = 0.0
        var prevLower = 0.0
        var isBullish = true
        for (i in period until bars.size) {
            val window = bars.subList(max(0, i - period), i + 1)
            val atr = computeAtr(window, period).coerceAtLeast(bars[i].close * 0.0005)
            val hl2 = (bars[i].high + bars[i].low) / 2.0
            var upper = hl2 + multiplier * atr
            var lower = hl2 - multiplier * atr
            if (i > period) {
                if (lower <= prevLower && bars[i - 1].close >= prevLower) {
                    lower = prevLower
                }
                if (upper >= prevUpper && bars[i - 1].close <= prevUpper) {
                    upper = prevUpper
                }
                isBullish = when {
                    bars[i].close > prevUpper -> true
                    bars[i].close < prevLower -> false
                    else -> isBullish
                }
            }
            prevUpper = upper
            prevLower = lower
        }
        return (if (isBullish) prevLower else prevUpper) to isBullish
    }

    private data class IchimokuResult(
        val tenkan: Double,
        val kijun: Double,
        val spanA: Double,
        val spanB: Double,
        val bias: String
    )

    private fun midpoint(slice: List<CandleBar>): Double {
        val hi = slice.maxOf { it.high }
        val lo = slice.minOf { it.low }
        return (hi + lo) / 2.0
    }

    private fun computeIchimoku(bars: List<CandleBar>, price: Double): IchimokuResult {
        val tenkan = midpoint(bars.takeLast(min(9, bars.size)))
        val kijun = midpoint(bars.takeLast(min(26, bars.size)))
        val spanA = (tenkan + kijun) / 2.0
        val spanB = midpoint(bars.takeLast(min(52, bars.size)))
        val top = max(spanA, spanB)
        val bottom = min(spanA, spanB)
        val bias = when {
            price > top -> "Above Cloud"
            price < bottom -> "Below Cloud"
            else -> "In Cloud"
        }
        return IchimokuResult(tenkan, kijun, spanA, spanB, bias)
    }

    private fun computeParabolicSar(bars: List<CandleBar>): Pair<Double, Boolean> {
        if (bars.size < 4) return bars.last().low to true
        var isUp = bars[1].close >= bars[0].close
        var af = 0.02
        var sar = if (isUp) bars[0].low else bars[0].high
        var ep = if (isUp) bars[1].high else bars[1].low
        for (i in 2 until bars.size) {
            val bar = bars[i]
            sar += af * (ep - sar)
            if (isUp) {
                sar = min(sar, min(bars[i - 1].low, bars[i - 2].low))
                if (bar.low < sar) {
                    isUp = false
                    sar = ep
                    ep = bar.low
                    af = 0.02
                } else if (bar.high > ep) {
                    ep = bar.high
                    af = min(0.20, af + 0.02)
                }
            } else {
                sar = max(sar, max(bars[i - 1].high, bars[i - 2].high))
                if (bar.high > sar) {
                    isUp = true
                    sar = ep
                    ep = bar.high
                    af = 0.02
                } else if (bar.low < ep) {
                    ep = bar.low
                    af = min(0.20, af + 0.02)
                }
            }
        }
        return sar to isUp
    }

    private fun computeCmf(bars: List<CandleBar>, period: Int): Double {
        val slice = bars.takeLast(min(period, bars.size))
        var mfvSum = 0.0
        var volSum = 0.0
        for (bar in slice) {
            val hl = bar.high - bar.low
            val vol = max(bar.volume, 1e-6)
            val mfm = if (hl > 1e-9) ((bar.close - bar.low) - (bar.high - bar.close)) / hl else 0.0
            mfvSum += mfm * vol
            volSum += vol
        }
        return if (volSum > 0.0) (mfvSum / volSum).coerceIn(-1.0, 1.0) else 0.0
    }

    private fun detectSupportResistance(bars: List<CandleBar>, price: Double): Pair<List<Double>, List<Double>> {
        val lows = mutableListOf<Double>()
        val highs = mutableListOf<Double>()
        for (i in 2 until bars.size - 2) {
            val l = bars[i].low
            if (l < bars[i - 1].low && l < bars[i - 2].low && l < bars[i + 1].low && l < bars[i + 2].low) {
                lows.add(l)
            }
            val h = bars[i].high
            if (h > bars[i - 1].high && h > bars[i - 2].high && h > bars[i + 1].high && h > bars[i + 2].high) {
                highs.add(h)
            }
        }
        val supports = lows.filter { it < price }.sortedDescending().take(2).ifEmpty {
            listOf(bars.takeLast(20).minOf { it.low })
        }
        val resistances = highs.filter { it > price }.sorted().take(2).ifEmpty {
            listOf(bars.takeLast(20).maxOf { it.high })
        }
        return supports to resistances
    }

    private fun detectCandlestickPattern(bars: List<CandleBar>): String {
        if (bars.size < 2) return "Neutral Bar"
        val prev = bars[bars.size - 2]
        val cur = bars.last()
        val body = abs(cur.close - cur.open)
        val range = (cur.high - cur.low).coerceAtLeast(1e-9)
        val upperWick = cur.high - max(cur.open, cur.close)
        val lowerWick = min(cur.open, cur.close) - cur.low

        return when {
            cur.close > cur.open && prev.close < prev.open && cur.close >= prev.open && cur.open <= prev.close ->
                "Bullish Engulfing"
            cur.close < cur.open && prev.close > prev.open && cur.open >= prev.close && cur.close <= prev.open ->
                "Bearish Engulfing"
            lowerWick > body * 2.0 && upperWick < body * 0.6 ->
                "Bullish Hammer / Pinbar"
            upperWick > body * 2.0 && lowerWick < body * 0.6 ->
                "Bearish Shooting Star"
            body < range * 0.15 ->
                "Indecision Doji"
            cur.close > cur.open && body > range * 0.65 ->
                "Strong Bullish Marubozu"
            cur.close < cur.open && body > range * 0.65 ->
                "Strong Bearish Impulse"
            else -> "Standard Price Action"
        }
    }

    private fun detectMarketStructure(bars: List<CandleBar>): String {
        if (bars.size < 16) return "Forming Range"
        val half = bars.size / 2
        val firstHigh = bars.subList(0, half).maxOf { it.high }
        val secondHigh = bars.subList(half, bars.size).maxOf { it.high }
        val firstLow = bars.subList(0, half).minOf { it.low }
        val secondLow = bars.subList(half, bars.size).minOf { it.low }

        return when {
            secondHigh > firstHigh && secondLow > firstLow -> "Bullish Structure (HH + HL / BOS)"
            secondHigh < firstHigh && secondLow < firstLow -> "Bearish Structure (LH + LL / BOS)"
            secondHigh > firstHigh && secondLow < firstLow -> "Expanding Liquidity Sweep Range"
            else -> "Consolidation / Equilibrium"
        }
    }

    private fun detectLiquidityZone(bars: List<CandleBar>, price: Double, atr: Double): String {
        val recentHigh = bars.takeLast(24).maxOf { it.high }
        val recentLow = bars.takeLast(24).minOf { it.low }
        return when {
            abs(price - recentHigh) <= atr * 0.9 -> "Testing Buy-Side Liquidity Pool (${formatPriceHint(recentHigh)})"
            abs(price - recentLow) <= atr * 0.9 -> "Testing Sell-Side Liquidity Sweep (${formatPriceHint(recentLow)})"
            else -> "Balanced Fair Value Mid-Zone"
        }
    }
}
