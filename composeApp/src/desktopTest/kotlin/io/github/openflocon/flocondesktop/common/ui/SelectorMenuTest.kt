package io.github.openflocon.flocondesktop.common.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.openflocon.flocondesktop.features.analytics.model.AnalyticsStateUiModel
import io.github.openflocon.flocondesktop.features.analytics.model.DeviceAnalyticsUiModel
import io.github.openflocon.flocondesktop.features.analytics.view.AnalyticsSelector
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagProvidersUiModel
import io.github.openflocon.flocondesktop.features.featureflags.view.FeatureFlagProviderSelector
import io.github.openflocon.flocondesktop.features.table.model.DeviceTableUiModel
import io.github.openflocon.flocondesktop.features.table.model.TablesStateUiModel
import io.github.openflocon.flocondesktop.features.table.view.TableSelector
import io.github.openflocon.library.designsystem.FloconTheme
import kotlin.test.Test

class SelectorMenuTest {

    @Test
    fun `the analytics menu opens and its list scrolls under the filter`() = assertListScrollsUnderFilter { names ->
        val analytics = names.map { DeviceAnalyticsUiModel(id = it, name = it) }
        AnalyticsSelector(
            analyticsState = AnalyticsStateUiModel.WithContent(analytics = analytics, selected = analytics.first()),
            onAnalyticsSelected = {},
        )
    }

    @Test
    fun `the table menu opens and its list scrolls under the filter`() = assertListScrollsUnderFilter { names ->
        val tables = names.mapIndexed { index, name -> DeviceTableUiModel(id = index.toLong(), name = name) }
        TableSelector(
            tablesState = TablesStateUiModel.WithContent(tables = tables, selected = tables.first()),
            onTableSelected = {},
        )
    }

    @Test
    fun `the feature flag menu opens and its list scrolls under the filter`() = assertListScrollsUnderFilter { names ->
        FeatureFlagProviderSelector(
            providersState = FeatureFlagProvidersUiModel.WithContent(providers = names, selected = names.first()),
            onProviderSelected = {},
        )
    }

    @OptIn(ExperimentalTestApi::class)
    private fun assertListScrollsUnderFilter(selector: @Composable (names: List<String>) -> Unit) = runComposeUiTest {
        val names = List(100) { "item $it" }
        setContent { FloconTheme { selector(names) } }

        onNodeWithText(names.first()).performClick()
        onNodeWithText(names.last()).performScrollTo().assertIsDisplayed()

        onNodeWithText("Filter", useUnmergedTree = true).assertIsDisplayed()
    }
}
