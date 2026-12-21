package io.github.openflocon.mcp.featureflags

import kotlinx.serialization.Serializable

@Serializable
internal data class FeatureFlagsMcpResult(
    val deviceId: String,
    val packageName: String,
    val providers: List<String>,
    val flags: List<FeatureFlagMcpModel>,
    val hasMore: Boolean,
)

@Serializable
internal data class FeatureFlagMcpResult(
    val deviceId: String,
    val packageName: String,
    val flag: FeatureFlagMcpModel,
)

@Serializable
internal data class FeatureFlagMcpModel(
    val provider: String,
    val name: String,
    /** "on", "off" or "custom" (an experiment arm, a value...) */
    val state: String,
    /** the effective variant, with the override applied */
    val variant: String,
    val payload: String? = null,
    /** true when [payload] was shortened, use get_feature_flag to read it fully */
    val payloadTruncated: Boolean = false,
    /** the value served by the provider before the override (only sent by the SDKs that support overrides) */
    val served: FeatureFlagValueMcpModel? = null,
    /** the override set from Flocon, stored and applied by the app */
    val override: FeatureFlagValueMcpModel? = null,
    /** false when the app doesn't publish this flag anymore: it is only listed for its override */
    val published: Boolean = true,
)

@Serializable
internal data class FeatureFlagValueMcpModel(
    val variant: String,
    val payload: String? = null,
    val payloadTruncated: Boolean = false,
    /** "on", "off" or "custom", for the served value */
    val state: String? = null,
)

@Serializable
internal data class FeatureFlagOverrideMcpResult(
    val deviceId: String,
    val packageName: String,
    val provider: String,
    val name: String,
    /** the override now stored, null after a clear */
    val override: FeatureFlagValueMcpModel?,
    /** the flag as the app last published it (the effective value changes once the app registers its flags again) */
    val flag: FeatureFlagMcpModel?,
    val message: String,
)
