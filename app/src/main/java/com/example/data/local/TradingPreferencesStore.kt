package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.OperatingMode
import com.example.model.RiskSettings
import com.example.model.TradingEnvironment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tradingDataStore by preferencesDataStore(name = "trading_command_prefs")

data class PersistedTradingState(
    val operatingMode: OperatingMode = OperatingMode.SIGNAL_ONLY,
    val environment: TradingEnvironment = TradingEnvironment.PAPER,
    val isEmergencyStopped: Boolean = false,
    val demoValidationPassed: Boolean = false,
    val paperBalanceUsd: Double = 25_000.0,
    val startingBalanceUsd: Double = 25_000.0,
    val watchlistSymbols: Set<String> = setOf("BTCUSDT", "XAUUSD", "TSLA", "EURUSD"),
    val pushAlertsEnabled: Boolean = true,
    val riskSettings: RiskSettings = RiskSettings()
)

class TradingPreferencesStore(private val context: Context) {
    val stateFlow: Flow<PersistedTradingState> = context.tradingDataStore.data.map { prefs ->
        val watchlistRaw = prefs[KEY_WATCHLIST] ?: "BTCUSDT,XAUUSD,TSLA,EURUSD"
        PersistedTradingState(
            operatingMode = runCatching {
                OperatingMode.valueOf(prefs[KEY_OPERATING_MODE] ?: OperatingMode.SIGNAL_ONLY.name)
            }.getOrDefault(OperatingMode.SIGNAL_ONLY),
            environment = runCatching {
                TradingEnvironment.valueOf(prefs[KEY_ENVIRONMENT] ?: TradingEnvironment.PAPER.name)
            }.getOrDefault(TradingEnvironment.PAPER),
            isEmergencyStopped = prefs[KEY_EMERGENCY_STOP] ?: false,
            demoValidationPassed = prefs[KEY_DEMO_PASSED] ?: false,
            paperBalanceUsd = prefs[KEY_PAPER_BALANCE] ?: 25_000.0,
            startingBalanceUsd = prefs[KEY_START_BALANCE] ?: 25_000.0,
            watchlistSymbols = watchlistRaw.split(",").filter { it.isNotBlank() }.toSet(),
            pushAlertsEnabled = prefs[KEY_PUSH_ALERTS] ?: true,
            riskSettings = RiskSettings(
                riskPerTradePct = prefs[KEY_RISK_PCT] ?: 1.0,
                maxDailyLossPct = prefs[KEY_MAX_DAILY_LOSS] ?: 5.0,
                maxDrawdownPct = prefs[KEY_MAX_DRAWDOWN] ?: 12.0,
                maxOpenPositions = prefs[KEY_MAX_OPEN] ?: 5,
                maxExposurePct = prefs[KEY_MAX_EXPOSURE] ?: 30.0,
                requireStopLoss = prefs[KEY_REQUIRE_SL] ?: true,
                trailingStopEnabled = prefs[KEY_TRAILING_SL] ?: true,
                staleDataThresholdSec = prefs[KEY_STALE_SEC] ?: 20
            )
        )
    }

    suspend fun setOperatingMode(mode: OperatingMode) {
        context.tradingDataStore.edit { it[KEY_OPERATING_MODE] = mode.name }
    }

    suspend fun setEnvironment(env: TradingEnvironment) {
        context.tradingDataStore.edit { it[KEY_ENVIRONMENT] = env.name }
    }

    suspend fun setEmergencyStopped(stopped: Boolean) {
        context.tradingDataStore.edit { it[KEY_EMERGENCY_STOP] = stopped }
    }

    suspend fun setDemoValidationPassed(passed: Boolean) {
        context.tradingDataStore.edit { it[KEY_DEMO_PASSED] = passed }
    }

    suspend fun updatePaperBalance(newBalance: Double) {
        context.tradingDataStore.edit { it[KEY_PAPER_BALANCE] = newBalance }
    }

    suspend fun updateRiskSettings(risk: RiskSettings) {
        context.tradingDataStore.edit {
            it[KEY_RISK_PCT] = risk.riskPerTradePct
            it[KEY_MAX_DAILY_LOSS] = risk.maxDailyLossPct
            it[KEY_MAX_DRAWDOWN] = risk.maxDrawdownPct
            it[KEY_MAX_OPEN] = risk.maxOpenPositions
            it[KEY_MAX_EXPOSURE] = risk.maxExposurePct
            it[KEY_REQUIRE_SL] = risk.requireStopLoss
            it[KEY_TRAILING_SL] = risk.trailingStopEnabled
            it[KEY_STALE_SEC] = risk.staleDataThresholdSec
        }
    }

    suspend fun toggleWatchlist(symbol: String) {
        context.tradingDataStore.edit { prefs ->
            val current = (prefs[KEY_WATCHLIST] ?: "BTCUSDT,XAUUSD,TSLA,EURUSD")
                .split(",").filter { it.isNotBlank() }.toMutableSet()
            if (!current.add(symbol)) current.remove(symbol)
            prefs[KEY_WATCHLIST] = current.joinToString(",")
        }
    }

    suspend fun setPushAlertsEnabled(enabled: Boolean) {
        context.tradingDataStore.edit { it[KEY_PUSH_ALERTS] = enabled }
    }

    companion object {
        private val KEY_OPERATING_MODE = stringPreferencesKey("operating_mode")
        private val KEY_ENVIRONMENT = stringPreferencesKey("environment")
        private val KEY_EMERGENCY_STOP = booleanPreferencesKey("emergency_stop")
        private val KEY_DEMO_PASSED = booleanPreferencesKey("demo_passed")
        private val KEY_PAPER_BALANCE = doublePreferencesKey("paper_balance")
        private val KEY_START_BALANCE = doublePreferencesKey("start_balance")
        private val KEY_WATCHLIST = stringPreferencesKey("watchlist")
        private val KEY_PUSH_ALERTS = booleanPreferencesKey("push_alerts")
        private val KEY_RISK_PCT = doublePreferencesKey("risk_pct")
        private val KEY_MAX_DAILY_LOSS = doublePreferencesKey("max_daily_loss")
        private val KEY_MAX_DRAWDOWN = doublePreferencesKey("max_drawdown")
        private val KEY_MAX_OPEN = intPreferencesKey("max_open")
        private val KEY_MAX_EXPOSURE = doublePreferencesKey("max_exposure")
        private val KEY_REQUIRE_SL = booleanPreferencesKey("require_sl")
        private val KEY_TRAILING_SL = booleanPreferencesKey("trailing_sl")
        private val KEY_STALE_SEC = intPreferencesKey("stale_sec")
    }
}
