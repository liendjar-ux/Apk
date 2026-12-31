package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class GeminiVoiceOption(
    val id: String,
    val label: String,
    val characterDesc: String,
    val genderTag: String
)

data class GeminiLanguageOption(
    val code: String,
    val shortLabel: String,
    val displayLabel: String
)

enum class GeminiExpressionPreset(
    val label: String,
    val stylePrompt: String
) {
    NATURAL("Natural", ""),
    CERIA("Ceria", "Ucapkan dengan nada ceria, hangat, antusias, dan terdengar tersenyum."),
    BERBISIK("Berbisik", "Ucapkan sambil berbisik pelan, lembut, dan intim."),
    DRAMATIS("Dramatis", "Ucapkan secara dramatis dan sinematik dengan penekanan emosi yang kuat."),
    SEDIH("Sedih", "Ucapkan dengan nada sedih, pelan, penuh haru, dan emosional."),
    TEGAS("Tegas", "Ucapkan dengan nada tegas, berani, mantap, dan penuh keyakinan."),
    MARAH("Marah", "Ucapkan dengan nada kesal dan marah yang ekspresif, tapi tetap jelas."),
    BERITA("Berita", "Ucapkan seperti pembawa berita profesional: artikulasi jernih, ritme stabil, dan meyakinkan."),
    PODCAST("Podcast", "Ucapkan seperti host podcast santai yang ramah dan akrab."),
    DONGENG("Dongeng", "Ucapkan seperti pendongeng ekspresif dengan intonasi hidup dan jeda dramatis."),
    HYPE("Hype", "Ucapkan dengan energi tinggi, cepat, dan penuh semangat seperti komentator."),
    TENANG("Tenang", "Ucapkan sangat lambat, damai, dan menenangkan seperti panduan meditasi."),
    MISTERIUS("Misterius", "Ucapkan dengan nada rendah, pelan, dan suasana misterius menegangkan.")
}

data class GeminiExpressionTag(
    val label: String,
    val cue: String
)

sealed class GeminiTtsResult {
    data class Success(
        val file: File,
        val mimeType: String,
        val sizeBytes: Long
    ) : GeminiTtsResult()

    data class Error(val message: String) : GeminiTtsResult()
}

object GeminiTtsCatalog {
    const val MODEL_NAME = "gemini-3.1-flash-tts-preview"

    val voices: List<GeminiVoiceOption> = listOf(
        GeminiVoiceOption("Kore", "Kore", "Tegas & jernih", "Perempuan"),
        GeminiVoiceOption("Puck", "Puck", "Ceria & energik", "Laki-laki"),
        GeminiVoiceOption("Aoede", "Aoede", "Lembut & ekspresif", "Perempuan"),
        GeminiVoiceOption("Charon", "Charon", "Berat & narator", "Laki-laki"),
        GeminiVoiceOption("Fenrir", "Fenrir", "Kuat & bersemangat", "Laki-laki"),
        GeminiVoiceOption("Zephyr", "Zephyr", "Cerah & ramah", "Perempuan"),
        GeminiVoiceOption("Leda", "Leda", "Muda & lincah", "Perempuan"),
        GeminiVoiceOption("Orus", "Orus", "Mantap & berwibawa", "Laki-laki"),
        GeminiVoiceOption("Sulafat", "Sulafat", "Hangat & nyaman", "Perempuan"),
        GeminiVoiceOption("Achernar", "Achernar", "Halus & tenang", "Perempuan"),
        GeminiVoiceOption("Gacrux", "Gacrux", "Dewasa & matang", "Perempuan"),
        GeminiVoiceOption("Enceladus", "Enceladus", "Berbisik & intim", "Laki-laki"),
        GeminiVoiceOption("Callirrhoe", "Callirrhoe", "Santai & mengalir", "Perempuan"),
        GeminiVoiceOption("Algenib", "Algenib", "Serak & dramatis", "Laki-laki"),
        GeminiVoiceOption("Rasalgethi", "Rasalgethi", "Informatif & rapi", "Laki-laki"),
        GeminiVoiceOption("Vindemiatrix", "Vindemiatrix", "Puitis & lembut", "Perempuan"),
        GeminiVoiceOption("Sadachbia", "Sadachbia", "Dinamis & aktif", "Laki-laki"),
        GeminiVoiceOption("Schedar", "Schedar", "Seimbang & natural", "Laki-laki"),
        GeminiVoiceOption("Umbriel", "Umbriel", "Kalem & santai", "Laki-laki"),
        GeminiVoiceOption("Iapetus", "Iapetus", "Jelas & profesional", "Laki-laki")
    )

    val languages: List<GeminiLanguageOption> = listOf(
        GeminiLanguageOption("id-ID", "ID", "Bahasa Indonesia"),
        GeminiLanguageOption("en-US", "EN", "English (US)"),
        GeminiLanguageOption("ms-MY", "MS", "Bahasa Melayu"),
        GeminiLanguageOption("ja-JP", "JA", "日本語"),
        GeminiLanguageOption("ar-SA", "AR", "العربية"),
        GeminiLanguageOption("jv-ID", "JV", "Basa Jawa"),
        GeminiLanguageOption("su-ID", "SU", "Basa Sunda")
    )

