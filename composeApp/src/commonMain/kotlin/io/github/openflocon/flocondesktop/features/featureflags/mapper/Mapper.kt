package io.github.openflocon.flocondesktop.features.featureflags.mapper

import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.flocondesktop.common.ui.JsonPrettyPrinter
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagDetailUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagOverrideEditorUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagRowUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagStateUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagValueUiModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

internal fun FeatureFlagDomainModel.mapToUi() = FeatureFlagRowUiModel(
    id = "$provider/$name",
    provider = provider,
    name = name,
    state = state.mapToUi(),
    variant = variant,
    payloadPreview = payload?.takeIf { it.isNotBlank() }?.lineSequence()?.joinToString(" ") { it.trim() },
    isOverridden = override != null,
    isPublished = isPublished,
)

internal fun FeatureFlagDomainModel.mapToDetailUi() = FeatureFlagDetailUiModel(
    provider = provider,
    name = name,
    effective = valueToUi(state = state, variant = variant, payload = payload),
    served = served?.let { valueToUi(state = it.state, variant = it.variant, payload = it.payload) },
    override = override?.let {
        valueToUi(state = FeatureFlagStateDomainModel.fromVariant(it.variant), variant = it.variant, payload = it.payload)
    },
    isPublished = isPublished,
)

/** The editor starts from the effective value: changing only one field keeps the other one */
internal fun FeatureFlagDomainModel.mapToOverrideEditor() = FeatureFlagOverrideEditorUiModel(
    variant = override?.variant ?: variant,
    payload = (if (override != null) override?.payload else payload).orEmpty(),
)

/** An empty payload means "no payload" */
internal fun FeatureFlagOverrideEditorUiModel.payloadOrNull(): String? = payload.takeIf { it.isNotEmpty() }

private fun valueToUi(
    state: FeatureFlagStateDomainModel,
    variant: String,
    payload: String?,
): FeatureFlagValueUiModel {
    val rawPayload = payload?.takeIf { it.isNotBlank() }
    val isJson = rawPayload != null && isJsonObjectOrArray(rawPayload)
    return FeatureFlagValueUiModel(
        state = state.mapToUi(),
        variant = variant,
        payload = if (isJson) JsonPrettyPrinter.prettyPrint(rawPayload) else rawPayload,
        rawPayload = rawPayload,
        isJsonPayload = isJson,
    )
}

private fun isJsonObjectOrArray(text: String): Boolean = try {
    Json.parseToJsonElement(text).let { it is JsonObject || it is JsonArray }
} catch (t: Throwable) {
    false
}

private fun FeatureFlagStateDomainModel.mapToUi() = when (this) {
    FeatureFlagStateDomainModel.On -> FeatureFlagStateUiModel.On
    FeatureFlagStateDomainModel.Off -> FeatureFlagStateUiModel.Off
    FeatureFlagStateDomainModel.Custom -> FeatureFlagStateUiModel.Custom
}
