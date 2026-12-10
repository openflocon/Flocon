package io.github.openflocon.domain.featureflags.repository

import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import kotlinx.coroutines.flow.Flow

/**
 * The flags returned here are the flags published by the app, merged with the overrides set from Flocon
 * (see [FeatureFlagDomainModel.override] and [FeatureFlagDomainModel.isPublished]).
 */
interface FeatureFlagsRepository {

    fun observeFeatureFlags(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        filter: String?,
    ): Flow<List<FeatureFlagDomainModel>>

    fun observeFeatureFlag(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ): Flow<FeatureFlagDomainModel?>

    fun observeProviders(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<String>>

    fun observeSelectedProvider(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<String?>

    suspend fun selectProvider(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
    )

    suspend fun searchFeatureFlags(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String?,
        filter: String?,
        limit: Int,
    ): List<FeatureFlagDomainModel>

    suspend fun getFeatureFlag(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ): FeatureFlagDomainModel?

    suspend fun getProviders(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): List<String>

    fun observeOverrides(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<FeatureFlagOverrideDomainModel>>

    /**
     * Saves the override (it replaces the variant and the payload) and sends the complete list of overrides to the app
     */
    suspend fun setOverride(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
        variant: String,
        payload: String?,
    )

    /**
     * Removes the override, the app goes back to the served value. Does nothing when there is no override.
     */
    suspend fun clearOverride(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    )
}
