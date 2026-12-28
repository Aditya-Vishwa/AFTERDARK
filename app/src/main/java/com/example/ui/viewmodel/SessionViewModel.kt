package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.AppConfig
import com.example.core.datastore.PreferencesManager
import com.example.data.model.GeminiConnectionStatus
import com.example.data.model.UiState
import com.example.data.model.UserAiSettings
import com.example.data.repository.BackendResult
import com.example.data.repository.GeminiConnectionRepository
import com.example.data.repository.UserSettingsRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionActionState(
    val isTesting: Boolean = false,
    val isDisconnecting: Boolean = false,
    val isSavingModel: Boolean = false,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false,
    val backendMissing: Boolean = false
)

/**
 * Authenticated session ViewModel scoped per Firebase UID via key(uid).
 * Observes non-sensitive Gemini connection metadata from Firestore and coordinates backend actions.
 */
class SessionViewModel(
    private val user: FirebaseUser,
    private val userSettingsRepository: UserSettingsRepository,
    private val geminiConnectionRepository: GeminiConnectionRepository,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    val aiSettingsState: StateFlow<UiState<UserAiSettings>> =
        userSettingsRepository.observeAiSettings()
            .map<UserAiSettings, UiState<UserAiSettings>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: "Unable to load connection settings."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val preferredModelLocal: StateFlow<String> = preferencesManager.selectedModel
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AppConfig.DEFAULT_MODEL_ID
        )

    val browseWithoutKey: StateFlow<Boolean> = preferencesManager.browseWithoutKey
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = false
        )

    private val _actionState = MutableStateFlow(
        ConnectionActionState(backendMissing = !geminiConnectionRepository.isBackendConfigured)
    )
    val actionState: StateFlow<ConnectionActionState> = _actionState.asStateFlow()

    val isBackendConfigured: Boolean
        get() = geminiConnectionRepository.isBackendConfigured

    init {
        viewModelScope.launch {
            userSettingsRepository.ensureUserProfile(user)
            if (geminiConnectionRepository.isBackendConfigured) {
                geminiConnectionRepository.fetchStatus()
            }
        }
    }

    fun selectModel(modelId: String) {
        if (AppConfig.SUPPORTED_MODELS.none { it.id == modelId }) return
        viewModelScope.launch {
            _actionState.update { it.copy(isSavingModel = true, feedbackMessage = null) }
            preferencesManager.setSelectedModel(modelId)
            val result = userSettingsRepository.updateSelectedModel(modelId)
            _actionState.update { state ->
                if (result.isSuccess) {
                    state.copy(
                        isSavingModel = false,
                        feedbackMessage = "Model updated to ${AppConfig.modelDisplayName(modelId)}.",
                        feedbackIsError = false
                    )
                } else {
                    state.copy(
                        isSavingModel = false,
                        feedbackMessage = "Saved locally; cloud sync will retry when online.",
                        feedbackIsError = true
                    )
                }
            }
        }
    }

    fun testConnection(modelId: String) {
        viewModelScope.launch {
            _actionState.update { it.copy(isTesting = true, feedbackMessage = null) }
            when (val result = geminiConnectionRepository.testConnection(modelId)) {
                is BackendResult.Success -> {
                    val ok = result.data.connected &&
                        result.data.status == GeminiConnectionStatus.CONNECTED.wireValue
                    _actionState.update {
                        it.copy(
                            isTesting = false,
                            backendMissing = false,
                            feedbackMessage = result.data.message
                                ?: if (ok) "Gemini connection verified." else "Connection check failed.",
                            feedbackIsError = !ok
                        )
                    }
                }
                BackendResult.BackendNotConfigured -> {
                    _actionState.update {
                        it.copy(
                            isTesting = false,
                            backendMissing = true,
                            feedbackMessage = "Cloud Run backend URL is not configured in this build.",
                            feedbackIsError = true
                        )
                    }
                }
                is BackendResult.Error -> {
                    _actionState.update {
                        it.copy(
                            isTesting = false,
                            feedbackMessage = result.message,
                            feedbackIsError = true
                        )
                    }
                }
            }
        }
    }

    fun disconnectGemini(onDisconnected: () -> Unit = {}) {
        viewModelScope.launch {
            _actionState.update { it.copy(isDisconnecting = true, feedbackMessage = null) }
            when (val result = geminiConnectionRepository.disconnectKey()) {
                is BackendResult.Success -> {
                    preferencesManager.setBrowseWithoutKey(false)
                    _actionState.update {
                        it.copy(
                            isDisconnecting = false,
                            feedbackMessage = "Gemini API key disconnected and removed from the vault.",
                            feedbackIsError = false
                        )
                    }
                    onDisconnected()
                }
                BackendResult.BackendNotConfigured -> {
                    _actionState.update {
                        it.copy(
                            isDisconnecting = false,
                            backendMissing = true,
                            feedbackMessage = "Cloud Run backend URL is not configured in this build.",
                            feedbackIsError = true
                        )
                    }
                }
                is BackendResult.Error -> {
                    _actionState.update {
                        it.copy(
                            isDisconnecting = false,
                            feedbackMessage = result.message,
                            feedbackIsError = true
                        )
                    }
                }
            }
        }
    }

    fun allowBrowseWithoutKey() {
        viewModelScope.launch {
            preferencesManager.setBrowseWithoutKey(true)
        }
    }

    fun clearFeedback() {
        _actionState.update { it.copy(feedbackMessage = null) }
    }
}
