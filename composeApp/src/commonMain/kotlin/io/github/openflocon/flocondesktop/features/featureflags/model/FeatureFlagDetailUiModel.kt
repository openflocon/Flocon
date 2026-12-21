package io.github.openflocon.flocondesktop.features.featureflags.model

import androidx.compose.runtime.Immutable

@Immutable
data class FeatureFlagDetailUiModel(
    val provider: String,
    val name: String,
    /** the value the app evaluates (with the override applied) */
    val effective: FeatureFlagValueUiModel,
    /** the value served by the provider before the override, null when the SDK doesn't send it */
    val served: FeatureFlagValueUiModel?,
    /** the override set from Flocon */
    val override: FeatureFlagValueUiModel?,
    /** false when the app doesn't publish this flag anymore: only its override is known */
    val isPublished: Boolean,
)

@Immutable
data class FeatureFlagValueUiModel(
    val state: FeatureFlagStateUiModel,
    val variant: String,
    val payload: String?, // formatted when json
    val rawPayload: String?,
    val isJsonPayload: Boolean,
)

/** The variant and the raw payload typed in the override editor */
@Immutable
data class FeatureFlagOverrideEditorUiModel(
    val variant: String,
    val payload: String,
) {
    val canApply: Boolean get() = variant.isNotBlank()
}

fun previewFeatureFlagValueUiModel(
    variant: String = "treatment",
    rawPayload: String? = """{"volume":0.3}""",
) = FeatureFlagValueUiModel(
    state = FeatureFlagStateUiModel.Custom,
    variant = variant,
    payload = rawPayload,
    rawPayload = rawPayload,
    isJsonPayload = rawPayload != null,
)

fun previewFeatureFlagDetailUiModel() = FeatureFlagDetailUiModel(
    provider = "amplitude",
    name = "shutter-sound-android",
    effective = previewFeatureFlagValueUiModel(),
    served = previewFeatureFlagValueUiModel(variant = "control", rawPayload = """{"volume":0.6}"""),
    override = previewFeatureFlagValueUiModel(),
    isPublished = true,
)
