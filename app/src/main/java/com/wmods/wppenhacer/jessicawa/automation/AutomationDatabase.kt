package com.wmods.wppenhacer.jessicawa.automation

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "jessicawa_scheduled_messages")
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetNumber: String,
    val targetLabel: String,
    val messageText: String,
    val mediaPath: String? = null,
    val scheduledAtMillis: Long,
    val status: String = STATUS_PENDING,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_SENT = "SENT"
        const val STATUS_CANCELLED = "CANCELLED"
        const val STATUS_FAILED = "FAILED"
    }
}

@Dao
interface ScheduledMessageDao {
    @Query("SELECT * FROM jessicawa_scheduled_messages ORDER BY scheduledAtMillis ASC")
    fun getAll(): List<ScheduledMessageEntity>

    @Query("SELECT * FROM jessicawa_scheduled_messages WHERE id = :id LIMIT 1")
    fun getById(id: Long): ScheduledMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(item: ScheduledMessageEntity): Long

    @Query("UPDATE jessicawa_scheduled_messages SET status = :status WHERE id = :id")
    fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM jessicawa_scheduled_messages WHERE id = :id")
    fun deleteById(id: Long)
}

@Database(
    entities = [ScheduledMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AutomationDatabase : RoomDatabase() {
    abstract fun scheduledMessageDao(): ScheduledMessageDao

    companion object {
        @Volatile
        private var instance: AutomationDatabase? = null

        fun getInstance(context: Context): AutomationDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AutomationDatabase::class.java,
                    "jessicawa_automation.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { instance = it }
            }
    }
}
