package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tts_clips")
data class TtsClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val text: String,
    val filePath: String,
    val fileName: String,
    val engineType: String, // "LOCAL" or "SERVER"
    val voiceLabel: String,
    val speechRate: Float,
    val pitch: Float,
    val mimeType: String,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)
