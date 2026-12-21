package com.flocon.data.remote.featureflags.model

import kotlinx.serialization.Serializable

@Serializable
data class FeatureFlagsDataModel(
    val provider: String,
    val flags: List<FeatureFlagDataModel> = emptyList(),
)

/** [state], [variant] and [payload] are the effective value (with the override applied) */
@Serializable
data class FeatureFlagDataModel(
    val name: String,
    val state: String, // "on", "off" or "custom"
    val variant: String,
    val payload: String? = null,
    // the value served before the override, only sent by the SDKs that support overrides
    val served: FeatureFlagServedDataModel? = null,
)

@Serializable
data class FeatureFlagServedDataModel(
    val state: String, // "on", "off" or "custom"
    val variant: String,
    val payload: String? = null,
)

/** Body of `setup_overrides`: the complete list of the overrides of the device / app */
@Serializable
data class FeatureFlagOverridesDataModel(
    val overrides: List<FeatureFlagOverrideDataModel>,
)

@Serializable
data class FeatureFlagOverrideDataModel(
    val provider: String,
    val name: String,
    val variant: String,
    val payload: String?, // raw string, always sent (null = no payload)
)
