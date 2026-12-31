package com.example.data

import android.content.Context

enum class PayloadFormat(val label: String) {
    OPENAI("OpenAI JSON"),
    SIMPLE("VoiceStudio / Simple JSON")
}

data class ServerConfig(
    val baseUrl: String = "",
    val endpointPath: String = "/v1/audio/speech",
    val cloneEndpointPath: String = "/api/tts/clone",
    val modelName: String = "tts-1",
    val voiceName: String = "alloy",
    val apiKey: String = "",
    val responseFormat: String = "wav",
    val payloadFormat: PayloadFormat = PayloadFormat.OPENAI,
    val referenceAudioUrl: String = "",
    val refSamplePath: String = "",
    val refSampleName: String = "",
    val refSampleText: String = "",
    val cachedServerVoices: List<String> = emptyList()
) {
    val fullUrl: String
        get() = joinUrl(baseUrl, endpointPath)

    val fullCloneUrl: String
        get() = joinUrl(baseUrl, cloneEndpointPath.ifBlank { "/api/tts/clone" })

    val isConfigured: Boolean
        get() = baseUrl.trim().startsWith("http://") || baseUrl.trim().startsWith("https://")

    private fun joinUrl(base: String, path: String): String {
        val cleanBase = base.trim().trimEnd('/')
        val cleanPath = path.trim().let {
            if (it.isEmpty()) "" else if (it.startsWith("/")) it else "/$it"
        }
        return "$cleanBase$cleanPath"
    }
}

class ServerConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "voicestudio_server_prefs",
        Context.MODE_PRIVATE
    )

    fun load(): ServerConfig {
        val formatRaw = prefs.getString(KEY_PAYLOAD_FORMAT, PayloadFormat.OPENAI.name)
        val payloadFormat = PayloadFormat.entries.firstOrNull { it.name == formatRaw }
            ?: PayloadFormat.OPENAI
        val voicesRaw = prefs.getString(KEY_CACHED_VOICES, "").orEmpty()
        val cachedVoices = voicesRaw
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return ServerConfig(
            baseUrl = prefs.getString(KEY_BASE_URL, "") ?: "",
            endpointPath = prefs.getString(KEY_ENDPOINT_PATH, "/v1/audio/speech")
                ?: "/v1/audio/speech",
            cloneEndpointPath = prefs.getString(KEY_CLONE_ENDPOINT_PATH, "/api/tts/clone")
                ?: "/api/tts/clone",
            modelName = prefs.getString(KEY_MODEL_NAME, "tts-1") ?: "tts-1",
            voiceName = prefs.getString(KEY_VOICE_NAME, "alloy") ?: "alloy",
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            responseFormat = prefs.getString(KEY_RESPONSE_FORMAT, "wav") ?: "wav",
            payloadFormat = payloadFormat,
            referenceAudioUrl = prefs.getString(KEY_REF_AUDIO_URL, "") ?: "",
            refSamplePath = prefs.getString(KEY_REF_SAMPLE_PATH, "") ?: "",
            refSampleName = prefs.getString(KEY_REF_SAMPLE_NAME, "") ?: "",
            refSampleText = prefs.getString(KEY_REF_SAMPLE_TEXT, "") ?: "",
            cachedServerVoices = cachedVoices
        )
    }

    fun save(config: ServerConfig) {
        val cleanVoices = config.cachedServerVoices
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
        prefs.edit()
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putString(KEY_ENDPOINT_PATH, config.endpointPath.trim())
            .putString(KEY_CLONE_ENDPOINT_PATH, config.cloneEndpointPath.trim())
            .putString(KEY_MODEL_NAME, config.modelName.trim())
            .putString(KEY_VOICE_NAME, config.voiceName.trim())
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_RESPONSE_FORMAT, config.responseFormat.trim().ifEmpty { "wav" })
            .putString(KEY_PAYLOAD_FORMAT, config.payloadFormat.name)
            .putString(KEY_REF_AUDIO_URL, config.referenceAudioUrl.trim())
            .putString(KEY_REF_SAMPLE_PATH, config.refSamplePath)
            .putString(KEY_REF_SAMPLE_NAME, config.refSampleName)
            .putString(KEY_REF_SAMPLE_TEXT, config.refSampleText.trim())
            .putString(KEY_CACHED_VOICES, cleanVoices)
            .apply()
    }

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ENDPOINT_PATH = "endpoint_path"
        private const val KEY_CLONE_ENDPOINT_PATH = "clone_endpoint_path"
        private const val KEY_MODEL_NAME = "model_name"
        private const val KEY_VOICE_NAME = "voice_name"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_RESPONSE_FORMAT = "response_format"
        private const val KEY_PAYLOAD_FORMAT = "payload_format"
        private const val KEY_REF_AUDIO_URL = "ref_audio_url"
        private const val KEY_REF_SAMPLE_PATH = "ref_sample_path"
        private const val KEY_REF_SAMPLE_NAME = "ref_sample_name"
        private const val KEY_REF_SAMPLE_TEXT = "ref_sample_text"
        private const val KEY_CACHED_VOICES = "cached_voices"
    }
}
