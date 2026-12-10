package io.github.openflocon.data.core.featureflags

import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagOverridesLocalDataSource
import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagsLocalDataSource
import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagsRemoteDataSource
import io.github.openflocon.data.core.featureflags.datasource.SelectedFeatureFlagProviderDataSource
import io.github.openflocon.data.core.featureflags.repository.FeatureFlagsRepositoryImpl
import io.github.openflocon.domain.common.DispatcherProvider
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagsProviderDomainModel
import io.github.openflocon.domain.messages.models.FloconIncomingMessageDomainModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeatureFlagsRepositoryImplTest {

    private val device = DeviceIdAndPackageNameDomainModel(deviceId = "pixel", packageName = "io.flocon.sample", appInstance = 1L)
    private val otherApp = device.copy(packageName = "io.flocon.other")

    private val darkMode = flag("dark_mode", variant = "on")
    private val shutterSound = flag("shutter-sound-android", variant = "control", payload = "{\"volume\":0.6}")

    private val dispatchers = object : DispatcherProvider {
        override val ui = Dispatchers.Unconfined
        override val viewModel = Dispatchers.Unconfined
        override val domain = Dispatchers.Unconfined
        override val data = Dispatchers.Unconfined
    }

    private val flagsLocal = FakeFlagsLocal(listOf(darkMode, shutterSound))
    private val overridesLocal = FakeOverridesLocal()
    private val remote = FakeRemote()
    private val repository = FeatureFlagsRepositoryImpl(
        dispatcherProvider = dispatchers,
        featureFlagsLocalDataSource = flagsLocal,
        featureFlagOverridesLocalDataSource = overridesLocal,
        featureFlagsRemoteDataSource = remote,
        selectedFeatureFlagProviderDataSource = FakeSelected(),
    )

    @Test
    fun `on connection the complete list is sent, even empty`() = runBlocking {
        repository.onDeviceConnected(device, isNewDevice = true)
        assertEquals(listOf(device to emptyList<FeatureFlagOverrideDomainModel>()), remote.sent)

        repository.setOverride(device, "amplitude", "shutter-sound-android", "treatment", "{\"volume\":0.3}")
        remote.sent.clear()
        repository.onDeviceConnected(device.copy(appInstance = 2L), isNewDevice = false)

        assertEquals(listOf(override("shutter-sound-android", "treatment", "{\"volume\":0.3}")), remote.sent.single().second)
    }

    @Test
    fun `set writes then sends the complete list of the device and app`() = runBlocking {
        repository.setOverride(otherApp, "amplitude", "dark_mode", "off", null)
        repository.setOverride(device, "amplitude", "dark_mode", "off", null)
        repository.setOverride(device, "amplitude", "shutter-sound-android", "treatment", "[1,2]")

        assertEquals(
            listOf(override("dark_mode", "off", null), override("shutter-sound-android", "treatment", "[1,2]")),
            remote.sent.last().second,
        )
        assertEquals(device, remote.sent.last().first)
    }

    @Test
    fun `set replaces the variant and the payload`() = runBlocking {
        repository.setOverride(device, "amplitude", "shutter-sound-android", "treatment", "{\"volume\":0.3}")
        repository.setOverride(device, "amplitude", "shutter-sound-android", "treatment", null)

        assertEquals(listOf(override("shutter-sound-android", "treatment", null)), remote.sent.last().second)
    }

    @Test
    fun `clear removes the override and sends the remaining list, twice is fine`() = runBlocking {
        repository.setOverride(device, "amplitude", "dark_mode", "off", null)
        repository.clearOverride(device, "amplitude", "dark_mode")
        repository.clearOverride(device, "amplitude", "dark_mode")

        assertEquals(emptyList(), remote.sent.last().second)
        assertEquals(3, remote.sent.size)
    }

    @Test
    fun `the flags carry their override`() = runBlocking {
        repository.setOverride(device, "amplitude", "shutter-sound-android", "treatment", "{\"volume\":0.3}")

        val flags = repository.observeFeatureFlags(device, "amplitude", filter = null).first()

        assertNull(flags.first { it.name == "dark_mode" }.override)
        assertEquals(override("shutter-sound-android", "treatment", "{\"volume\":0.3}"), flags.first { it.name == "shutter-sound-android" }.override)
        assertEquals("treatment", repository.getFeatureFlag(device, "amplitude", "shutter-sound-android")!!.override!!.variant)
    }

    @Test
    fun `an override of a flag the app doesn't publish stays visible`() = runBlocking {
        repository.setOverride(device, "amplitude", "removed_flag", "on", "text payload")

        val flags = repository.observeFeatureFlags(device, "amplitude", filter = null).first()
        val removed = flags.first { it.name == "removed_flag" }
        assertFalse(removed.isPublished)
        assertEquals("on", removed.variant)
        assertEquals(FeatureFlagStateDomainModel.On, removed.state)
        assertEquals(listOf("dark_mode", "removed_flag", "shutter-sound-android"), flags.map { it.name })
        assertTrue(flags.first { it.name == "dark_mode" }.isPublished)

        assertEquals("removed_flag", repository.getFeatureFlag(device, "amplitude", "removed_flag")!!.name)
        assertEquals(listOf("removed_flag"), repository.searchFeatureFlags(device, null, "removed", 10).map { it.name })
        assertEquals(emptyList(), repository.observeFeatureFlags(device, "amplitude", filter = "dark").first().filter { !it.isPublished })

        repository.clearOverride(device, "amplitude", "removed_flag")
        assertNull(repository.getFeatureFlag(device, "amplitude", "removed_flag"))
    }

    @Test
    fun `the providers of the overrides are listed`() = runBlocking {
        repository.setOverride(device, "statsig", "promo", "on", null)

        assertEquals(listOf("amplitude", "statsig"), repository.getProviders(device))
        assertEquals(listOf("amplitude", "statsig"), repository.observeProviders(device).first())
    }

    @Test
    fun `search respects the limit`() = runBlocking {
        repository.setOverride(device, "amplitude", "a_unpublished", "on", null)

        assertEquals(listOf("a_unpublished", "dark_mode"), repository.searchFeatureFlags(device, null, null, 2).map { it.name })
    }

    private fun flag(name: String, variant: String, payload: String? = null) = FeatureFlagDomainModel(
        provider = "amplitude",
        name = name,
        state = FeatureFlagStateDomainModel.fromVariant(variant),
        variant = variant,
        payload = payload,
    )

    private fun override(name: String, variant: String, payload: String?) = FeatureFlagOverrideDomainModel(
        provider = "amplitude",
        name = name,
        variant = variant,
        payload = payload,
    )
}

