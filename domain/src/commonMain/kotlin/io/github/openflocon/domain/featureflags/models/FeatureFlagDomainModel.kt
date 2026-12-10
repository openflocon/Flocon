package io.github.openflocon.domain.featureflags.models

/**
 * A flag of the app: [state], [variant] and [payload] are the effective value, as the app evaluates it.
 */
data class FeatureFlagDomainModel(
    val provider: String,
    val name: String,
    val state: FeatureFlagStateDomainModel,
    val variant: String,
    val payload: String?,
    /** the value served by the provider before the override, sent by the SDKs that support overrides */
    val served: FeatureFlagServedDomainModel? = null,
    /** the override set from Flocon for this flag */
    val override: FeatureFlagOverrideDomainModel? = null,
    /**
     * false when the app doesn't publish this flag anymore but it still has an override:
     * the effective value is then the override, not a value confirmed by the app.
     */
    val isPublished: Boolean = true,
)

data class FeatureFlagServedDomainModel(
    val state: FeatureFlagStateDomainModel,
    val variant: String,
    val payload: String?,
)

/**
 * A value forced from Flocon. The SDK stores the overrides of a device / app and applies them,
 * even after a restart with Flocon closed. [payload] is a raw string, never rewritten.
 */
data class FeatureFlagOverrideDomainModel(
    val provider: String,
    val name: String,
    val variant: String,
    val payload: String?,
)

enum class FeatureFlagStateDomainModel(val names: Set<String>) {
    On(setOf("on", "treatment")),
    Off(setOf("off", "control")),
    Custom(emptySet()), // an experiment arm, a value...
    ;

    companion object {
        fun fromVariant(variant: String): FeatureFlagStateDomainModel = entries.firstOrNull { variant.lowercase() in it.names } ?: Custom
    }
}

data class FeatureFlagsProviderDomainModel(
    val provider: String,
    val flags: List<FeatureFlagDomainModel>,
)
