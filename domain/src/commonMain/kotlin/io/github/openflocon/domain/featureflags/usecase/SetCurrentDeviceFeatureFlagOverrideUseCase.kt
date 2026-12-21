package io.github.openflocon.domain.featureflags.usecase

import io.github.openflocon.domain.device.usecase.GetCurrentDeviceIdAndPackageNameUseCase
import io.github.openflocon.domain.featureflags.repository.FeatureFlagsRepository

class SetCurrentDeviceFeatureFlagOverrideUseCase(
    private val getCurrentDeviceIdAndPackageNameUseCase: GetCurrentDeviceIdAndPackageNameUseCase,
    private val featureFlagsRepository: FeatureFlagsRepository,
) {
    suspend operator fun invoke(
        provider: String,
        name: String,
        variant: String,
        payload: String?,
    ) {
        val deviceIdAndPackageName = getCurrentDeviceIdAndPackageNameUseCase() ?: return
        featureFlagsRepository.setOverride(
            deviceIdAndPackageName = deviceIdAndPackageName,
            provider = provider,
            name = name,
            variant = variant,
            payload = payload,
        )
    }
}
