package io.github.openflocon.flocondesktop.telemetry

import io.github.openflocon.domain.Protocol
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.messages.models.FloconIncomingMessageDomainModel
import io.github.openflocon.domain.messages.repository.MessagesReceiverRepository

internal class ProxyUsageTelemetry(
    private val telemetryManager: TelemetryManager,
) : MessagesReceiverRepository {

    override val pluginName = listOf(Protocol.FromDevice.Network.Plugin)

    override suspend fun onMessageReceived(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        message: FloconIncomingMessageDomainModel,
    ) {
        if (message.appPackageName != "flocon.proxy") return
        if (message.method != Protocol.FromDevice.Network.Method.LogNetworkCallRequest) return

        telemetryManager.featureUsed(TelemetryFeature.ProxyUsed)
    }

    override suspend fun onDeviceConnected(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        isNewDevice: Boolean,
    ) = Unit
}
