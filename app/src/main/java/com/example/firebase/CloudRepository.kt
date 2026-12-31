package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Silakan masuk dengan Google terlebih dahulu.")
    }

    fun observePresets(): Flow<List<ScriptPresetDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/presets"
        emitAll(
            db.collection("users").document(uid).collection("presets")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScriptPresetDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudClips(): Flow<List<ClipMetadataDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/clips"
        emitAll(
            db.collection("users").document(uid).collection("clips")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ClipMetadataDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        defaultEngineMode: String = "AI",
        defaultGeminiVoice: String = "Kore",
        defaultLanguageCode: String = "id-ID"
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val existing = ref.get().await()
            val safeName = displayName.trim().ifBlank { "Kreator VoiceStudio" }.take(80)
            val safeMode = defaultEngineMode.takeIf { it in VALID_ENGINE_MODES } ?: "AI"
            val safeVoice = defaultGeminiVoice.trim().ifBlank { "Kore" }.take(50)
            val safeLang = defaultLanguageCode.trim().ifBlank { "id-ID" }.take(16)
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "defaultEngineMode" to safeMode,
                    "defaultGeminiVoice" to safeVoice,
                    "defaultLanguageCode" to safeLang,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePreset(
        title: String,
        scriptText: String,
        engineMode: String,
        voiceId: String,
        languageCode: String,
        expressionPreset: String,
        styleInstruction: String,
        speechRate: Float,
        pitch: Float
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            val cleanScript = scriptText.trim().take(5000)
            require(cleanTitle.isNotEmpty()) { "Judul preset tidak boleh kosong." }
            require(cleanScript.isNotEmpty()) { "Naskah preset tidak boleh kosong." }

            val docRef = db.collection("users").document(uid).collection("presets").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "scriptText" to cleanScript,
                "engineMode" to (engineMode.takeIf { it in VALID_ENGINE_MODES } ?: "AI"),
                "voiceId" to voiceId.trim().ifBlank { "Kore" }.take(100),
                "languageCode" to languageCode.trim().ifBlank { "id-ID" }.take(16),
                "expressionPreset" to expressionPreset.trim().ifBlank { "NATURAL" }.take(40),
                "styleInstruction" to styleInstruction.trim().take(500),
                "speechRate" to speechRate.toDouble().coerceIn(0.5, 2.0),
                "pitch" to pitch.toDouble().coerceIn(0.5, 1.8),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePreset(presetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets/$presetId"
        return try {
            val uid = requireUserId()
            require(presetId.isNotBlank()) { "ID preset tidak valid." }
            val docRef = db.collection("users").document(uid).collection("presets").document(presetId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveClipMetadata(
        text: String,
        engineType: String,
        voiceLabel: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
        speechRate: Float,
        pitch: Float
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/clips"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(5000)
            require(cleanText.isNotEmpty()) { "Teks klip tidak boleh kosong." }

            val docRef = db.collection("users").document(uid).collection("clips").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "text" to cleanText,
                "engineType" to (engineType.takeIf { it in VALID_CLIP_ENGINE_TYPES } ?: "GEMINI_AI"),
                "voiceLabel" to voiceLabel.trim().ifBlank { "default" }.take(140),
                "fileName" to fileName.trim().ifBlank { "audio.wav" }.take(160),
                "mimeType" to mimeType.trim().ifBlank { "audio/wav" }.take(60),
                "fileSizeBytes" to fileSizeBytes.coerceIn(0L, 200_000_000L),
                "speechRate" to speechRate.toDouble().coerceIn(0.5, 2.0),
                "pitch" to pitch.toDouble().coerceIn(0.5, 1.8),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteClipMetadata(clipId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/clips/$clipId"
        return try {
            val uid = requireUserId()
            require(clipId.isNotBlank()) { "ID klip tidak valid." }
            val docRef = db.collection("users").document(uid).collection("clips").document(clipId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private val VALID_ENGINE_MODES = setOf("AI", "LOCAL", "CLONE", "SERVER")
        private val VALID_CLIP_ENGINE_TYPES = setOf("GEMINI_AI", "LOCAL", "CLONE", "SERVER")
    }
}
