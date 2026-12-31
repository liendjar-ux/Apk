package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class RemoteTtsResult {
    data class Success(val file: File, val mimeType: String, val sizeBytes: Long) : RemoteTtsResult()
    data class Error(val message: String) : RemoteTtsResult()
}

data class ConnectionTestResult(
    val isReachable: Boolean,
    val statusCode: Int?,
    val latencyMs: Long,
    val message: String
)

sealed class ServerVoicesResult {
    data class Success(val voices: List<String>, val endpoint: String) : ServerVoicesResult()
    data class Error(val message: String) : ServerVoicesResult()
}

class TtsRepository(
    context: Context,
    private val dao: TtsClipDao
) {
    private val appContext = context.applicationContext

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val allClips: Flow<List<TtsClipEntity>> = dao.getAllClips()

    val exportDir: File
        get() = File(appContext.filesDir, "tts_exports").apply {
            if (!exists()) mkdirs()
        }

    fun createOutputFile(extension: String): File {
        val safeExt = extension.trimStart('.').lowercase().ifEmpty { "wav" }
        val fileName = "voicestudio_${System.currentTimeMillis()}.$safeExt"
        return File(exportDir, fileName)
    }

    suspend fun insertClip(clip: TtsClipEntity): Long = dao.insertClip(clip)

    suspend fun deleteClip(clip: TtsClipEntity) {
        withContext(Dispatchers.IO) {
            val file = File(clip.filePath)
            if (file.exists()) {
                file.delete()
            }
            dao.deleteById(clip.id)
        }
    }

    suspend fun getTotalDiskUsageBytes(): Long = withContext(Dispatchers.IO) {
        exportDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    suspend fun synthesizeViaServer(
        config: ServerConfig,
        text: String,
        speed: Float,
        pitch: Float
    ): RemoteTtsResult = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext RemoteTtsResult.Error(
                "URL server belum diisi. Atur di tab Server terlebih dahulu."
            )
        }

        val json = when (config.payloadFormat) {
            PayloadFormat.OPENAI -> JSONObject().apply {
                put("model", config.modelName.ifBlank { "tts-1" })
                put("input", text)
                put("voice", config.voiceName.ifBlank { "alloy" })
                put("response_format", config.responseFormat.ifBlank { "wav" })
                put("speed", speed.toDouble())
            }
            PayloadFormat.SIMPLE -> JSONObject().apply {
                put("text", text)
                put("voice", config.voiceName.ifBlank { "default" })
                put("speed", speed.toDouble())
                put("pitch", pitch.toDouble())
                put("format", config.responseFormat.ifBlank { "wav" })
                if (config.referenceAudioUrl.isNotBlank()) {
                    put("ref_audio_url", config.referenceAudioUrl.trim())
                }
            }
        }

        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val requestBuilder = Request.Builder()
            .url(config.fullUrl)
            .post(body)

        if (config.apiKey.isNotBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val errText = response.body?.string()?.take(180).orEmpty()
                    return@withContext RemoteTtsResult.Error(
                        "Server menolak (HTTP ${response.code})${if (errText.isNotBlank()) ": $errText" else ""}"
                    )
                }

                val responseBody = response.body
                    ?: return@withContext RemoteTtsResult.Error("Respons server kosong.")

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val extension = when {
                    contentType.contains("mpeg") || contentType.contains("mp3") -> "mp3"
                    contentType.contains("ogg") -> "ogg"
                    contentType.contains("flac") -> "flac"
                    else -> config.responseFormat.lowercase().ifBlank { "wav" }
                }
                val mimeType = when (extension) {
                    "mp3" -> "audio/mpeg"
                    "ogg" -> "audio/ogg"
                    "flac" -> "audio/flac"
                    else -> "audio/wav"
                }

                val outFile = createOutputFile(extension)
                responseBody.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                if (outFile.length() == 0L) {
                    outFile.delete()
                    return@withContext RemoteTtsResult.Error("File audio dari server berukuran 0 byte.")
                }

                RemoteTtsResult.Success(outFile, mimeType, outFile.length())
            }
        } catch (e: IOException) {
            RemoteTtsResult.Error("Gagal terhubung ke server: ${e.localizedMessage ?: "cek URL & jaringan"}")
        } catch (e: IllegalArgumentException) {
            RemoteTtsResult.Error("Format URL server tidak valid.")
        }
    }

    suspend fun synthesizeVoiceClone(
        config: ServerConfig,
        text: String,
        sampleFile: File,
        sampleTranscript: String,
        speed: Float,
        pitch: Float
    ): RemoteTtsResult = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext RemoteTtsResult.Error(
                "URL server Voice Cloning belum diisi. Atur di tab Server terlebih dahulu."
            )
        }
        if (!sampleFile.exists() || sampleFile.length() == 0L) {
            return@withContext RemoteTtsResult.Error(
                "Sampel suara belum ada. Rekam atau pilih file audio terlebih dahulu."
            )
        }

        val sampleMime = when (sampleFile.extension.lowercase()) {
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "m4a" -> "audio/mp4"
            else -> "application/octet-stream"
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", text)
            .addFormDataPart("speed", speed.toString())
            .addFormDataPart("pitch", pitch.toString())
            .addFormDataPart("format", config.responseFormat.ifBlank { "wav" })
            .addFormDataPart(
                "ref_audio",
                sampleFile.name,
                sampleFile.asRequestBody(sampleMime.toMediaType())
            )
            .apply {
                if (sampleTranscript.isNotBlank()) {
                    addFormDataPart("ref_text", sampleTranscript.trim())
                }
            }
            .build()

        val requestBuilder = Request.Builder()
            .url(config.fullCloneUrl)
            .post(multipart)

        if (config.apiKey.isNotBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val errText = response.body?.string()?.take(180).orEmpty()
                    return@withContext RemoteTtsResult.Error(
                        "Server clone menolak (HTTP ${response.code})${if (errText.isNotBlank()) ": $errText" else ""}"
                    )
                }

                val responseBody = response.body
                    ?: return@withContext RemoteTtsResult.Error("Respons audio clone kosong.")

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val extension = when {
                    contentType.contains("mpeg") || contentType.contains("mp3") -> "mp3"
                    contentType.contains("ogg") -> "ogg"
                    contentType.contains("flac") -> "flac"
                    else -> config.responseFormat.lowercase().ifBlank { "wav" }
                }
                val mimeType = when (extension) {
                    "mp3" -> "audio/mpeg"
                    "ogg" -> "audio/ogg"
                    "flac" -> "audio/flac"
                    else -> "audio/wav"
                }

                val outFile = createOutputFile(extension)
                responseBody.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                if (outFile.length() == 0L) {
                    outFile.delete()
                    return@withContext RemoteTtsResult.Error("File audio clone berukuran 0 byte.")
                }

                RemoteTtsResult.Success(outFile, mimeType, outFile.length())
            }
        } catch (e: IOException) {
            RemoteTtsResult.Error("Gagal mengirim sampel clone: ${e.localizedMessage ?: "cek jaringan"}")
        } catch (e: IllegalArgumentException) {
            RemoteTtsResult.Error("Format URL endpoint clone tidak valid.")
        }
    }

    suspend fun testServerConnection(config: ServerConfig): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) {
                return@withContext ConnectionTestResult(
                    isReachable = false,
                    statusCode = null,
                    latencyMs = 0L,
                    message = "URL server harus diawali http:// atau https://"
                )
            }

            val start = System.currentTimeMillis()
            val targetUrl = config.baseUrl.trim().trimEnd('/')
            val requestBuilder = Request.Builder()
                .url(targetUrl)
                .get()

            if (config.apiKey.isNotBlank()) {
                requestBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            try {
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    val elapsed = System.currentTimeMillis() - start
                    // Even 404/405 on root means the HTTP server is alive and reachable
                    ConnectionTestResult(
                        isReachable = true,
                        statusCode = response.code,
                        latencyMs = elapsed,
                        message = "Terhubung (HTTP ${response.code}) dalam ${elapsed} ms"
                    )
                }
            } catch (e: IOException) {
                val elapsed = System.currentTimeMillis() - start
                ConnectionTestResult(
                    isReachable = false,
                    statusCode = null,
                    latencyMs = elapsed,
                    message = "Tidak dapat dijangkau: ${e.localizedMessage ?: "timeout / jaringan"}"
                )
            } catch (e: IllegalArgumentException) {
                ConnectionTestResult(
                    isReachable = false,
                    statusCode = null,
                    latencyMs = 0L,
                    message = "URL server tidak valid"
                )
            }
        }

    suspend fun fetchServerVoices(config: ServerConfig): ServerVoicesResult =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) {
                return@withContext ServerVoicesResult.Error(
                    "Isi URL server terlebih dahulu (diawali http:// atau https://)."
                )
            }

            val cleanBase = config.baseUrl.trim().trimEnd('/')
            val candidates = listOf("/v1/audio/voices", "/api/voices", "/voices")
            var lastError = "Server tidak mengembalikan daftar suara."

            for (path in candidates) {
                val url = "$cleanBase$path"
                val reqBuilder = Request.Builder().url(url).get()
                if (config.apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
                }
                try {
                    httpClient.newCall(reqBuilder.build()).execute().use { response ->
                        if (!response.isSuccessful) {
                            lastError = "Endpoint $path menjawab HTTP ${response.code}"
                            return@use
                        }
                        val bodyStr = response.body?.string().orEmpty().trim()
                        val parsed = parseVoicesJson(bodyStr)
                        if (parsed.isNotEmpty()) {
                            return@withContext ServerVoicesResult.Success(parsed, path)
                        } else {
                            lastError = "Daftar suara dari $path kosong."
                        }
                    }
                } catch (e: IOException) {
                    lastError = "Gagal menghubungi server: ${e.localizedMessage ?: "cek jaringan"}"
                } catch (e: IllegalArgumentException) {
                    return@withContext ServerVoicesResult.Error("Format URL server tidak valid.")
                }
            }

            ServerVoicesResult.Error(lastError)
        }

    private fun parseVoicesJson(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        runCatching {
            if (raw.startsWith("[")) {
                val arr = org.json.JSONArray(raw)
                extractVoicesFromArray(arr, result)
            } else {
                val obj = JSONObject(raw)
                val arrayKey = listOf("voices", "data", "speakers", "items")
                    .firstOrNull { obj.has(it) }
                if (arrayKey != null) {
                    val arr = obj.optJSONArray(arrayKey)
                    if (arr != null) extractVoicesFromArray(arr, result)
                }
            }
        }
        return result.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun extractVoicesFromArray(arr: org.json.JSONArray, out: MutableList<String>) {
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is String -> out.add(item)
                is JSONObject -> {
                    val id = item.optString("id").ifBlank {
                        item.optString("voice_id").ifBlank {
                            item.optString("name")
                        }
                    }
                    if (id.isNotBlank()) out.add(id)
                }
            }
        }
    }
}
