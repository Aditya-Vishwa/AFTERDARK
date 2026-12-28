package com.example.data.model

import androidx.annotation.Keep
import com.example.core.config.AppConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GeminiConnectionStatus(val wireValue: String) {
    UNKNOWN("unknown"),
    DISCONNECTED("disconnected"),
    CONNECTED("connected"),
    INVALID_OR_REVOKED("invalid_or_revoked");

    companion object {
        fun fromWire(value: String?): GeminiConnectionStatus {
            return entries.firstOrNull { it.wireValue == value } ?: DISCONNECTED
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Non-sensitive Gemini connection metadata mirrored in Firestore at /user_ai_settings/{userId}.
 * Raw Gemini API keys are strictly forbidden in Firestore and stored encrypted in the backend vault.
 */
@Keep
@IgnoreExtraProperties
data class UserAiSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val connected: Boolean = false,
    val status: String = GeminiConnectionStatus.DISCONNECTED.wireValue,
    val keyLast4: String? = null,
    val credentialRef: String? = null,
    val selectedModel: String = AppConfig.DEFAULT_MODEL_ID,
    val lastValidatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val connectionStatus: GeminiConnectionStatus
        get() = GeminiConnectionStatus.fromWire(status)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
