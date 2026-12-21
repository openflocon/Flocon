package io.github.openflocon.data.core.featureflags.datasource

import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import kotlinx.coroutines.flow.Flow

/**
 * The overrides of a device / app (whatever its app instance): the source of truth sent to the SDK.
 */
interface FeatureFlagOverridesLocalDataSource {

    fun observe(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<FeatureFlagOverrideDomainModel>>

    suspend fun getAll(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): List<FeatureFlagOverrideDomainModel>

    suspend fun upsert(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        override: FeatureFlagOverrideDomainModel,
    )

    suspend fun delete(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    )
}