private class FakeFlagsLocal(private val flags: List<FeatureFlagDomainModel>) : FeatureFlagsLocalDataSource {
    override suspend fun replace(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, featureFlags: FeatureFlagsProviderDomainModel) = Unit

    private fun filtered(provider: String?, filter: String?) = flags
        .filter { provider == null || it.provider == provider }
        .filter { filter == null || it.name.contains(filter) || it.variant.contains(filter) || it.payload?.contains(filter) == true }
        .sortedWith(compareBy({ it.provider }, { it.name }))

    override fun observe(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, provider: String, filter: String?): Flow<List<FeatureFlagDomainModel>> = flowOf(filtered(provider, filter))

    override fun observeProviders(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel): Flow<List<String>> = flowOf(flags.map { it.provider }.distinct())

    override fun observeFeatureFlag(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, provider: String, name: String): Flow<FeatureFlagDomainModel?> = flowOf(flags.firstOrNull { it.provider == provider && it.name == name })

    override suspend fun search(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, provider: String?, filter: String?, limit: Int): List<FeatureFlagDomainModel> = filtered(provider, filter).take(limit)

    override suspend fun get(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, provider: String, name: String): FeatureFlagDomainModel? = flags.firstOrNull { it.provider == provider && it.name == name }

    override suspend fun getProviders(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel): List<String> = flags.map { it.provider }.distinct()
}

private class FakeOverridesLocal : FeatureFlagOverridesLocalDataSource {
    // keyed by device id and package name: the overrides don't depend on the app instance
    private val overrides = MutableStateFlow<Map<Pair<String, String>, List<FeatureFlagOverrideDomainModel>>>(emptyMap())

    private val DeviceIdAndPackageNameDomainModel.key get() = deviceId to packageName

    override fun observe(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel): Flow<List<FeatureFlagOverrideDomainModel>> = overrides.map { it[deviceIdAndPackageName.key].orEmpty() }

    override suspend fun getAll(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel): List<FeatureFlagOverrideDomainModel> = overrides.value[deviceIdAndPackageName.key].orEmpty()

    override suspend fun upsert(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, override: FeatureFlagOverrideDomainModel) {
        overrides.update { map ->
            val list = map[deviceIdAndPackageName.key].orEmpty().filterNot { it.provider == override.provider && it.name == override.name } + override
            map + (deviceIdAndPackageName.key to list.sortedWith(compareBy({ it.provider }, { it.name })))
        }
    }

    override suspend fun delete(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, provider: String, name: String) {
        overrides.update { map ->
            map + (deviceIdAndPackageName.key to map[deviceIdAndPackageName.key].orEmpty().filterNot { it.provider == provider && it.name == name })
        }
    }
}

private class FakeRemote : FeatureFlagsRemoteDataSource {
    val sent = mutableListOf<Pair<DeviceIdAndPackageNameDomainModel, List<FeatureFlagOverrideDomainModel>>>()

    override fun getFeatureFlags(message: FloconIncomingMessageDomainModel): FeatureFlagsProviderDomainModel? = null

    override suspend fun setupOverrides(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, overrides: List<FeatureFlagOverrideDomainModel>) {
        sent += deviceIdAndPackageName to overrides
    }
}

private class FakeSelected : SelectedFeatureFlagProviderDataSource {
    override fun observeSelectedProvider(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel): Flow<String?> = flowOf(null)
    override fun selectProvider(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel, provider: String) = Unit
}
