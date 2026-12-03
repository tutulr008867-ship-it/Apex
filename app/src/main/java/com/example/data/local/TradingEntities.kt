package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trade_logs")
data class TradeLogEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val side: String,
    val entryPrice: Double,
    val exitPrice: Double?,
    val units: Double,
    val stopLoss: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val takeProfit3: Double,
    val pnlUsd: Double,
    val feesUsd: Double,
    val status: String, // OPEN, CLOSED, REJECTED, HALTED
    val environment: String, // PAPER, LIVE
    val sourceAgent: String,
    val note: String,
    val openedAtMs: Long,
    val closedAtMs: Long?
)

@Entity(tableName = "signal_records")
data class SignalRecordEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val category: String,
    val timeframe: String,
    val action: String,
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
    val isAiVerified: Boolean,
    val riskAgentApproved: Boolean,
    val riskAgentNote: String,
    val createdAtMs: Long
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val message: String,
    val type: String, // SIGNAL, EXECUTION, RISK_VETO, SYSTEM
    val symbol: String?,
    val isRead: Boolean = false,
    val createdAtMs: Long
)

@Entity(tableName = "backtest_records")
data class BacktestRecordEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val timeframe: String,
    val simulationsCount: Int,
    val tradesCount: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val maxDrawdownPct: Double,
    val totalProfitUsd: Double,
    val averageRiskReward: Double,
    val sharpeRatio: Double,
    val createdAtMs: Long
)
