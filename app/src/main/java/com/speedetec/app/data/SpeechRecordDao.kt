package com.speedetec.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "speech_records")
data class SpeechRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val scene: String,
    val audioPath: String,
    val durationMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface SpeechRecordDao {
    @Query("SELECT * FROM speech_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SpeechRecordEntity>>

    @Insert
    suspend fun insert(record: SpeechRecordEntity): Long

    @Query("DELETE FROM speech_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}
