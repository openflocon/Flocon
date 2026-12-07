package io.github.openflocon.data.local.featureflags.datasource

import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagOverridesLocalDataSource
import io.github.openflocon.data.local.featureflags.dao.FeatureFlagOverrideDao
import io.github.openflocon.data.local.featureflags.models.FeatureFlagOverrideEntity
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class FeatureFlagOverridesLocalDataSourceRoom(
    private val featureFlagOverrideDao: FeatureFlagOverrideDao,
) : FeatureFlagOverridesLocalDataSource {

    override fun observe(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<FeatureFlagOverrideDomainModel>> = featureFlagOverrideDao.observe(
        deviceId = deviceIdAndPackageName.deviceId,
        packageName = deviceIdAndPackageName.packageName,
    )
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()

    override suspend fun getAll(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): List<FeatureFlagOverrideDomainModel> = featureFlagOverrideDao.getAll(
        deviceId = deviceIdAndPackageName.deviceId,
        packageName = deviceIdAndPackageName.packageName,
    ).map { it.toDomain() }

    override suspend fun upsert(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        override: FeatureFlagOverrideDomainModel,
    ) {
        featureFlagOverrideDao.upsert(
            FeatureFlagOverrideEntity(
                deviceId = deviceIdAndPackageName.deviceId,
                packageName = deviceIdAndPackageName.packageName,
                provider = override.provider,
                name = override.name,
                variant = override.variant,
                payload = override.payload,
            ),
        )
    }

    override suspend fun delete(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ) {
        featureFlagOverrideDao.delete(
            deviceId = deviceIdAndPackageName.deviceId,
            packageName = deviceIdAndPackageName.packageName,
            provider = provider,
            name = name,
        )
    }
}

private fun FeatureFlagOverrideEntity.toDomain() = FeatureFlagOverrideDomainModel(
    provider = provider,
    name = name,
    variant = variant,
    payload = payload,
)
