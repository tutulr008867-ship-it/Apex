package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TradingDao {
    @Query("SELECT * FROM trade_logs ORDER BY openedAtMs DESC")
    fun observeTradeLogs(): Flow<List<TradeLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTradeLog(trade: TradeLogEntity)

    @Query("SELECT * FROM signal_records ORDER BY createdAtMs DESC LIMIT 100")
    fun observeSignals(): Flow<List<SignalRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSignal(signal: SignalRecordEntity)

    @Query("SELECT * FROM notifications ORDER BY createdAtMs DESC LIMIT 100")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllNotificationsRead()

    @Query("SELECT * FROM backtest_records ORDER BY createdAtMs DESC LIMIT 20")
    fun observeBacktests(): Flow<List<BacktestRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBacktest(backtest: BacktestRecordEntity)
}
