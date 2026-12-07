package io.github.openflocon.flocondesktop.features.featureflags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import flocondesktop.composeapp.generated.resources.Res
import flocondesktop.composeapp.generated.resources.copied_to_clipboard
import io.github.openflocon.domain.common.DispatcherProvider
import io.github.openflocon.domain.featureflags.usecase.ClearCurrentDeviceFeatureFlagOverrideUseCase
import io.github.openflocon.domain.featureflags.usecase.ObserveCurrentDeviceFeatureFlagUseCase
import io.github.openflocon.domain.featureflags.usecase.SetCurrentDeviceFeatureFlagOverrideUseCase
import io.github.openflocon.domain.feedback.FeedbackDisplayer
import io.github.openflocon.flocondesktop.common.utils.stateInWhileSubscribed
import io.github.openflocon.flocondesktop.features.featureflags.mapper.mapToDetailUi
import io.github.openflocon.flocondesktop.features.featureflags.mapper.mapToOverrideEditor
import io.github.openflocon.flocondesktop.features.featureflags.mapper.payloadOrNull
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagDetailUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagOverrideEditorUiModel
import io.github.openflocon.library.designsystem.common.copyToClipboard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

class FeatureFlagDetailViewModel(
    private val provider: String,
    private val name: String,
    observeCurrentDeviceFeatureFlagUseCase: ObserveCurrentDeviceFeatureFlagUseCase,
    private val setCurrentDeviceFeatureFlagOverrideUseCase: SetCurrentDeviceFeatureFlagOverrideUseCase,
    private val clearCurrentDeviceFeatureFlagOverrideUseCase: ClearCurrentDeviceFeatureFlagOverrideUseCase,
    private val dispatcherProvider: DispatcherProvider,
    private val feedbackDisplayer: FeedbackDisplayer,
) : ViewModel() {

    private val flag = observeCurrentDeviceFeatureFlagUseCase(provider = provider, name = name)

    // null until the flag is loaded, then prefilled once from its effective value: the user's input is kept afterwards
    private val _editor = MutableStateFlow<FeatureFlagOverrideEditorUiModel?>(null)
    val editor: StateFlow<FeatureFlagOverrideEditorUiModel?> = _editor.asStateFlow()

    val uiState: StateFlow<FeatureFlagDetailUiModel?> = flag
        .onEach { domain -> if (domain != null) _editor.update { it ?: domain.mapToOverrideEditor() } }
        .map { it?.mapToDetailUi() }
        .flowOn(dispatcherProvider.viewModel)
        .stateInWhileSubscribed(default = null)

    fun onEditorVariantChanged(value: String) {
        _editor.update { it?.copy(variant = value) }
    }

    fun onEditorPayloadChanged(value: String) {
        _editor.update { it?.copy(payload = value) }
    }

    fun onApplyOverride() {
        val editor = _editor.value?.takeIf { it.canApply } ?: return
        viewModelScope.launch(dispatcherProvider.viewModel) {
            setCurrentDeviceFeatureFlagOverrideUseCase(
                provider = provider,
                name = name,
                variant = editor.variant.trim(),
                payload = editor.payloadOrNull(),
            )
        }
    }

    fun onResetOverride() {
        viewModelScope.launch(dispatcherProvider.viewModel) {
            clearCurrentDeviceFeatureFlagOverrideUseCase(provider = provider, name = name)
            // back to the served value when the app sent it, else to the last known effective value
            val current = flag.first() ?: return@launch
            _editor.value = current.served?.let { served ->
                FeatureFlagOverrideEditorUiModel(variant = served.variant, payload = served.payload.orEmpty())
            } ?: current.mapToOverrideEditor()
        }
    }

    fun onCopyPayload() {
        val payload = uiState.value?.effective?.rawPayload ?: return
        viewModelScope.launch {
            copyToClipboard(payload)
            feedbackDisplayer.displayMessage(getString(Res.string.copied_to_clipboard))
        }
    }
}
