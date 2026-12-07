package io.github.openflocon.flocondesktop.features.featureflags.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import flocondesktop.composeapp.generated.resources.Res
import flocondesktop.composeapp.generated.resources.feature_flag_overridden
import flocondesktop.composeapp.generated.resources.feature_flags_column_name
import flocondesktop.composeapp.generated.resources.feature_flags_column_payload
import flocondesktop.composeapp.generated.resources.feature_flags_column_variant
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagRowUiModel
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagsAction
import io.github.openflocon.flocondesktop.features.featureflags.model.previewFeatureFlagRowUiModel
import io.github.openflocon.library.designsystem.FloconTheme
import io.github.openflocon.library.designsystem.components.FloconTableHeaderLabel
import io.github.openflocon.library.designsystem.components.floconTableHeader
import org.jetbrains.compose.resources.stringResource

private val NameWidth = 260.dp
private val VariantWidth = 140.dp

// state dot (8.dp) + its end padding (12.dp)
private val StateColumnWidth = 20.dp

@Composable
fun FeatureFlagRow(
    model: FeatureFlagRowUiModel,
    onAction: (FeatureFlagsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clickable(onClick = { onAction(FeatureFlagsAction.OnClick(model)) })
            .padding(vertical = FloconTheme.spacing.small, horizontal = FloconTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeatureFlagStateDot(
            state = model.state,
            variant = model.variant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Row(
            modifier = Modifier
                .width(NameWidth)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloconTheme.spacing.small),
        ) {
            Text(
                text = model.name,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = FloconTheme.typography.listItem.copy(fontWeight = FontWeight.Medium),
                // a flag the app doesn't publish anymore, only kept for its override
                color = if (model.isPublished) FloconTheme.colors.ink else FloconTheme.colors.inkMuted,
            )
            if (model.isOverridden) {
                OverrideBadge()
            }
        }
        Box(
            modifier = Modifier
                .width(VariantWidth)
                .padding(end = 12.dp),
        ) {
            FeatureFlagVariantChip(
                state = model.state,
                variant = model.variant,
            )
        }
        model.payloadPreview?.let {
            Text(
                text = it,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = FloconTheme.typography.listItemMono,
                color = FloconTheme.colors.ink.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun OverrideBadge() {
    Text(
        text = stringResource(Res.string.feature_flag_overridden),
        modifier = Modifier
            .background(FloconTheme.colors.accent.copy(alpha = 0.15f), FloconTheme.shapes.small)
            .padding(horizontal = FloconTheme.spacing.extraSmall),
        style = FloconTheme.typography.bodySmall,
        color = FloconTheme.colors.accent,
        maxLines = 1,
    )
}

@Composable
private fun flagsLabel(numberOfFlags: Int?): String {
    val label = stringResource(Res.string.feature_flags_column_name)
    return remember(numberOfFlags) {
        numberOfFlags?.let {
            "$label ($it)"
        } ?: label
    }
}

@Composable
fun FeatureFlagsHeader(
    numberOfFlags: Int?,
    modifier: Modifier = Modifier,
) {
    val nbFlagsText = remember(numberOfFlags) {
        if (numberOfFlags != null) {
            "($numberOfFlags)"
        } else {
            null
        }
    }
    Row(
        modifier = modifier
            .floconTableHeader()
            .padding(horizontal = FloconTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(StateColumnWidth))
        FloconTableHeaderLabel(
            text = flagsLabel(numberOfFlags),
            modifier = Modifier.width(NameWidth).padding(end = FloconTheme.spacing.medium),
        )
        FloconTableHeaderLabel(
            text = stringResource(Res.string.feature_flags_column_variant),
            modifier = Modifier.width(VariantWidth).padding(end = FloconTheme.spacing.medium),
        )
        FloconTableHeaderLabel(
            text = stringResource(Res.string.feature_flags_column_payload),
            modifier = Modifier.weight(1f),
        )
    }
}

@Preview
@Composable
private fun FeatureFlagRowPreview() {
    FloconTheme {
        FeatureFlagRow(
            model = previewFeatureFlagRowUiModel(),
            onAction = {},
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
