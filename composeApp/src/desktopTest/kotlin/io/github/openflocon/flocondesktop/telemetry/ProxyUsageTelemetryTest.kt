package io.github.openflocon.flocondesktop.telemetry

import io.github.openflocon.domain.Protocol
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.messages.models.FloconIncomingMessageDomainModel
import io.github.openflocon.domain.telemetry.models.TelemetryLevelDomainModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProxyUsageTelemetryTest {

    @Test
    fun `proxy traffic is counted once per launch after opt-in`() = runBlocking {
        val client = FakeTelemetryRepository(level = null)
        val manager = telemetryManager(client)
        val telemetry = ProxyUsageTelemetry(manager)
        val request = FloconIncomingMessageDomainModel(
            deviceName = "Test device",
            deviceId = "test",
            plugin = Protocol.FromDevice.Network.Plugin,
            body = """{"url":"https://example.com/private"}""",
            method = Protocol.FromDevice.Network.Method.LogNetworkCallRequest,
            appName = "Proxy",
            appPackageName = "flocon.proxy",
            appInstance = 1,
            platform = "android",
            floconVersionOnDevice = "1.0.0",
        )

        suspend fun receive(message: FloconIncomingMessageDomainModel) {
            val id = DeviceIdAndPackageNameDomainModel(message.deviceId, message.appPackageName, message.appInstance)
            telemetry.onMessageReceived(id, message)
        }

        receive(request)
        assertTrue(client.events.isEmpty())

        manager.setLevel(TelemetryLevelDomainModel.Anonymous)
        receive(request.copy(appPackageName = "com.example.app"))
        receive(request.copy(method = Protocol.FromDevice.Network.Method.LogNetworkCallResponse))
        assertTrue(client.events.isEmpty())

        receive(request)
        receive(request.copy(deviceId = "another"))

        assertEquals(
            "feature_used" to mapOf<String, Any>("feature" to "proxy_used", "screen" to "Proxy"),
            client.events.single(),
        )
    }
}
