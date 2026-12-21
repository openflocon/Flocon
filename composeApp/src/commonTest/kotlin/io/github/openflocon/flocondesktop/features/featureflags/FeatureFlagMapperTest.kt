package io.github.openflocon.flocondesktop.features.featureflags

import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagServedDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.flocondesktop.features.featureflags.mapper.mapToDetailUi
import io.github.openflocon.flocondesktop.features.featureflags.mapper.mapToOverrideEditor
import io.github.openflocon.flocondesktop.features.featureflags.mapper.mapToUi
import io.github.openflocon.flocondesktop.features.featureflags.mapper.payloadOrNull
import io.github.openflocon.flocondesktop.features.featureflags.model.FeatureFlagOverrideEditorUiModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeatureFlagMapperTest {

    private val served = FeatureFlagServedDomainModel(FeatureFlagStateDomainModel.Custom, "control", "{\"volume\":0.6}")
    private val flag = FeatureFlagDomainModel(
        provider = "amplitude",
        name = "shutter-sound-android",
        state = FeatureFlagStateDomainModel.Custom,
        variant = "control",
        payload = "{\"volume\":0.6}",
        served = served,
    )

    @Test
    fun `the editor is prefilled from the effective value`() {
        assertEquals(FeatureFlagOverrideEditorUiModel(variant = "control", payload = "{\"volume\":0.6}"), flag.mapToOverrideEditor())
    }

    @Test
    fun `the editor is prefilled from the override before the app publishes it again`() {
        val overridden = flag.copy(override = FeatureFlagOverrideDomainModel("amplitude", "shutter-sound-android", "treatment", null))

        assertEquals(FeatureFlagOverrideEditorUiModel(variant = "treatment", payload = ""), overridden.mapToOverrideEditor())
    }

    @Test
    fun `an empty payload means no payload, other texts are kept raw`() {
        assertNull(FeatureFlagOverrideEditorUiModel("on", "").payloadOrNull())
        assertEquals(" [1, 2] ", FeatureFlagOverrideEditorUiModel("on", " [1, 2] ").payloadOrNull())
        assertFalse(FeatureFlagOverrideEditorUiModel(" ", "x").canApply)
    }

    @Test
    fun `the detail shows the served, override and effective values`() {
        val detail = flag.copy(
            variant = "treatment",
            payload = "{\"volume\":0.3}",
            override = FeatureFlagOverrideDomainModel("amplitude", "shutter-sound-android", "treatment", "{\"volume\":0.3}"),
        ).mapToDetailUi()

        assertEquals("treatment", detail.effective.variant)
        assertEquals("control", detail.served!!.variant)
        assertEquals("{\"volume\":0.3}", detail.override!!.rawPayload)
        assertTrue(detail.override!!.isJsonPayload)
    }

    @Test
    fun `the row shows the override badge`() {
        assertFalse(flag.mapToUi().isOverridden)
        val row = flag.copy(
            override = FeatureFlagOverrideDomainModel("amplitude", "shutter-sound-android", "on", null),
            isPublished = false,
        ).mapToUi()
        assertTrue(row.isOverridden)
        assertFalse(row.isPublished)
    }
}
