package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.MultiSpeakerVoiceConfig
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeakerVoiceConfig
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

data class SpeakerConfig(
    val id: String,
    val name: String,
    val voiceId: String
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

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeMultiSpeaker(
        scriptText: String,
        speakers: List<SpeakerConfig>,
        languageCode: String,
        styleInstruction: String,
        createOutputFile: (String) -> File
    ): GeminiTtsResult = withContext(Dispatchers.IO) {
        val cleanText = scriptText.trim()
        if (cleanText.isEmpty()) {
            return@withContext GeminiTtsResult.Error("Masukkan dialog terlebih dahulu.")
        }

        val validSpeakers = speakers
            .map { it.copy(name = it.name.trim()) }
            .filter { it.name.isNotEmpty() }
            .distinctBy { it.name.lowercase() }

        if (validSpeakers.size < 2) {
            val fallbackVoice = validSpeakers.firstOrNull()?.voiceId ?: "Kore"
            return@withContext synthesize(
                scriptText = cleanText,
                voiceName = fallbackVoice,
                languageCode = languageCode,
                styleInstruction = styleInstruction,
                createOutputFile = createOutputFile
            )
        }

        val cleanStyle = styleInstruction.trim()
        val lang = languageCode.ifBlank { "id-ID" }

        try {
            if (validSpeakers.size == 2) {
                val prompt = buildMultiSpeakerPrompt(cleanText, validSpeakers, cleanStyle)
                val (bytes, mime) = generateNativeMultiSpeakerAudio(prompt, validSpeakers, lang)
                return@withContext writeAudioResult(bytes, mime, createOutputFile)
            }

            // 3+ speakers: Gemini native multi-speaker API enforces strictly 2 speakers,
            // so parse dialogue turns and stitch raw 24kHz 16-bit mono PCM chunks cleanly.
            val turns = parseDialogueTurns(cleanText, validSpeakers)
            if (turns.isEmpty()) {
                val example = validSpeakers.take(2).joinToString("\n") { "${it.name}: Halo!" }
                return@withContext GeminiTtsResult.Error(
                    "Gunakan format dialog \"Nama: teks\" agar setiap pembicara dikenali.\nContoh:\n$example"
                )
            }

            val uniqueTurnSpeakers = turns.map { it.first.name.lowercase() }.toSet()
            if (uniqueTurnSpeakers.size == 2) {
                val activeTwo = validSpeakers.filter { it.name.lowercase() in uniqueTurnSpeakers }
                if (activeTwo.size == 2) {
                    val prompt = buildMultiSpeakerPrompt(cleanText, activeTwo, cleanStyle)
                    val (bytes, mime) = generateNativeMultiSpeakerAudio(prompt, activeTwo, lang)
                    return@withContext writeAudioResult(bytes, mime, createOutputFile)
                }
            }

            val pcmChunks = mutableListOf<ByteArray>()
            var resolvedSampleRate = DEFAULT_SAMPLE_RATE_HZ

            for ((speaker, lineText) in turns) {
                val linePrompt = if (cleanStyle.isNotEmpty()) {
                    "Bacakan kalimat berikut persis sesuai teks tanpa menambah pengantar atau komentar. " +
                        "Gaya dan ekspresi suara: $cleanStyle\n\n$lineText"
                } else {
                    lineText
                }
                val (rawBytes, rawMime) = generateSingleSpeakerAudio(linePrompt, speaker.voiceId, lang)
                val (pcm, rate) = extractPcm16Mono(rawBytes, rawMime)
                if (rate != null) resolvedSampleRate = rate
                if (pcm.isNotEmpty()) {
                    pcmChunks.add(pcm)
                }
            }

            if (pcmChunks.isEmpty()) {
                return@withContext GeminiTtsResult.Error("Model tidak menghasilkan audio dari dialog tersebut.")
            }

            val pauseBytes = createSilencePcm16Mono(resolvedSampleRate, TURN_PAUSE_MS)
            val totalPcmSize = pcmChunks.sumOf { it.size } + pauseBytes.size * (pcmChunks.size - 1)
            val combinedPcm = ByteArray(totalPcmSize)
            var offset = 0
            pcmChunks.forEachIndexed { index, chunk ->
                System.arraycopy(chunk, 0, combinedPcm, offset, chunk.size)
                offset += chunk.size
                if (index < pcmChunks.lastIndex) {
                    System.arraycopy(pauseBytes, 0, combinedPcm, offset, pauseBytes.size)
                    offset += pauseBytes.size
                }
            }

            val wavBytes = wrapPcmAsWav(combinedPcm, sampleRate = resolvedSampleRate, channels = 1, bitsPerSample = 16)
            val outputFile = createOutputFile("wav")
            FileOutputStream(outputFile).use { out ->
                out.write(wavBytes)
                out.flush()
            }
            if (!outputFile.exists() || outputFile.length() == 0L) {
                outputFile.delete()
                return@withContext GeminiTtsResult.Error("Gagal menulis file WAV gabungan dialog.")
            }
            GeminiTtsResult.Success(
                file = outputFile,
                mimeType = "audio/wav",
                sizeBytes = outputFile.length()
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini multi-speaker TTS timed out", e)
            GeminiTtsResult.Error("Waktu sintesis dialog habis (timeout). Periksa koneksi dan coba lagi.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini multi-speaker TTS failed", e)
            GeminiTtsResult.Error(mapFriendlyError(e))
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private suspend fun generateSingleSpeakerAudio(
        prompt: String,
        voiceName: String,
        languageCode: String
    ): Pair<ByteArray, String> {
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
                "Model tidak mengembalikan data audio."
            }
            throw IllegalStateException(reason)
        }
        return audioPart.inlineData to audioPart.mimeType.lowercase()
    }

    @OptIn(PublicPreviewAPI::class)
    private suspend fun generateNativeMultiSpeakerAudio(
        prompt: String,
        speakers: List<SpeakerConfig>,
        languageCode: String
    ): Pair<ByteArray, String> {
        val speakerConfigs = speakers.map { speaker ->
            SpeakerVoiceConfig(
                speaker = speaker.name,
                voice = Voice(speaker.voiceId.ifBlank { "Kore" })
            )
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(
                multiSpeakerVoiceConfig = MultiSpeakerVoiceConfig(speakerConfigs),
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
                "Model tidak mengembalikan audio dialog. Pastikan nama pembicara di naskah cocok."
            }
            throw IllegalStateException(reason)
        }
        return audioPart.inlineData to audioPart.mimeType.lowercase()
    }

    private fun buildMultiSpeakerPrompt(
        scriptText: String,
        speakers: List<SpeakerConfig>,
        styleInstruction: String
    ): String {
        val namesList = speakers.joinToString(", ") { it.name }
        return if (styleInstruction.isNotEmpty()) {
            "Bacakan percakapan antara $namesList persis sesuai teks tanpa menambah pengantar atau komentar. " +
                "Gaya dan ekspresi: $styleInstruction\n\n$scriptText"
        } else {
            "Bacakan percakapan antara $namesList berikut ini:\n\n$scriptText"
        }
    }

    private fun parseDialogueTurns(
        scriptText: String,
        speakers: List<SpeakerConfig>
    ): List<Pair<SpeakerConfig, String>> {
        val speakerByLower = speakers.associateBy { it.name.lowercase() }
        val turns = mutableListOf<Pair<SpeakerConfig, StringBuilder>>()
        val lineRegex = Regex("^([^:\\n]{1,36}):\\s*(.*)$")

        scriptText.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach
            val match = lineRegex.find(trimmed)
            if (match != null) {
                val candidateName = match.groupValues[1].trim().lowercase()
                val speech = match.groupValues[2].trim()
                val matchedSpeaker = speakerByLower[candidateName]
                if (matchedSpeaker != null) {
                    if (speech.isNotEmpty()) {
                        turns.add(matchedSpeaker to StringBuilder(speech))
                    }
                    return@forEach
                }
            }
            if (turns.isNotEmpty()) {
                turns.last().second.append(' ').append(trimmed)
            }
        }
        return turns.map { it.first to it.second.toString().trim() }.filter { it.second.isNotEmpty() }
    }

    private fun writeAudioResult(
        rawBytes: ByteArray,
        rawMime: String,
        createOutputFile: (String) -> File
    ): GeminiTtsResult {
        val (finalBytes, ext, mimeType) = normalizeAudioPayload(rawBytes, rawMime)
        val outputFile = createOutputFile(ext)
        FileOutputStream(outputFile).use { out ->
            out.write(finalBytes)
            out.flush()
        }
        if (!outputFile.exists() || outputFile.length() == 0L) {
            outputFile.delete()
            return GeminiTtsResult.Error("Gagal menulis file audio hasil sintesis.")
        }
        return GeminiTtsResult.Success(
            file = outputFile,
            mimeType = mimeType,
            sizeBytes = outputFile.length()
        )
    }

    private fun extractPcm16Mono(bytes: ByteArray, mime: String): Pair<ByteArray, Int?> {
        val hasRiffHeader = bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        if (hasRiffHeader) {
            val sampleRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val dataOffset = findWavDataOffset(bytes) ?: 44
            val pcm = bytes.copyOfRange(dataOffset, bytes.size)
            return pcm to sampleRate.takeIf { it in 8000..96000 }
        }
        return bytes to parseSampleRate(mime)
    }

    private fun findWavDataOffset(bytes: ByteArray): Int? {
        var idx = 12
        while (idx + 8 <= bytes.size) {
            val id = String(bytes, idx, 4, Charsets.US_ASCII)
            val size = ByteBuffer.wrap(bytes, idx + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (id == "data") {
                return (idx + 8).coerceAtMost(bytes.size)
            }
            if (size < 0) return null
            idx += 8 + size
        }
        return null
    }

    private fun createSilencePcm16Mono(sampleRate: Int, durationMs: Int): ByteArray {
        val samples = ((sampleRate * durationMs) / 1000).coerceAtLeast(0)
        return ByteArray(samples * 2) // 16-bit mono silence
    }

    private fun mapFriendlyError(e: Exception): String {
        val msg = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            msg.contains("403", ignoreCase = true) || msg.contains("App Check", ignoreCase = true) ->
                "Akses ditolak App Check (HTTP 403). Jalankan versi preview resmi atau pastikan token App Check terdaftar. Detail: $msg"
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to connect", ignoreCase = true) ->
                "Tidak ada koneksi ke server AI. Periksa internet Anda."
            msg.contains("429", ignoreCase = true) || msg.contains("quota", ignoreCase = true) ->
                "Batas permintaan sementara tercapai (HTTP 429). Tunggu sebentar lalu coba lagi."
            else -> "Sintesis AI gagal: $msg"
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
        private const val TURN_PAUSE_MS = 220
    }
}
