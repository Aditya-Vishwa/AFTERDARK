package com.example.core.config

import com.example.BuildConfig

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val recommended: Boolean = false
)

object AppConfig {
    const val GEMINI_API_KEY_PORTAL_URL = "https://aistudio.google.com/apikey"
    const val DEFAULT_MODEL_ID = "gemini-2.5-flash"

    val SUPPORTED_MODELS: List<GeminiModelOption> = listOf(
        GeminiModelOption(
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash",
            subtitle = "Fast, expressive prose for responsive roleplay",
            recommended = true
        ),
        GeminiModelOption(
            id = "gemini-2.5-pro",
            displayName = "Gemini 2.5 Pro",
            subtitle = "Deeper narrative nuance and complex scene memory"
        ),
        GeminiModelOption(
            id = "gemini-2.5-flash-lite",
            displayName = "Gemini 2.5 Flash-Lite",
            subtitle = "Lowest latency and lightest API usage"
        )
    )

    val STORY_GENRES: List<String> = listOf(
        "Romance",
        "Drama",
        "Fantasy",
        "Mystery",
        "Thriller",
        "Horror",
        "Mythology",
        "Campus",
        "Workplace",
        "Adventure",
        "Science Fiction"
    )

    /**
     * Reads the HTTPS Cloud Run backend URL injected from .env via Secrets Gradle Plugin.
     * Returns null when not configured so the app never silently falls back to fake validation.
     */
    fun getBackendBaseUrl(): String? {
        val raw = try {
            BuildConfig.AFTERDARK_BACKEND_URL
        } catch (_: Throwable) {
            ""
        }.trim()
        if (raw.isBlank() || raw.equals("UNCONFIGURED", ignoreCase = true)) return null
        if (!raw.startsWith("https://", ignoreCase = true)) return null
        if (raw.contains("YOUR_CLOUD_RUN", ignoreCase = true)) return null
        return if (raw.endsWith("/")) raw else "$raw/"
    }

    val isBackendConfigured: Boolean
        get() = getBackendBaseUrl() != null

    fun modelDisplayName(modelId: String): String {
        return SUPPORTED_MODELS.firstOrNull { it.id == modelId }?.displayName ?: modelId
    }
}
