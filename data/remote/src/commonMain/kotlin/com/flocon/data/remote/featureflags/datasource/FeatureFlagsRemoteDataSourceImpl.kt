package com.flocon.data.remote.featureflags.datasource

import com.flocon.data.remote.featureflags.model.FeatureFlagOverrideDataModel
import com.flocon.data.remote.featureflags.model.FeatureFlagOverridesDataModel
import com.flocon.data.remote.featureflags.model.FeatureFlagsDataModel
import com.flocon.data.remote.models.FloconOutgoingMessageDataModel
import com.flocon.data.remote.models.toRemote
import com.flocon.data.remote.server.Server
import io.github.openflocon.data.core.featureflags.datasource.FeatureFlagsRemoteDataSource
import io.github.openflocon.domain.Protocol
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagServedDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagsProviderDomainModel
import io.github.openflocon.domain.messages.models.FloconIncomingMessageDomainModel
import kotlinx.serialization.json.Json

class FeatureFlagsRemoteDataSourceImpl(
    private val server: Server,
    private val json: Json,
) : FeatureFlagsRemoteDataSource {

    override fun getFeatureFlags(message: FloconIncomingMessageDomainModel): FeatureFlagsProviderDomainModel? = try {
        json.decodeFromString<FeatureFlagsDataModel>(message.body).toDomain()
    } catch (t: Throwable) {
        t.printStackTrace()
        null
    }

    override suspend fun setupOverrides(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        overrides: List<FeatureFlagOverrideDomainModel>,
    ) {
        server.sendMessageToClient(
            deviceIdAndPackageName = deviceIdAndPackageName.toRemote(),
            message = FloconOutgoingMessageDataModel(
                plugin = Protocol.ToDevice.FeatureFlags.Plugin,
                method = Protocol.ToDevice.FeatureFlags.Method.SetupOverrides,
                body = encodeOverrides(overrides),
            ),
        )
    }
}

internal fun encodeOverrides(overrides: List<FeatureFlagOverrideDomainModel>): String = Json.encodeToString(
    FeatureFlagOverridesDataModel(
        overrides = overrides.map {
            FeatureFlagOverrideDataModel(
                provider = it.provider,
                name = it.name,
                variant = it.variant,
                payload = it.payload,
            )
        },
    ),
)

internal fun FeatureFlagsDataModel.toDomain() = FeatureFlagsProviderDomainModel(
    provider = provider,
    flags = flags.map {
        FeatureFlagDomainModel(
            provider = provider,
            name = it.name,
            state = stateToDomain(it.state),
            variant = it.variant,
            payload = it.payload,
            served = it.served?.let { served ->
                FeatureFlagServedDomainModel(
                    state = stateToDomain(served.state),
                    variant = served.variant,
                    payload = served.payload,
                )
            },
        )
    },
)

private fun stateToDomain(state: String) = when (state.lowercase()) {
    "on" -> FeatureFlagStateDomainModel.On
    "off" -> FeatureFlagStateDomainModel.Off
    else -> FeatureFlagStateDomainModel.Custom
}
