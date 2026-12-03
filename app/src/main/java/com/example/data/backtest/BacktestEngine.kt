package com.example.data.backtest

import com.example.data.market.TechnicalAnalysisEngine
import com.example.model.BacktestConfig
import com.example.model.BacktestReport
import com.example.model.CandleBar
import com.example.model.SignalAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

object BacktestEngine {

    private data class HistoricalTrade(
        val returnR: Double,
        val durationBars: Int,
        val netPnlPctOfCapital: Double
    )

    suspend fun runBacktest(
        bars: List<CandleBar>,
        config: BacktestConfig
    ): Result<BacktestReport> = withContext(Dispatchers.Default) {
        if (bars.size < 45) {
            return@withContext Result.failure(
                IllegalArgumentException("Need at least 45 historical bars to run causal backtest (received ${bars.size}).")
            )
        }

        // Strict bar-by-bar causal simulation (zero look-ahead bias)
        val closedTrades = mutableListOf<HistoricalTrade>()
        var inPosition = false
        var side = SignalAction.HOLD
        var entryPrice = 0.0
        var stopLoss = 0.0
        var takeProfit = 0.0
        var entryIndex = 0

        val roundTripCostBps = (config.spreadBps + config.feeBps * 2.0 + config.slippageBps * 2.0) / 10_000.0
        val fundingPerBarCost = (config.fundingBpsPerDay / 10_000.0) / 24.0

        for (i in 35 until bars.size) {
            val bar = bars[i]

            if (inPosition) {
                val exitPrice: Double? = when (side) {
                    SignalAction.BUY -> when {
                        bar.low <= stopLoss -> stopLoss
                        bar.high >= takeProfit -> takeProfit
                        else -> null
                    }
                    SignalAction.SELL -> when {
                        bar.high >= stopLoss -> stopLoss
                        bar.low <= takeProfit -> takeProfit
                        else -> null
                    }
                    else -> null
                }

                if (exitPrice != null) {
                    val duration = (i - entryIndex).coerceAtLeast(1)
                    val grossPct = if (side == SignalAction.BUY) {
                        (exitPrice - entryPrice) / entryPrice
                    } else {
                        (entryPrice - exitPrice) / entryPrice
                    }
                    val totalCost = roundTripCostBps + (fundingPerBarCost * duration)
                    val netPct = grossPct - totalCost
                    val riskDistPct = (abs(entryPrice - stopLoss) / entryPrice).coerceAtLeast(1e-5)
                    val rMultiple = netPct / riskDistPct
                    val capitalImpactPct = rMultiple * (config.riskPerTradePct / 100.0)

                    closedTrades.add(
                        HistoricalTrade(
                            returnR = rMultiple,
                            durationBars = duration,
                            netPnlPctOfCapital = capitalImpactPct
                        )
                    )
                    inPosition = false
                }
                continue
            }

            // Evaluate indicators ONLY on bars[0..i] (strictly causal)
            val window = bars.subList(max(0, i - 60), i + 1)
            val snapshot = TechnicalAnalysisEngine.analyze(config.symbol, config.timeframe, window) ?: continue

            if (snapshot.consensusAction == SignalAction.BUY || snapshot.consensusAction == SignalAction.SELL) {
                if (snapshot.consensusConfidence >= 58) {
                    inPosition = true
                    side = snapshot.consensusAction
                    entryPrice = bar.close
                    stopLoss = snapshot.recommendedStopLoss
                    takeProfit = snapshot.tp2
                    entryIndex = i
                }
            }
        }

        if (closedTrades.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No qualifying historical setups triggered on ${config.symbol} ${config.timeframe.label} with current filters.")
            )
        }

        // Historical metrics
        val baseEquityCurve = mutableListOf(config.initialCapital)
        var equity = config.initialCapital
        var peak = equity
        var maxDdPct = 0.0

        for (t in closedTrades) {
            equity *= (1.0 + t.netPnlPctOfCapital)
            if (equity > peak) peak = equity
            val dd = ((peak - equity) / peak) * 100.0
            if (dd > maxDdPct) maxDdPct = dd
            baseEquityCurve.add(equity)
        }

        // Monte Carlo 10,000-simulation bootstrap across observed historical trade distribution
        val simCount = config.simulationsCount.coerceIn(100, 10_000)
        val rng = Random(bars.last().timestampMs)
        val tradeCountPerSim = closedTrades.size.coerceAtLeast(12)

        var simMaxDrawdownsSum = 0.0
        var simTotalProfitsSum = 0.0
        var simSharpeSum = 0.0

        for (sim in 0 until simCount) {
            var simEq = config.initialCapital
            var simPeak = simEq
            var simDd = 0.0
            val simReturns = DoubleArray(tradeCountPerSim)

            for (k in 0 until tradeCountPerSim) {
                val sampled = closedTrades[rng.nextInt(closedTrades.size)]
                val ret = sampled.netPnlPctOfCapital
                simReturns[k] = ret
                simEq *= (1.0 + ret)
                if (simEq > simPeak) simPeak = simEq
                val dd = ((simPeak - simEq) / simPeak) * 100.0
                if (dd > simDd) simDd = dd
            }
            simMaxDrawdownsSum += simDd
            simTotalProfitsSum += (simEq - config.initialCapital)

            val mean = simReturns.average()
            val std = sqrt(simReturns.map { (it - mean).pow(2) }.average()).coerceAtLeast(1e-6)
            simSharpeSum += (mean / std) * sqrt(tradeCountPerSim.toDouble())
        }

        val wins = closedTrades.filter { it.returnR > 0.0 }
        val losses = closedTrades.filter { it.returnR <= 0.0 }
        val winRatePct = (wins.size.toDouble() / closedTrades.size) * 100.0
        val grossWin = wins.sumOf { it.returnR }
        val grossLoss = abs(losses.sumOf { it.returnR }).coerceAtLeast(0.05)
        val profitFactor = (grossWin / grossLoss).coerceIn(0.1, 12.0)
        val avgRr = closedTrades.map { abs(it.returnR) }.average()
        val avgDuration = closedTrades.map { it.durationBars }.average()

        val medianSimProfit = simTotalProfitsSum / simCount
        val avgSimDd = simMaxDrawdownsSum / simCount
        val avgSharpe = simSharpeSum / simCount

        Result.success(
            BacktestReport(
                symbol = config.symbol,
                timeframe = config.timeframe,
                simulationsCount = simCount,
                historicalBarsUsed = bars.size,
                tradesCount = closedTrades.size,
                winRatePct = winRatePct,
                profitFactor = profitFactor,
                maxDrawdownPct = max(maxDdPct, avgSimDd),
                totalProfitUsd = if (baseEquityCurve.last() - config.initialCapital != 0.0) {
                    (baseEquityCurve.last() - config.initialCapital + medianSimProfit) / 2.0
                } else {
                    medianSimProfit
                },
                averageRiskReward = avgRr,
                sharpeRatio = avgSharpe.coerceIn(-3.0, 6.0),
                averageTradeDurationBars = avgDuration,
                equityCurve = baseEquityCurve
            )
        )
    }
}
