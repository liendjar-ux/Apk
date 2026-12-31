package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val defaultEngineMode: String = "AI",
    val defaultGeminiVoice: String = "Kore",
    val defaultLanguageCode: String = "id-ID",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScriptPresetDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val scriptText: String = "",
    val engineMode: String = "AI",
    val voiceId: String = "Kore",
    val languageCode: String = "id-ID",
    val expressionPreset: String = "NATURAL",
    val styleInstruction: String = "",
    val speechRate: Double = 1.0,
    val pitch: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClipMetadataDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val text: String = "",
    val engineType: String = "GEMINI_AI",
    val voiceLabel: String = "",
    val fileName: String = "",
    val mimeType: String = "audio/wav",
    val fileSizeBytes: Long = 0L,
    val speechRate: Double = 1.0,
    val pitch: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
