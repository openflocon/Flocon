package com.flocon.data.remote.featureflags.datasource

import com.flocon.data.remote.models.FloconDeviceIdAndPackageNameDataModel
import com.flocon.data.remote.models.FloconIncomingMessageDataModel
import com.flocon.data.remote.models.FloconOutgoingMessageDataModel
import com.flocon.data.remote.server.Server
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagServedDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.domain.messages.models.FloconIncomingMessageDomainModel
import io.github.openflocon.domain.messages.models.FloconReceivedFileDomainModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FeatureFlagsRemoteDataSourceImplTest {

    private val sentMessages = mutableListOf<Pair<FloconDeviceIdAndPackageNameDataModel, FloconOutgoingMessageDataModel>>()

    private val server = object : Server {
        override fun startWebsocket(port: Int) = Unit
        override fun starHttp(port: Int) = Unit
        override fun stop() = Unit
        override val receivedMessages: Flow<FloconIncomingMessageDataModel> = emptyFlow()
        override suspend fun sendMessageToClient(
            deviceIdAndPackageName: FloconDeviceIdAndPackageNameDataModel,
            message: FloconOutgoingMessageDataModel,
        ) {
            sentMessages += deviceIdAndPackageName to message
        }

        override val activeDevices: Flow<Set<FloconDeviceIdAndPackageNameDataModel>> = emptyFlow()
        override val receivedFiles: Flow<FloconReceivedFileDomainModel> = emptyFlow()
    }

    // the decoder injected by data/remote/DI.kt
    private val dataSource = FeatureFlagsRemoteDataSourceImpl(server = server, json = Json { ignoreUnknownKeys = true })

    private fun register(body: String) = FloconIncomingMessageDomainModel(
        deviceName = "Pixel 9",
        deviceId = "pixel",
        plugin = "feature_flags",
        body = body,
        method = "register",
        appName = "Sample",
        appPackageName = "io.flocon.sample",
        appInstance = 1L,
        platform = "android",
        floconVersionOnDevice = "1.0.0",
    )

    @Test
    fun `a register without served is decoded as before`() {
        val result = dataSource.getFeatureFlags(
            register("""{"provider":"firebase","flags":[{"name":"dark_mode","state":"on","variant":"on"}]}"""),
        )!!

        val flag = result.flags.single()
        assertEquals("dark_mode", flag.name)
        assertEquals(FeatureFlagStateDomainModel.On, flag.state)
        assertNull(flag.payload)
        assertNull(flag.served)
    }

    @Test
    fun `a register with served keeps the effective value in the historical fields`() {
        val result = dataSource.getFeatureFlags(
            register(
                """
                {"provider":"amplitude","flags":[{
                    "name":"shutter-sound-android","state":"custom","variant":"treatment","payload":"{\"volume\":0.3}",
                    "served":{"state":"custom","variant":"control","payload":"{\"volume\":0.6}","unknownField":1}
                }],"unknownTopLevel":true}
                """.trimIndent(),
            ),
        )!!

        val flag = result.flags.single()
        assertEquals("amplitude", flag.provider)
        assertEquals("treatment", flag.variant)
        assertEquals("{\"volume\":0.3}", flag.payload)
        assertEquals(
            FeatureFlagServedDomainModel(state = FeatureFlagStateDomainModel.Custom, variant = "control", payload = "{\"volume\":0.6}"),
            flag.served,
        )
    }

    @Test
    fun `setupOverrides sends the complete list with the raw payloads`() = runBlocking {
        dataSource.setupOverrides(
            deviceIdAndPackageName = DeviceIdAndPackageNameDomainModel(deviceId = "pixel", packageName = "io.flocon.sample", appInstance = 1L),
            overrides = listOf(
                FeatureFlagOverrideDomainModel(provider = "amplitude", name = "shutter-sound-android", variant = "treatment", payload = "{\"volume\":0.3}"),
                FeatureFlagOverrideDomainModel(provider = "amplitude", name = "dark_mode", variant = "on", payload = null),
            ),
        )

        val (target, message) = sentMessages.single()
        assertEquals("pixel", target.deviceId)
        assertEquals("io.flocon.sample", target.packageName)
        assertEquals("feature_flags", message.plugin)
        assertEquals("setup_overrides", message.method)
        val overrides = Json.parseToJsonElement(message.body).jsonObject["overrides"]!!.jsonArray.map { it.jsonObject }
        assertEquals("shutter-sound-android", overrides[0]["name"]!!.jsonPrimitive.content)
        assertEquals("{\"volume\":0.3}", overrides[0]["payload"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, overrides[1]["payload"])
    }

    @Test
    fun `setupOverrides with no override sends an empty list`() = runBlocking {
        dataSource.setupOverrides(
            deviceIdAndPackageName = DeviceIdAndPackageNameDomainModel(deviceId = "pixel", packageName = "io.flocon.sample", appInstance = 1L),
            overrides = emptyList(),
        )

        assertEquals("""{"overrides":[]}""", sentMessages.single().second.body)
    }
}
