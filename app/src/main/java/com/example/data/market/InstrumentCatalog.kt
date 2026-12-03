package com.example.data.market

import com.example.model.InstrumentSpec
import com.example.model.MarketCategory

object InstrumentCatalog {
    val allInstruments: List<InstrumentSpec> = listOf(
        // Crypto (Binance primary + Coinbase WS / Kraken / Binance.US / Yahoo fallbacks)
        InstrumentSpec("BTCUSDT", "Bitcoin / Tether", MarketCategory.CRYPTO, 2, 0.01, binanceSymbol = "BTCUSDT", yahooSymbol = "BTC-USD", mt5Symbol = "BTCUSD", defaultSpreadPips = 120.0, coinbaseSymbol = "BTC-USD", krakenPair = "XBTUSD"),
        InstrumentSpec("ETHUSDT", "Ethereum / Tether", MarketCategory.CRYPTO, 2, 0.01, binanceSymbol = "ETHUSDT", yahooSymbol = "ETH-USD", mt5Symbol = "ETHUSD", defaultSpreadPips = 25.0, coinbaseSymbol = "ETH-USD", krakenPair = "ETHUSD"),
        InstrumentSpec("SOLUSDT", "Solana / Tether", MarketCategory.CRYPTO, 2, 0.01, binanceSymbol = "SOLUSDT", yahooSymbol = "SOL-USD", mt5Symbol = "SOLUSD", defaultSpreadPips = 5.0, coinbaseSymbol = "SOL-USD", krakenPair = "SOLUSD"),
        InstrumentSpec("BNBUSDT", "BNB / Tether", MarketCategory.CRYPTO, 2, 0.01, binanceSymbol = "BNBUSDT", yahooSymbol = "BNB-USD", mt5Symbol = "BNBUSD", defaultSpreadPips = 15.0),
        InstrumentSpec("XRPUSDT", "XRP / Tether", MarketCategory.CRYPTO, 4, 0.0001, binanceSymbol = "XRPUSDT", yahooSymbol = "XRP-USD", mt5Symbol = "XRPUSD", defaultSpreadPips = 4.0, coinbaseSymbol = "XRP-USD", krakenPair = "XRPUSD"),
        InstrumentSpec("ADAUSDT", "Cardano / Tether", MarketCategory.CRYPTO, 4, 0.0001, binanceSymbol = "ADAUSDT", yahooSymbol = "ADA-USD", mt5Symbol = "ADAUSD", defaultSpreadPips = 4.0, coinbaseSymbol = "ADA-USD", krakenPair = "ADAUSD"),
        InstrumentSpec("AVAXUSDT", "Avalanche / Tether", MarketCategory.CRYPTO, 2, 0.01, binanceSymbol = "AVAXUSDT", yahooSymbol = "AVAX-USD", mt5Symbol = "AVAXUSD", defaultSpreadPips = 3.0, coinbaseSymbol = "AVAX-USD", krakenPair = "AVAXUSD"),

        // Metals (MT5 Institutional Spot Gold/Silver instead of COMEX Futures)
        InstrumentSpec("XAUUSD", "Gold / US Dollar", MarketCategory.METALS, 2, 0.01, binanceSymbol = null, yahooSymbol = "XAUUSD=X", mt5Symbol = "XAUUSD", defaultSpreadPips = 20.0, coinbaseSymbol = "PAXG-USD", krakenPair = "PAXGUSD", spotPair = "XAU/USD", yahooFallbackSymbol = "GC=F"),
        InstrumentSpec("XAGUSD", "Silver / US Dollar", MarketCategory.METALS, 3, 0.001, binanceSymbol = null, yahooSymbol = "XAGUSD=X", mt5Symbol = "XAGUSD", defaultSpreadPips = 18.0, spotPair = "XAG/USD", yahooFallbackSymbol = "SI=F"),

        // Forex (MT5 Major Pairs with Spot FX BBO primary + Yahoo fallback)
        InstrumentSpec("EURUSD", "Euro / US Dollar", MarketCategory.FOREX, 5, 0.0001, yahooSymbol = "EURUSD=X", mt5Symbol = "EURUSD", defaultSpreadPips = 0.8, spotPair = "EUR/USD"),
        InstrumentSpec("GBPUSD", "British Pound / USD", MarketCategory.FOREX, 5, 0.0001, yahooSymbol = "GBPUSD=X", mt5Symbol = "GBPUSD", defaultSpreadPips = 1.1, spotPair = "GBP/USD"),
        InstrumentSpec("USDJPY", "US Dollar / Yen", MarketCategory.FOREX, 3, 0.01, yahooSymbol = "USDJPY=X", mt5Symbol = "USDJPY", defaultSpreadPips = 1.0, spotPair = "USD/JPY"),
        InstrumentSpec("AUDUSD", "Australian Dollar / USD", MarketCategory.FOREX, 5, 0.0001, yahooSymbol = "AUDUSD=X", mt5Symbol = "AUDUSD", defaultSpreadPips = 1.2, spotPair = "AUD/USD"),
        InstrumentSpec("USDCAD", "US Dollar / Canadian Dollar", MarketCategory.FOREX, 5, 0.0001, yahooSymbol = "USDCAD=X", mt5Symbol = "USDCAD", defaultSpreadPips = 1.3, spotPair = "USD/CAD"),
        InstrumentSpec("USDCHF", "US Dollar / Swiss Franc", MarketCategory.FOREX, 5, 0.0001, yahooSymbol = "USDCHF=X", mt5Symbol = "USDCHF", defaultSpreadPips = 1.4, spotPair = "USD/CHF"),

        // Stocks
        InstrumentSpec("TSLA", "Tesla Inc.", MarketCategory.STOCKS, 2, 0.01, yahooSymbol = "TSLA", mt5Symbol = "TSLA", defaultSpreadPips = 4.0),
        InstrumentSpec("NVDA", "NVIDIA Corp.", MarketCategory.STOCKS, 2, 0.01, yahooSymbol = "NVDA", mt5Symbol = "NVDA", defaultSpreadPips = 3.0),
        InstrumentSpec("AAPL", "Apple Inc.", MarketCategory.STOCKS, 2, 0.01, yahooSymbol = "AAPL", mt5Symbol = "AAPL", defaultSpreadPips = 2.0),
        InstrumentSpec("MSFT", "Microsoft Corp.", MarketCategory.STOCKS, 2, 0.01, yahooSymbol = "MSFT", mt5Symbol = "MSFT", defaultSpreadPips = 3.0),

        // Indices
        InstrumentSpec("NAS100", "NASDAQ 100 Index", MarketCategory.INDICES, 2, 0.01, yahooSymbol = "^NDX", mt5Symbol = "NAS100", defaultSpreadPips = 120.0),
        InstrumentSpec("SPX500", "S&P 500 Index", MarketCategory.INDICES, 2, 0.01, yahooSymbol = "^GSPC", mt5Symbol = "SPX500", defaultSpreadPips = 50.0),
        InstrumentSpec("US30", "Dow Jones 30", MarketCategory.INDICES, 2, 0.01, yahooSymbol = "^DJI", mt5Symbol = "US30", defaultSpreadPips = 200.0)
    )

    val bySymbol: Map<String, InstrumentSpec> = allInstruments.associateBy { it.symbol }

    fun find(symbol: String): InstrumentSpec =
        bySymbol[symbol.uppercase()] ?: allInstruments.first()
}
