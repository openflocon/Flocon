package io.github.openflocon.flocondesktop.features.featureflags.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import flocondesktop.composeapp.generated.resources.Res
import flocondesktop.composeapp.generated.resources.feature_flag_copy_payload
import flocondesktop.composeapp.generated.resources.feature_flag_no_payload
import flocondesktop.composeapp.generated.resources.feature_flag_not_published
import flocondesktop.composeapp.generated.resources.feature_flag_not_published_description
import flocondesktop.composeapp.generated.resources.feature_flag_overridden
import flocondesktop.composeapp.generated.resources.feature_flag_override_active
import flocondesktop.composeapp.generated.resources.feature_flag_override_apply
import flocondesktop.composeapp.generated.resources.feature_flag_override_description
import flocondesktop.composeapp.generated.resources.feature_flag_override_payload
import flocondesktop.composeapp.generated.resources.feature_flag_override_reset
import flocondesktop.composeapp.generated.resources.feature_flag_override_title
import flocondesktop.composeapp.generated.resources.feature_flag_payload
import flocondesktop.composeapp.generated.resources.feature_flag_served_value
import flocondesktop.composeapp.generated.resources.feature_flag_served_value_description
import flocondesktop.composeapp.generated.resources.feature_flag_state_custom
import flocondesktop.composeapp.generated.resources.feature_flag_state_off
import flocondesktop.composeapp.generated.resources.feature_flag_state_on
import flocondesktop.composeapp.generated.resources.feature_flag_variant
import io.github.openflocon.flocondesktop.common.ui.detail.DetailChip
import io.github.openflocon.flocondesktop.common.ui.detail.DetailChipText
import io.github.openflocon.flocondesktop.common.ui.detail.DetailEmptyText
import io.github.openflocon.flocondesktop.common.ui.detail.DetailHeader
import io.github.openflocon.flocondesktop.common.ui.detail.DetailPanel
import io.github.openflocon.flocondesktop.common.ui.detail.DetailSectionCard
import io.github.openflocon.flocondesktop.features.featureflags.FeatureFlagDetailViewModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagDetailUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagOverrideEditorUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagStateUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagValueUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.previewFeatureFlagDetailUiModel
import io.github.openflocon.library.designsystem.FloconTheme
import io.github.openflocon.library.designsystem.components.FloconButton
import io.github.openflocon.library.designsystem.components.FloconCodeBlock
import io.github.openflocon.library.designsystem.components.FloconOutlinedButton
import io.github.openflocon.library.designsystem.components.FloconTextField
import io.github.openflocon.library.designsystem.components.defaultLabel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun FeatureFlagDetail(
    provider: String,
    name: String,
) {
    val viewModel = koinViewModel<FeatureFlagDetailViewModel>(key = "$provider/$name") {
        parametersOf(provider, name)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()

    uiState?.let {
        FeatureFlagDetail(
            uiState = it,
            editor = editor,
            onCopyPayload = viewModel::onCopyPayload,
            onEditorVariantChanged = viewModel::onEditorVariantChanged,
            onEditorPayloadChanged = viewModel::onEditorPayloadChanged,
            onApplyOverride = viewModel::onApplyOverride,
            onResetOverride = viewModel::onResetOverride,
        )
    }
}

@Composable
private fun FeatureFlagDetail(
    uiState: FeatureFlagDetailUiModel,
    editor: FeatureFlagOverrideEditorUiModel?,
    onCopyPayload: () -> Unit,
    onEditorVariantChanged: (String) -> Unit,
    onEditorPayloadChanged: (String) -> Unit,
    onApplyOverride: () -> Unit,
    onResetOverride: () -> Unit,
) {
    DetailPanel(
        header = {
            DetailHeader(
                label = uiState.provider,
                title = uiState.name,
                chips = {
                    StateChip(state = uiState.effective.state, variant = uiState.effective.variant)
                    FeatureFlagVariantChip(
                        state = uiState.effective.state,
                        variant = uiState.effective.variant,
                    )
                    if (uiState.override != null) {
                        DetailChip(text = stringResource(Res.string.feature_flag_overridden))
                    }
                    if (!uiState.isPublished) {
                        DetailChip(text = stringResource(Res.string.feature_flag_not_published))
                    }
                },
            )
        },
    ) {
        if (!uiState.isPublished) {
            DetailEmptyText(stringResource(Res.string.feature_flag_not_published_description))
        }
        PayloadCard(
            title = stringResource(Res.string.feature_flag_payload),
            value = uiState.effective,
            onCopyPayload = onCopyPayload,
        )
        uiState.served?.let {
            PayloadCard(
                title = stringResource(Res.string.feature_flag_served_value),
                value = it,
                onCopyPayload = null,
                description = stringResource(Res.string.feature_flag_served_value_description),
            )
        }
        editor?.let {
            OverrideEditorCard(
                editor = it,
                hasOverride = uiState.override != null,
                onVariantChanged = onEditorVariantChanged,
                onPayloadChanged = onEditorPayloadChanged,
                onApply = onApplyOverride,
                onReset = onResetOverride,
            )
        }
    }
}

@Composable
private fun StateChip(state: FeatureFlagStateUiModel, variant: String) {
    DetailChip {
        FeatureFlagStateDot(state = state, variant = variant)
        DetailChipText(
            text = stringResource(
                when (state) {
                    FeatureFlagStateUiModel.On -> Res.string.feature_flag_state_on
                    FeatureFlagStateUiModel.Off -> Res.string.feature_flag_state_off
                    FeatureFlagStateUiModel.Custom -> Res.string.feature_flag_state_custom
                }
            ),
        )
    }
}

@Composable
private fun PayloadCard(
    title: String,
    value: FeatureFlagValueUiModel,
    onCopyPayload: (() -> Unit)?,
    description: String? = null,
) {
    val payload = value.payload
    DetailSectionCard(
        title = title,
        badge = payload?.let { if (value.isJsonPayload) "JSON" else "TEXT" },
        copyContentDescription = stringResource(Res.string.feature_flag_copy_payload),
        onCopy = onCopyPayload?.takeIf { payload != null },
    ) {
        if (description != null) {
            Row(
                modifier = Modifier.padding(FloconTheme.spacing.small),
                horizontalArrangement = Arrangement.spacedBy(FloconTheme.spacing.small),
            ) {
                FeatureFlagVariantChip(state = value.state, variant = value.variant)
                DescriptionText(description)
            }
        }
        if (payload != null) {
            FloconCodeBlock(
                code = payload,
                containerColor = FloconTheme.colors.bg100,
                modifier = Modifier.fillMaxWidth().padding(FloconTheme.spacing.extraSmall),
            )
        } else {
            DetailEmptyText(stringResource(Res.string.feature_flag_no_payload))
        }
    }
}

@Composable
private fun OverrideEditorCard(
    editor: FeatureFlagOverrideEditorUiModel,
    hasOverride: Boolean,
    onVariantChanged: (String) -> Unit,
    onPayloadChanged: (String) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
) {
    DetailSectionCard(
        title = stringResource(Res.string.feature_flag_override_title),
        badge = if (hasOverride) stringResource(Res.string.feature_flag_override_active) else null,
        copyContentDescription = "",
        onCopy = null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(FloconTheme.spacing.small),
            verticalArrangement = Arrangement.spacedBy(FloconTheme.spacing.small),
        ) {
            DescriptionText(stringResource(Res.string.feature_flag_override_description))
            FloconTextField(
                value = editor.variant,
                label = defaultLabel(stringResource(Res.string.feature_flag_variant)),
                onValueChange = onVariantChanged,
                modifier = Modifier.fillMaxWidth(),
            )
            FloconTextField(
                value = editor.payload,
                label = defaultLabel(stringResource(Res.string.feature_flag_override_payload)),
                onValueChange = onPayloadChanged,
                singleLine = false,
                minLines = 4,
                textStyle = FloconTheme.typography.listItemMono,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(FloconTheme.spacing.small)) {
                FloconButton(
                    onClick = { if (editor.canApply) onApply() },
                    containerColor = FloconTheme.colors.accent,
                ) {
                    Text(stringResource(Res.string.feature_flag_override_apply), style = FloconTheme.typography.bodySmall)
                }
                if (hasOverride) {
                    FloconOutlinedButton(onClick = onReset) {
                        Text(stringResource(Res.string.feature_flag_override_reset), style = FloconTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DescriptionText(text: String) {
    Text(
        text = text,
        style = FloconTheme.typography.bodySmall,
        color = FloconTheme.colors.inkMuted,
    )
}

@Preview
@Composable
private fun FeatureFlagDetailPreview() {
    FloconTheme {
        FeatureFlagDetail(
            uiState = previewFeatureFlagDetailUiModel(),
            editor = FeatureFlagOverrideEditorUiModel(variant = "treatment", payload = """{"volume":0.3}"""),
            onCopyPayload = {},
            onEditorVariantChanged = {},
            onEditorPayloadChanged = {},
            onApplyOverride = {},
            onResetOverride = {},
        )
    }
}
