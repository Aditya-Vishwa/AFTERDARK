package com.example.data.repository

import com.example.core.config.AppConfig
import com.example.core.network.AfterdarkApiService
import com.example.core.network.ConnectGeminiKeyRequest
import com.example.core.network.GeminiConnectionResponse
import com.example.core.network.NetworkModule
import com.example.core.network.TestGeminiConnectionRequest
import kotlinx.coroutines.CancellationException
import java.io.IOException

sealed interface BackendResult<out T> {
    data class Success<T>(val data: T) : BackendResult<T>
    data object BackendNotConfigured : BackendResult<Nothing>
    data class Error(val message: String, val errorCode: String? = null) : BackendResult<Nothing>
}

/**
 * Coordinates secure BYOK Gemini key operations with the Cloud Run backend over HTTPS.
 * Every call attaches the user's Firebase ID token.
 * Raw keys are never logged, cached, or stored on disk.
 */
class GeminiConnectionRepository(
    private val authRepository: AuthRepository,
    private val apiServiceProvider: () -> AfterdarkApiService?
) {
    val isBackendConfigured: Boolean
        get() = AppConfig.isBackendConfigured

    suspend fun validateAndConnectKey(
        rawApiKey: String,
        preferredModel: String
    ): BackendResult<GeminiConnectionResponse> {
        val trimmedKey = rawApiKey.trim()
        if (trimmedKey.isEmpty()) {
            return BackendResult.Error("Please enter your Gemini API key.")
        }
        if (trimmedKey.length < 20 || trimmedKey.contains(' ')) {
            return BackendResult.Error("That does not look like a valid Gemini API key.")
        }

        val service = apiServiceProvider() ?: return BackendResult.BackendNotConfigured
        val bearer = getBearerHeader()
            ?: return BackendResult.Error("Please sign in with Google before connecting your key.")

        return executeCall("Could not validate your Gemini API key. Please check the key and try again.") {
            service.connectGeminiKey(
                bearerToken = bearer,
                request = ConnectGeminiKeyRequest(
                    apiKey = trimmedKey,
                    preferredModel = preferredModel
                )
            )
        }
    }

    suspend fun fetchStatus(): BackendResult<GeminiConnectionResponse> {
        val service = apiServiceProvider() ?: return BackendResult.BackendNotConfigured
        val bearer = getBearerHeader()
            ?: return BackendResult.Error("Please sign in with Google to check connection status.")
        return executeCall("Unable to check Gemini connection status.") {
            service.getGeminiStatus(bearerToken = bearer)
        }
    }

    suspend fun testConnection(modelId: String): BackendResult<GeminiConnectionResponse> {
        val service = apiServiceProvider() ?: return BackendResult.BackendNotConfigured
        val bearer = getBearerHeader()
            ?: return BackendResult.Error("Please sign in with Google before testing your connection.")
        return executeCall("Connection test failed. Your key may be revoked or quota-limited.") {
            service.testGeminiConnection(
                bearerToken = bearer,
                request = TestGeminiConnectionRequest(model = modelId)
            )
        }
    }

    suspend fun disconnectKey(): BackendResult<GeminiConnectionResponse> {
        val service = apiServiceProvider() ?: return BackendResult.BackendNotConfigured
        val bearer = getBearerHeader()
            ?: return BackendResult.Error("Please sign in with Google before disconnecting.")
        return executeCall("Could not disconnect your Gemini API key. Please try again.") {
            service.disconnectGeminiKey(bearerToken = bearer)
        }
    }

    private suspend fun getBearerHeader(): String? {
        val token = authRepository.getIdToken(forceRefresh = false).getOrNull() ?: return null
        return "Bearer $token"
    }

    private suspend fun executeCall(
        fallbackError: String,
        block: suspend () -> retrofit2.Response<GeminiConnectionResponse>
    ): BackendResult<GeminiConnectionResponse> {
        return try {
            val response = block()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    BackendResult.Success(body)
                } else {
                    BackendResult.Error(fallbackError)
                }
            } else {
                val errBody = try {
                    response.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                val parsed = NetworkModule.parseErrorMessage(errBody, fallbackError)
                BackendResult.Error(
                    message = parsed,
                    errorCode = "HTTP_${response.code()}"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            BackendResult.Error("Network error while reaching the Afterdark backend. Check your connection and try again.")
        } catch (_: Exception) {
            BackendResult.Error(fallbackError)
        }
    }
}
