package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TtsClipDao {
    @Query("SELECT * FROM tts_clips ORDER BY createdAt DESC")
    fun getAllClips(): Flow<List<TtsClipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: TtsClipEntity): Long

    @Query("DELETE FROM tts_clips WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM tts_clips WHERE id = :id LIMIT 1")
    suspend fun getClipById(id: Long): TtsClipEntity?
}
