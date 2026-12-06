package io.github.openflocon.domain.proxy.models

import io.github.openflocon.domain.device.models.DeviceId
import io.github.openflocon.domain.network.models.MockNetworkDomainModel

const val PROXY_APP_PACKAGE_NAME = "flocon.proxy"

data class ProxyNetworkMockDomainModel(
    // Null for a shared mock that applies to all devices.
    val deviceId: DeviceId?,
    val mock: MockNetworkDomainModel,
)
