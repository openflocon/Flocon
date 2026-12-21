package io.github.openflocon.domain.featureflags.usecase

import io.github.openflocon.domain.device.usecase.GetCurrentDeviceIdAndPackageNameUseCase
import io.github.openflocon.domain.featureflags.repository.FeatureFlagsRepository

class ClearCurrentDeviceFeatureFlagOverrideUseCase(
    private val getCurrentDeviceIdAndPackageNameUseCase: GetCurrentDeviceIdAndPackageNameUseCase,
    private val featureFlagsRepository: FeatureFlagsRepository,
) {
    suspend operator fun invoke(
        provider: String,
        name: String,
    ) {
        val deviceIdAndPackageName = getCurrentDeviceIdAndPackageNameUseCase() ?: return
        featureFlagsRepository.clearOverride(
            deviceIdAndPackageName = deviceIdAndPackageName,
            provider = provider,
            name = name,
        )
    }
}
