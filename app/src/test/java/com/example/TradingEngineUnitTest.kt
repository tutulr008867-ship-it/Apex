package com.example

import com.example.data.backtest.BacktestEngine
import com.example.data.market.InstrumentCatalog
import com.example.data.market.MarketDataRepository
import com.example.data.market.TechnicalAnalysisEngine
import com.example.model.BacktestConfig
import com.example.model.CandleBar
import com.example.model.Timeframe
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class TradingEngineUnitTest {

    private fun buildTrendingBars(count: Int = 140): List<CandleBar> {
        val bars = mutableListOf<CandleBar>()
        var price = 65_000.0
        val baseTs = 1_700_000_000_000L
        for (i in 0 until count) {
            val wave = sin(i * 0.28) * 180.0 + 35.0
            val open = price
            val close = (price + wave).coerceAtLeast(1000.0)
            val high = maxOf(open, close) + 120.0
            val low = minOf(open, close) - 95.0
            bars.add(
                CandleBar(
                    timestampMs = baseTs + i * 900_000L,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 1200.0 + (i % 7) * 250.0
                )
            )
            price = close
        }
        return bars
    }

    @Test
    fun technicalAnalysis_computesAllIndicatorsAndConsensus() {
        val bars = buildTrendingBars(120)
        val snapshot = TechnicalAnalysisEngine.analyze("BTCUSDT", Timeframe.M15, bars)
        assertNotNull(snapshot)
        snapshot!!
        assertTrue(snapshot.rsi14 in 0.0..100.0)
        assertTrue(snapshot.atr14 > 0.0)
        assertTrue(snapshot.bbUpper > snapshot.bbLower)
        assertTrue(snapshot.consensusConfidence in 35..95)
        assertEquals(5, snapshot.fibLevels.size)
        assertTrue(snapshot.riskRewardRatio >= 1.2)
        assertEquals(26, snapshot.indicators.size)
        assertEquals((1..26).toList(), snapshot.indicators.map { it.index })
        assertTrue(snapshot.ema26Series.size == bars.size)
        assertTrue(snapshot.williamsR14 in -100.0..0.0)
        assertTrue(snapshot.mfi14 in 0.0..100.0)
        assertTrue(snapshot.stochRsi14 in 0.0..100.0)
        assertTrue(snapshot.cmf20 in -1.0..1.0)
        assertTrue(snapshot.keltnerUpper > snapshot.keltnerLower)
        assertTrue(snapshot.donchianUpper >= snapshot.donchianLower)
        assertTrue(snapshot.pivotR1 > snapshot.pivotP && snapshot.pivotP > snapshot.pivotS1)
    }

    @Test
    fun backtestEngine_runs10000SimulationsCausally() = runTest {
        val bars = buildTrendingBars(160)
        val config = BacktestConfig(
            symbol = "BTCUSDT",
            timeframe = Timeframe.M15,
            simulationsCount = 10_000
        )
        val result = BacktestEngine.runBacktest(bars, config)
        assertTrue(result.isSuccess)
        val report = result.getOrThrow()
        assertEquals(10_000, report.simulationsCount)
        assertTrue(report.tradesCount > 0)
        assertTrue(report.winRatePct in 0.0..100.0)
        assertTrue(report.equityCurve.size >= 2)
    }

    @Test
    fun instrumentCatalog_usesSpotGoldMatchingMetaTrader() {
        val xau = InstrumentCatalog.find("XAUUSD")
        assertEquals("XAU/USD", xau.spotPair)
        assertEquals("XAUUSD=X", xau.yahooSymbol)
        val btc = InstrumentCatalog.find("BTCUSDT")
        assertEquals("BTC-USD", btc.coinbaseSymbol)
        assertEquals("XBTUSD", btc.krakenPair)
    }
}
