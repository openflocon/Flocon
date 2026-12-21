package io.github.openflocon.data.core.featureflags.repository

import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagOverridesLocalDataSource
import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagsLocalDataSource
import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagsRemoteDataSource
import io.github.openflocon.data.core.featureflags.datasource.SelectedFeatureFlagProviderDataSource
import io.github.openflocon.domain.Protocol
import io.github.openflocon.domain.common.DispatcherProvider
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.domain.featureflags.repository.FeatureFlagsRepository
import io.github.openflocon.domain.messages.models.FloconIncomingMessageDomainModel
import io.github.openflocon.domain.messages.repository.MessagesReceiverRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class FeatureFlagsRepositoryImpl(
    private val dispatcherProvider: DispatcherProvider,
    private val featureFlagsLocalDataSource: FeatureFlagsLocalDataSource,
    private val featureFlagOverridesLocalDataSource: FeatureFlagOverridesLocalDataSource,
    private val featureFlagsRemoteDataSource: FeatureFlagsRemoteDataSource,
    private val selectedFeatureFlagProviderDataSource: SelectedFeatureFlagProviderDataSource,
) : FeatureFlagsRepository,
    MessagesReceiverRepository {

    override val pluginName = listOf(Protocol.FromDevice.FeatureFlags.Plugin)

    // a write and the list it sends are atomic: the app always receives the lists in the order of the writes
    private val overridesMutex = Mutex()

    override suspend fun onMessageReceived(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        message: FloconIncomingMessageDomainModel,
    ) {
        withContext(dispatcherProvider.data) {
            when (message.method) {
                Protocol.FromDevice.FeatureFlags.Method.Register -> {
                    featureFlagsRemoteDataSource.getFeatureFlags(message)?.let {
                        featureFlagsLocalDataSource.replace(
                            deviceIdAndPackageName = deviceIdAndPackageName,
                            featureFlags = it,
                        )
                    }
                }
            }
        }
    }

    override suspend fun onDeviceConnected(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        isNewDevice: Boolean,
    ) {
        // the SDK replaces its stored overrides with this list (an empty list clears them)
        overridesMutex.withLock {
            sendOverrides(deviceIdAndPackageName)
        }
    }

    private suspend fun sendOverrides(deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel) {
        featureFlagsRemoteDataSource.setupOverrides(
            deviceIdAndPackageName = deviceIdAndPackageName,
            overrides = featureFlagOverridesLocalDataSource.getAll(deviceIdAndPackageName),
        )
    }

    override fun observeOverrides(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<FeatureFlagOverrideDomainModel>> = featureFlagOverridesLocalDataSource.observe(
        deviceIdAndPackageName = deviceIdAndPackageName,
    ).flowOn(dispatcherProvider.data)

    override suspend fun setOverride(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
        variant: String,
        payload: String?,
    ) {
        withContext(dispatcherProvider.data) {
            overridesMutex.withLock {
                featureFlagOverridesLocalDataSource.upsert(
                    deviceIdAndPackageName = deviceIdAndPackageName,
                    override = FeatureFlagOverrideDomainModel(
                        provider = provider,
                        name = name,
                        variant = variant,
                        payload = payload,
                    ),
                )
                // dropped by the server when the app is not connected: it receives the list on its next connection
                sendOverrides(deviceIdAndPackageName)
            }
        }
    }

    override suspend fun clearOverride(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ) {
        withContext(dispatcherProvider.data) {
            overridesMutex.withLock {
                featureFlagOverridesLocalDataSource.delete(
                    deviceIdAndPackageName = deviceIdAndPackageName,
                    provider = provider,
                    name = name,
                )
                sendOverrides(deviceIdAndPackageName)
            }
        }
    }

    override fun observeFeatureFlags(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        filter: String?,
    ): Flow<List<FeatureFlagDomainModel>> = combine(
        featureFlagsLocalDataSource.observe(
            deviceIdAndPackageName = deviceIdAndPackageName,
            provider = provider,
            filter = filter,
        ),
        featureFlagOverridesLocalDataSource.observe(deviceIdAndPackageName),
    ) { flags, overrides ->
        mergeWithOverrides(flags = flags, overrides = overrides, provider = provider, filter = filter)
    }
        .distinctUntilChanged()
        .flowOn(dispatcherProvider.data)

    override fun observeProviders(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<String>> = combine(
        featureFlagsLocalDataSource.observeProviders(deviceIdAndPackageName = deviceIdAndPackageName),
        featureFlagOverridesLocalDataSource.observe(deviceIdAndPackageName),
    ) { providers, overrides ->
        (providers + overrides.map { it.provider }).distinct().sorted()
    }
        .distinctUntilChanged()
        .flowOn(dispatcherProvider.data)

    override fun observeSelectedProvider(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<String?> = selectedFeatureFlagProviderDataSource.observeSelectedProvider(
        deviceIdAndPackageName = deviceIdAndPackageName,
    ).flowOn(dispatcherProvider.data)

    override suspend fun selectProvider(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
    ) {
        withContext(dispatcherProvider.data) {
            selectedFeatureFlagProviderDataSource.selectProvider(
                deviceIdAndPackageName = deviceIdAndPackageName,
                provider = provider,
            )
        }
    }

    override fun observeFeatureFlag(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ): Flow<FeatureFlagDomainModel?> = combine(
        featureFlagsLocalDataSource.observeFeatureFlag(
            deviceIdAndPackageName = deviceIdAndPackageName,
            provider = provider,
            name = name,
        ),
        featureFlagOverridesLocalDataSource.observe(deviceIdAndPackageName),
    ) { flag, overrides ->
        withOverride(flag = flag, override = overrides.firstOrNull { it.provider == provider && it.name == name })
    }
        .distinctUntilChanged()
        .flowOn(dispatcherProvider.data)

    override suspend fun searchFeatureFlags(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String?,
        filter: String?,
        limit: Int,
    ): List<FeatureFlagDomainModel> = withContext(dispatcherProvider.data) {
        mergeWithOverrides(
            flags = featureFlagsLocalDataSource.search(
                deviceIdAndPackageName = deviceIdAndPackageName,
                provider = provider,
                filter = filter,
                limit = limit,
            ),
            overrides = featureFlagOverridesLocalDataSource.getAll(deviceIdAndPackageName),
            provider = provider,
            filter = filter,
        ).take(limit)
    }

    override suspend fun getFeatureFlag(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ): FeatureFlagDomainModel? = withContext(dispatcherProvider.data) {
        withOverride(
            flag = featureFlagsLocalDataSource.get(
                deviceIdAndPackageName = deviceIdAndPackageName,
                provider = provider,
                name = name,
            ),
            override = featureFlagOverridesLocalDataSource.getAll(deviceIdAndPackageName)
                .firstOrNull { it.provider == provider && it.name == name },
        )
    }

    override suspend fun getProviders(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): List<String> = withContext(dispatcherProvider.data) {
        (
            featureFlagsLocalDataSource.getProviders(deviceIdAndPackageName) +
                featureFlagOverridesLocalDataSource.getAll(deviceIdAndPackageName).map { it.provider }
            ).distinct().sorted()
    }
}

/**
 * Attaches its override to each published flag, and adds the overrides of the flags the app doesn't publish anymore
 * (they stay visible, so they can be reset). Sorted by provider then name.
 */
internal fun mergeWithOverrides(
    flags: List<FeatureFlagDomainModel>,
    overrides: List<FeatureFlagOverrideDomainModel>,
    provider: String?,
    filter: String?,
): List<FeatureFlagDomainModel> {
    val overridesByKey = overrides
        .filter { provider == null || it.provider == provider }
        .associateBy { it.provider to it.name }
    val publishedKeys = flags.mapTo(mutableSetOf()) { it.provider to it.name }
    val published = flags.map { it.copy(override = overridesByKey[it.provider to it.name]) }
    val unpublished = overridesByKey
        .filterKeys { it !in publishedKeys }
        .values
        .filter { it.matches(filter) }
        .map { it.toUnpublishedFlag() }
    return (published + unpublished).sortedWith(compareBy({ it.provider }, { it.name }))
}

internal fun withOverride(
    flag: FeatureFlagDomainModel?,
    override: FeatureFlagOverrideDomainModel?,
): FeatureFlagDomainModel? = when {
    flag != null -> flag.copy(override = override)
    override != null -> override.toUnpublishedFlag()
    else -> null
}

private fun FeatureFlagOverrideDomainModel.matches(filter: String?): Boolean = filter.isNullOrBlank() ||
    name.contains(filter, ignoreCase = true) ||
    variant.contains(filter, ignoreCase = true) ||
    payload?.contains(filter, ignoreCase = true) == true

private fun FeatureFlagOverrideDomainModel.toUnpublishedFlag() = FeatureFlagDomainModel(
    provider = provider,
    name = name,
    state = FeatureFlagStateDomainModel.fromVariant(variant),
    variant = variant,
    payload = payload,
    served = null,
    override = this,
    isPublished = false,
)
