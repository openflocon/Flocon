package io.github.openflocon.flocondesktop.features.featureflags.model

import androidx.compose.runtime.Immutable

@Immutable
data class FeatureFlagRowUiModel(
    val id: String,
    val provider: String,
    val name: String,
    val state: FeatureFlagStateUiModel,
    val variant: String,
    val payloadPreview: String?, // single line
    val isOverridden: Boolean = false,
    /** false when the app doesn't publish this flag anymore but it still has an override */
    val isPublished: Boolean = true,
)

fun previewFeatureFlagRowUiModel(name: String = "new_checkout") = FeatureFlagRowUiModel(
    id = "firebase/$name",
    provider = "firebase",
    name = name,
    state = FeatureFlagStateUiModel.Custom,
    variant = "treatment",
    payloadPreview = """{"buttonColor":"#FF5722","steps":3}""",
    isOverridden = true,
)
