package com.example.aurex.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_logs")
data class ChatLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sender: String, // "user" or "aurex"
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_items")
data class MemoryItem(
    @PrimaryKey val key: String,
    val value: String,
    val category: String = "general",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "workflows")
data class SavedWorkflow(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String,
    val stepsJson: String, // Moshi/JSON representation of List<ActionStep>
    val isActive: Boolean = true,
    val wakeWordTrigger: String? = null
)

@Dao
interface ChatLogDao {
    @Query("SELECT * FROM chat_logs ORDER BY timestamp ASC")
    fun getAllLogs(): Flow<List<ChatLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ChatLog)

    @Query("DELETE FROM chat_logs")
    suspend fun clearLogs()
}

@Dao
interface MemoryItemDao {
    @Query("SELECT * FROM memory_items")
    fun getAllMemory(): Flow<List<MemoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(item: MemoryItem)

    @Query("SELECT * FROM memory_items WHERE `key` = :key LIMIT 1")
    suspend fun getMemoryByKey(key: String): MemoryItem?

    @Query("DELETE FROM memory_items WHERE `key` = :key")
    suspend fun deleteMemoryByKey(key: String)
}

@Dao
interface WorkflowDao {
    @Query("SELECT * FROM workflows")
    fun getAllWorkflowsFlow(): Flow<List<SavedWorkflow>>

    @Query("SELECT * FROM workflows")
    suspend fun getAllWorkflows(): List<SavedWorkflow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflow(workflow: SavedWorkflow)

    @Query("DELETE FROM workflows WHERE id = :id")
    suspend fun deleteWorkflowById(id: Int)
}

@Database(
    entities = [ChatLog::class, MemoryItem::class, SavedWorkflow::class],
    version = 1,
    exportSchema = false
)
abstract class AurexDatabase : RoomDatabase() {
    abstract fun chatLogDao(): ChatLogDao
    abstract fun memoryItemDao(): MemoryItemDao
    abstract fun workflowDao(): WorkflowDao

    companion object {
        @Volatile
        private var INSTANCE: AurexDatabase? = null

        fun getDatabase(context: Context): AurexDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AurexDatabase::class.java,
                    "aurex_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