    val expressionTags: List<GeminiExpressionTag> = listOf(
        GeminiExpressionTag("Tertawa", "[laughs]"),
        GeminiExpressionTag("Berbisik", "[whispers]"),
        GeminiExpressionTag("Hela napas", "[sighs]"),
        GeminiExpressionTag("Bersemangat", "[excited]"),
        GeminiExpressionTag("Sedih", "[sad]"),
        GeminiExpressionTag("Kaget", "[gasps]"),
        GeminiExpressionTag("Senyum", "[smiling]"),
        GeminiExpressionTag("Serius", "[serious]"),
        GeminiExpressionTag("Jeda", "[short pause]"),
        GeminiExpressionTag("Jeda lama", "[long pause]")
    )

    fun findVoice(id: String): GeminiVoiceOption =
        voices.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: voices.first()
}

class GeminiTtsService {
    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesize(
        scriptText: String,
        voiceName: String,
        languageCode: String,
        styleInstruction: String,
        createOutputFile: (String) -> File
    ): GeminiTtsResult = withContext(Dispatchers.IO) {
        val cleanText = scriptText.trim()
        if (cleanText.isEmpty()) {
            return@withContext GeminiTtsResult.Error("Masukkan naskah terlebih dahulu.")
        }

        val cleanStyle = styleInstruction.trim()
        val prompt = if (cleanStyle.isNotEmpty()) {
            "Bacakan naskah berikut persis sesuai teks tanpa menambah pengantar atau komentar. " +
                "Gaya dan ekspresi suara: $cleanStyle\n\n$cleanText"
        } else {
            cleanText
        }

        try {
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voiceName.ifBlank { "Kore" }),
                    languageCode = languageCode.ifBlank { "id-ID" }
                )
            }

            val model = Firebase.ai.generativeModel(
                modelName = GeminiTtsCatalog.MODEL_NAME,
                generationConfig = config
            )

            val response = withTimeout(TIMEOUT_MS) {
                model.generateContent(prompt)
            }

            val audioPart = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull()

            if (audioPart == null || audioPart.inlineData.isEmpty()) {
                val textFallback = response.text?.take(120).orEmpty()
                val reason = if (textFallback.isNotBlank()) {
                    "Model mengembalikan teks, bukan audio: $textFallback"
                } else {
                    "Model tidak mengembalikan data audio. Coba ubah teks atau gaya ekspresi."
                }
                return@withContext GeminiTtsResult.Error(reason)
            }

            val rawBytes = audioPart.inlineData
            val rawMime = audioPart.mimeType.lowercase()

            val (finalBytes, ext, mimeType) = normalizeAudioPayload(rawBytes, rawMime)
            val outputFile = createOutputFile(ext)
            FileOutputStream(outputFile).use { out ->
                out.write(finalBytes)
                out.flush()
            }

            if (!outputFile.exists() || outputFile.length() == 0L) {
                outputFile.delete()
                return@withContext GeminiTtsResult.Error("Gagal menulis file audio hasil sintesis.")
            }

            GeminiTtsResult.Success(
                file = outputFile,
                mimeType = mimeType,
                sizeBytes = outputFile.length()
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini TTS timed out", e)
            GeminiTtsResult.Error("Waktu sintesis habis (timeout). Periksa koneksi internet dan coba lagi.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS synthesis failed", e)
            val msg = e.localizedMessage ?: e.javaClass.simpleName
            val friendly = when {
                msg.contains("403", ignoreCase = true) || msg.contains("App Check", ignoreCase = true) ->
                    "Akses ditolak App Check (HTTP 403). Jalankan versi preview resmi atau pastikan token App Check terdaftar. Detail: $msg"
                msg.contains("Unable to resolve host", ignoreCase = true) ||
                    msg.contains("Failed to connect", ignoreCase = true) ->
                    "Tidak ada koneksi ke server AI. Periksa internet Anda."
                msg.contains("429", ignoreCase = true) || msg.contains("quota", ignoreCase = true) ->
                    "Batas permintaan sementara tercapai (HTTP 429). Tunggu sebentar lalu coba lagi."
                else -> "Sintesis AI gagal: $msg"
            }
            GeminiTtsResult.Error(friendly)
        }
    }

    private fun normalizeAudioPayload(bytes: ByteArray, mime: String): Triple<ByteArray, String, String> {
        val hasRiffHeader = bytes.size >= 4 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        if (hasRiffHeader) {
            return Triple(bytes, "wav", "audio/wav")
        }

        if (mime.contains("mpeg") || mime.contains("mp3")) {
            return Triple(bytes, "mp3", "audio/mpeg")
        }

        if (mime.contains("ogg")) {
            return Triple(bytes, "ogg", "audio/ogg")
        }

        if (mime.contains("flac")) {
            return Triple(bytes, "flac", "audio/flac")
        }

        // Gemini TTS returns raw signed 16-bit little-endian mono PCM (usually 24 kHz).
        val sampleRate = parseSampleRate(mime) ?: DEFAULT_SAMPLE_RATE_HZ
        val wavBytes = wrapPcmAsWav(bytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        return Triple(wavBytes, "wav", "audio/wav")
    }

    private fun parseSampleRate(mime: String): Int? {
        val match = Regex("rate\\s*=\\s*(\\d{4,6})").find(mime)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1.toShort()) // Linear PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return ByteArray(header.size + pcmData.size).apply {
            System.arraycopy(header, 0, this, 0, header.size)
            System.arraycopy(pcmData, 0, this, header.size, pcmData.size)
        }
    }

    companion object {
        private const val TAG = "GeminiTtsService"
        private const val TIMEOUT_MS = 60_000L
        private const val DEFAULT_SAMPLE_RATE_HZ = 24_000
    }
}
