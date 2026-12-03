package com.example.data.market

import com.example.model.CandleBar
import com.example.model.SignalAction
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
        val highs = bars.map { it.high }
        val lows = bars.map { it.low }
        val volumes = bars.map { it.volume }
        val currentPrice = closes.last()

        val ema9Series = emaSeries(closes, 9)
        val ema21Series = emaSeries(closes, 21)
        val ema50Series = emaSeries(closes, 50)
        val ema200Series = emaSeries(closes, min(200, closes.size))

        val sma20 = closes.takeLast(20).average()
        val sma50 = closes.takeLast(min(50, closes.size)).average()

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

        // Stochastic (14, 3, 3)
        val (stochK, stochD) = computeStochastic(bars, 14)

        // ADX(14)
        val adx14 = computeAdx(bars, 14)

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

        // Transparent weighted scoring
        var bullPoints = 0
        var bearPoints = 0
        val reasons = mutableListOf<String>()

        val ema9 = ema9Series.last()
        val ema21 = ema21Series.last()
        val ema50 = ema50Series.last()
        val ema200 = ema200Series.last()

        if (ema9 > ema21) {
            bullPoints += 18
            reasons.add("EMA9 > EMA21")
        } else {
            bearPoints += 18
            reasons.add("EMA9 < EMA21")
        }

        if (currentPrice > ema50) bullPoints += 12 else bearPoints += 12
        if (currentPrice > ema200) bullPoints += 10 else bearPoints += 10
        if (currentPrice > vwap) bullPoints += 8 else bearPoints += 8

        when {
            rsi14 in 52.0..72.0 -> {
                bullPoints += 14
                reasons.add("RSI ${"%.1f".format(rsi14)} bullish momentum")
            }
            rsi14 < 32.0 -> {
                bullPoints += 12
                reasons.add("RSI oversold (${"%.1f".format(rsi14)})")
            }
            rsi14 in 28.0..48.0 -> {
                bearPoints += 14
                reasons.add("RSI ${"%.1f".format(rsi14)} bearish pressure")
            }
            rsi14 > 74.0 -> {
                bearPoints += 12
                reasons.add("RSI overbought (${"%.1f".format(rsi14)})")
            }
        }

        if (macdLine > macdSignal && macdHistogram > 0) {
            bullPoints += 16
            reasons.add("MACD bullish crossover")
        } else if (macdLine < macdSignal && macdHistogram < 0) {
            bearPoints += 16
            reasons.add("MACD bearish crossover")
        }

        if (stochK > stochD && stochK < 80.0) bullPoints += 8
        else if (stochK < stochD && stochK > 20.0) bearPoints += 8

        if (volRatio >= 1.25) {
            if (closes.last() >= bars.last().open) bullPoints += 10 else bearPoints += 10
        }

        if (structure.contains("Bullish")) bullPoints += 8
        else if (structure.contains("Bearish")) bearPoints += 8

        val totalScore = (bullPoints + bearPoints).coerceAtLeast(1)
        val netDiff = abs(bullPoints - bearPoints)
        val rawConfidence = ((max(bullPoints, bearPoints).toDouble() / totalScore) * 100.0)
            .toInt()
            .coerceIn(35, 95)

        val consensusAction = when {
            adx14 < 14.0 && netDiff < 14 -> SignalAction.NO_TRADE
            netDiff < 10 -> SignalAction.HOLD
            bullPoints > bearPoints && rawConfidence >= 58 -> SignalAction.BUY
            bearPoints > bullPoints && rawConfidence >= 58 -> SignalAction.SELL
            else -> SignalAction.HOLD
        }

        val trendDirection = when {
            bullPoints >= bearPoints + 15 -> "Bullish"
            bearPoints >= bullPoints + 15 -> "Bearish"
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
            ema50Series = ema50Series,
            ema200 = ema200,
            sma20 = sma20,
            sma50 = sma50,
            bbUpper = bbUpper,
            bbMiddle = bbMiddle,
            bbLower = bbLower,
            vwap = vwap,
            atr14 = atr14,
            stochK = stochK,
            stochD = stochD,
            adx14 = adx14,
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

    private fun computeAdx(bars: List<CandleBar>, period: Int): Double {
        if (bars.size < period + 2) return 20.0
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
        return ((abs(pdi - mdi) / sum) * 100.0).coerceIn(5.0, 75.0)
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
