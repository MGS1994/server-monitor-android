package com.example.servermonitor.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(
    tableName = "metrics_history",
    primaryKeys = ["serverKey", "timestampMs"]
)
data class MetricsHistoryEntity(
    val serverKey: String,
    val timestampMs: Long,
    val cpuPercent: Float,
    val memoryPercent: Float,
    val diskPercent: Float,
    val networkInMbps: Float,
    val networkOutMbps: Float
)

@Dao
interface MetricsHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(samples: List<MetricsHistoryEntity>)

    @Query(
        "SELECT * FROM metrics_history WHERE serverKey = :serverKey AND timestampMs >= :sinceMs ORDER BY timestampMs ASC"
    )
    suspend fun getSamplesSince(serverKey: String, sinceMs: Long): List<MetricsHistoryEntity>

    @Query("DELETE FROM metrics_history WHERE timestampMs < :cutoffMs")
    suspend fun pruneOlderThan(cutoffMs: Long)
}

@Database(
    entities = [MetricsHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MetricsHistoryDatabase : RoomDatabase() {
    abstract fun metricsHistoryDao(): MetricsHistoryDao

    companion object {
        @Volatile
        private var instance: MetricsHistoryDatabase? = null

        fun getInstance(context: Context): MetricsHistoryDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MetricsHistoryDatabase::class.java,
                    "server_monitor_metrics.db"
                ).build().also { instance = it }
            }
        }
    }
}
