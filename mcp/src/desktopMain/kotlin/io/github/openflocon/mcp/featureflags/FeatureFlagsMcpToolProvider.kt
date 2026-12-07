package io.github.openflocon.mcp.featureflags

import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.repository.FeatureFlagsRepository
import io.github.openflocon.mcp.McpTargetResolver
import io.github.openflocon.mcp.McpToolException
import io.github.openflocon.mcp.McpToolProvider
import io.github.openflocon.mcp.McpToolServer
import io.github.openflocon.mcp.addTypedTool
import io.github.openflocon.mcp.readOnlyToolAnnotations
import io.github.openflocon.mcp.writeToolAnnotations

private const val LIST_PAYLOAD_MAX_LENGTH = 200

internal class FeatureFlagsMcpToolProvider(
    private val featureFlagsRepository: FeatureFlagsRepository,
    private val targetResolver: McpTargetResolver,
) : McpToolProvider {

    override fun register(server: McpToolServer) {
        server.addTypedTool(
            name = "list_feature_flags",
            title = "List feature flags",
            description = "Lists the feature flags registered by the mobile app, with their provider (firebase, statsig...), " +
                "their state (on, off or custom), their evaluated variant and a preview of their payload. Can be filtered by provider and by a text " +
                "in the name, variant or payload. Each flag tells its override and its served value when it has one. Read only.",
            annotations = readOnlyToolAnnotations,
            handler = ::listFeatureFlags,
        )

        server.addTypedTool(
            name = "get_feature_flag",
            title = "Get a feature flag",
            description = "Returns a feature flag of the mobile app with its state, its variant and its full payload (often json), " +
                "the value served by the provider before the override (served, sent by the SDKs that support overrides) " +
                "and the override set from Flocon (override).",
            annotations = readOnlyToolAnnotations,
            handler = ::getFeatureFlag,
        )

        server.addTypedTool(
            name = "set_feature_flag_override",
            title = "Override a feature flag",
            description = "Forces the variant and the payload of a feature flag in the mobile app. The app stores the override " +
                "and applies it before evaluating its flags, even after a restart with Flocon closed (it needs an SDK with overrides enabled " +
                "for this provider). The override replaces both the variant and the payload: read the flag with get_feature_flag first, " +
                "find how the app parses this payload, keep the fields you don't change, then read the flag again to check the effective value.",
            annotations = writeToolAnnotations(destructive = false, idempotent = true),
            handler = ::setFeatureFlagOverride,
        )

        server.addTypedTool(
            name = "clear_feature_flag_override",
            title = "Reset a feature flag override",
            description = "Removes the override of a feature flag: the app goes back to the value served by the provider. " +
                "Succeeds even when the flag has no override.",
            annotations = writeToolAnnotations(destructive = true, idempotent = true),
            handler = ::clearFeatureFlagOverride,
        )
    }

    private suspend fun listFeatureFlags(input: ListFeatureFlagsInput): FeatureFlagsMcpResult {
        if (input.limit !in 1..FEATURE_FLAGS_MAX_LIMIT) {
            throw McpToolException("limit must be between 1 and $FEATURE_FLAGS_MAX_LIMIT")
        }
        val target = targetResolver.resolve(input)
        val flags = featureFlagsRepository.searchFeatureFlags(
            deviceIdAndPackageName = target,
            provider = input.provider?.takeIf { it.isNotBlank() },
            filter = input.query?.takeIf { it.isNotBlank() },
            limit = input.limit + 1,
        )
        return FeatureFlagsMcpResult(
            deviceId = target.deviceId,
            packageName = target.packageName,
            providers = featureFlagsRepository.getProviders(target),
            flags = flags.take(input.limit).map { it.toMcp(truncatePayload = true) },
            hasMore = flags.size > input.limit,
        )
    }

    private suspend fun getFeatureFlag(input: GetFeatureFlagInput): FeatureFlagMcpResult {
        val target = targetResolver.resolve(input)
        val flag = featureFlagsRepository.getFeatureFlag(
            deviceIdAndPackageName = target,
            provider = input.provider,
            name = input.name,
        ) ?: throw McpToolException("Feature flag \"${input.name}\" of provider \"${input.provider}\" not found, see list_feature_flags")

        return FeatureFlagMcpResult(
            deviceId = target.deviceId,
            packageName = target.packageName,
            flag = flag.toMcp(truncatePayload = false),
        )
    }

    private suspend fun setFeatureFlagOverride(input: SetFeatureFlagOverrideInput): FeatureFlagOverrideMcpResult {
        if (input.variant.isBlank()) {
            throw McpToolException("variant can't be blank")
        }
        val target = targetResolver.resolve(input)
        // a typo would create an override nobody reads: the flag must be published by the app (or already overridden)
        featureFlagsRepository.getFeatureFlag(deviceIdAndPackageName = target, provider = input.provider, name = input.name)
            ?: throw McpToolException("Feature flag \"${input.name}\" of provider \"${input.provider}\" not found, see list_feature_flags")
        featureFlagsRepository.setOverride(
            deviceIdAndPackageName = target,
            provider = input.provider,
            name = input.name,
            variant = input.variant,
            payload = input.payload,
        )
        val flag = featureFlagsRepository.getFeatureFlag(deviceIdAndPackageName = target, provider = input.provider, name = input.name)
        return FeatureFlagOverrideMcpResult(
            deviceId = target.deviceId,
            packageName = target.packageName,
            provider = input.provider,
            name = input.name,
            override = flag?.override?.let { valueToMcp(variant = it.variant, payload = it.payload, truncatePayload = false) },
            flag = flag?.takeIf { it.isPublished }?.toMcp(truncatePayload = false),
            message = "Override saved and sent to the app (it receives it on its next connection if it is not connected). " +
                "The effective value changes when the app registers its flags again: read it back with get_feature_flag.",
        )
    }

    private suspend fun clearFeatureFlagOverride(input: ClearFeatureFlagOverrideInput): FeatureFlagOverrideMcpResult {
        val target = targetResolver.resolve(input)
        featureFlagsRepository.clearOverride(
            deviceIdAndPackageName = target,
            provider = input.provider,
            name = input.name,
        )
        val flag = featureFlagsRepository.getFeatureFlag(deviceIdAndPackageName = target, provider = input.provider, name = input.name)
        return FeatureFlagOverrideMcpResult(
            deviceId = target.deviceId,
            packageName = target.packageName,
            provider = input.provider,
            name = input.name,
            override = null,
            flag = flag?.toMcp(truncatePayload = false),
            message = "No override anymore: the app goes back to the served value when it applies the list of overrides.",
        )
    }

    private fun FeatureFlagDomainModel.toMcp(truncatePayload: Boolean): FeatureFlagMcpModel {
        val effective = valueToMcp(variant = variant, payload = payload, truncatePayload = truncatePayload)
        return FeatureFlagMcpModel(
            provider = provider,
            name = name,
            state = state.name.lowercase(),
            variant = variant,
            payload = effective.payload,
            payloadTruncated = effective.payloadTruncated,
            served = served?.let {
                valueToMcp(variant = it.variant, payload = it.payload, truncatePayload = truncatePayload).copy(state = it.state.name.lowercase())
            },
            override = override?.let { valueToMcp(variant = it.variant, payload = it.payload, truncatePayload = truncatePayload) },
            published = isPublished,
        )
    }

    private fun valueToMcp(variant: String, payload: String?, truncatePayload: Boolean): FeatureFlagValueMcpModel {
        val truncated = truncatePayload && payload != null && payload.length > LIST_PAYLOAD_MAX_LENGTH
        return FeatureFlagValueMcpModel(
            variant = variant,
            payload = if (truncated) payload.take(LIST_PAYLOAD_MAX_LENGTH) else payload,
            payloadTruncated = truncated,
        )
    }
}
