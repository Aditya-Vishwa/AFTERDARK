package com.example.ui.screens.gemini

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.AppConfig
import com.example.core.datastore.PreferencesManager
import com.example.data.repository.BackendResult
import com.example.data.repository.GeminiConnectionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GeminiKeyUiState(
    val apiKeyInput: String = "",
    val isKeyVisible: Boolean = false,
    val isValidating: Boolean = false,
    val isSuccess: Boolean = false,
    val connectedLast4: String? = null,
    val errorMessage: String? = null,
    val isBackendUnconfigured: Boolean = false
)

class GeminiKeyViewModel(
    private val geminiConnectionRepository: GeminiConnectionRepository,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        GeminiKeyUiState(
            isBackendUnconfigured = !geminiConnectionRepository.isBackendConfigured
        )
    )
    val uiState: StateFlow<GeminiKeyUiState> = _uiState.asStateFlow()

    fun onKeyChanged(value: String) {
        _uiState.update {
            it.copy(
                apiKeyInput = value.replace("\n", "").replace("\r", ""),
                errorMessage = null
            )
        }
    }

    fun toggleVisibility() {
        _uiState.update { it.copy(isKeyVisible = !it.isKeyVisible) }
    }

    fun connectKey(preferredModel: String = AppConfig.DEFAULT_MODEL_ID) {
        val current = _uiState.value
        if (current.isValidating) return

        val candidate = current.apiKeyInput.trim()
        if (candidate.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please enter your Gemini API key.") }
            return
        }
        if (candidate.length < 20 || candidate.contains(' ')) {
            _uiState.update {
                it.copy(errorMessage = "That does not look like a valid Gemini API key. Check for missing characters or extra spaces.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isValidating = true, errorMessage = null) }
            when (val result = geminiConnectionRepository.validateAndConnectKey(candidate, preferredModel)) {
                is BackendResult.Success -> {
                    preferencesManager.setBrowseWithoutKey(false)
                    // Clear raw API key from in-memory UI state immediately after backend acceptance.
                    _uiState.update {
                        it.copy(
                            apiKeyInput = "",
                            isKeyVisible = false,
                            isValidating = false,
                            isSuccess = result.data.connected,
                            connectedLast4 = result.data.keyLast4,
                            errorMessage = if (result.data.connected) null else (result.data.message ?: "Validation failed."),
                            isBackendUnconfigured = false
                        )
                    }
                }
                BackendResult.BackendNotConfigured -> {
                    _uiState.update {
                        it.copy(
                            isValidating = false,
                            isBackendUnconfigured = true,
                            errorMessage = "Secure backend URL is not configured in this build. Deploy the Cloud Run service in /backend and set AFTERDARK_BACKEND_URL in .env to enable live key validation."
                        )
                    }
                }
                is BackendResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isValidating = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun clearTransientState() {
        _uiState.update {
            it.copy(
                apiKeyInput = "",
                isKeyVisible = false,
                errorMessage = null
            )
        }
    }
}
