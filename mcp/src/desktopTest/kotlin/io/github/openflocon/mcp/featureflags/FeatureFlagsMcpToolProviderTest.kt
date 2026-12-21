package io.github.openflocon.mcp.featureflags

import io.github.openflocon.domain.device.models.DeviceDomainModel
import io.github.openflocon.domain.device.models.DeviceIdAndPackageNameDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagOverrideDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagServedDomainModel
import io.github.openflocon.domain.featureflags.models.FeatureFlagStateDomainModel
import io.github.openflocon.domain.featureflags.repository.FeatureFlagsRepository
import io.github.openflocon.mcp.FakeDevicesRepository
import io.github.openflocon.mcp.McpTestServer
import io.github.openflocon.mcp.app
import io.github.openflocon.mcp.json
import io.github.openflocon.mcp.targetResolver
import io.github.openflocon.mcp.text
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeatureFlagsMcpToolProviderTest {

    private val pixel = DeviceDomainModel(deviceId = "pixel", deviceName = "Pixel 9", platform = "android")
    private val devicesRepository = FakeDevicesRepository(
        devicesWithApps = mapOf(pixel to listOf(app("io.flocon.sample"))),
        currentDeviceIdValue = "pixel",
        selectedApps = mapOf("pixel" to "io.flocon.sample"),
    )
    private val longPayload = "{\"value\":\"" + "x".repeat(300) + "\"}"
    private val featureFlagsRepository = FakeFeatureFlagsRepository(
        publishedFlags = listOf(
            FeatureFlagDomainModel(provider = "firebase", name = "dark_mode", state = FeatureFlagStateDomainModel.On, variant = "on", payload = null),
            FeatureFlagDomainModel(provider = "firebase", name = "new_checkout", state = FeatureFlagStateDomainModel.Custom, variant = "treatment", payload = longPayload),
            FeatureFlagDomainModel(
                provider = "statsig",
                name = "search_ranking",
                state = FeatureFlagStateDomainModel.Off,
                variant = "variant_b",
                payload = "{\"algorithm\":\"bm25\"}",
                served = FeatureFlagServedDomainModel(state = FeatureFlagStateDomainModel.Off, variant = "variant_a", payload = null),
            ),
        ),
    )

    private val server = McpTestServer(
        toolProviders = listOf(
            FeatureFlagsMcpToolProvider(
                featureFlagsRepository = featureFlagsRepository,
                targetResolver = targetResolver(devicesRepository),
            ),
        ),
    )

    @BeforeTest
    fun setUp() = runBlocking { server.start() }

    @AfterTest
    fun tearDown() = runBlocking { server.stop() }

    @Test
    fun `the read tools are read only, the override tools idempotent writes`() = runBlocking {
        val tools = server.listTools().associateBy { it.name }

        assertEquals(
            setOf("list_feature_flags", "get_feature_flag", "set_feature_flag_override", "clear_feature_flag_override"),
            tools.keys,
        )
        assertEquals(true, tools["list_feature_flags"]!!.annotations?.readOnlyHint)
        assertEquals(true, tools["get_feature_flag"]!!.annotations?.readOnlyHint)
        listOf("set_feature_flag_override", "clear_feature_flag_override").forEach {
            assertEquals(false, tools[it]!!.annotations?.readOnlyHint)
            assertEquals(true, tools[it]!!.annotations?.idempotentHint)
        }
    }

    private suspend fun setOverride(payload: Any?, withPayload: Boolean = true) = server.callTool(
        "set_feature_flag_override",
        buildMap {
            put("provider", "firebase")
            put("name", "new_checkout")
            put("variant", "control")
            if (withPayload) put("payload", payload)
        },
    )

    @Test
    fun `set_feature_flag_override stores the raw payloads`() = runBlocking {
        listOf("{\"volume\":0.3}", "[1,2,3]", "plain text", "").forEach { payload ->
            val result = setOverride(payload).json()

            assertEquals(payload, result["override"]!!.jsonObject["payload"]!!.jsonPrimitive.content)
            assertEquals(payload, featureFlagsRepository.overrides.getValue("firebase" to "new_checkout").payload)
            assertEquals("pixel", result["deviceId"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun `set_feature_flag_override without payload or with a null payload stores no payload`() = runBlocking {
        val omitted = setOverride(payload = null, withPayload = false).json()
        assertNull(omitted["override"]!!.jsonObject["payload"])
        assertNull(featureFlagsRepository.overrides.getValue("firebase" to "new_checkout").payload)

        setOverride(payload = "x")
        setOverride(payload = null)
        assertNull(featureFlagsRepository.overrides.getValue("firebase" to "new_checkout").payload)
        assertEquals("control", featureFlagsRepository.overrides.getValue("firebase" to "new_checkout").variant)
    }

    @Test
    fun `set_feature_flag_override targets the device and app`() = runBlocking {
        setOverride(payload = "{}")

        assertEquals(DeviceIdAndPackageNameDomainModel("pixel", "io.flocon.sample", featureFlagsRepository.targets.single().appInstance), featureFlagsRepository.targets.single())
    }

    @Test
    fun `set_feature_flag_override on an unknown flag or with a blank variant is an error`() = runBlocking {
        val unknown = server.callTool("set_feature_flag_override", mapOf("provider" to "firebase", "name" to "nope", "variant" to "on"))
        assertEquals(true, unknown.isError)
        assertTrue(unknown.text().contains("nope"))

        val blank = server.callTool("set_feature_flag_override", mapOf("provider" to "firebase", "name" to "new_checkout", "variant" to " "))
        assertEquals(true, blank.isError)
        assertTrue(featureFlagsRepository.overrides.isEmpty())
    }

    @Test
    fun `get_feature_flag exposes the override and the served value`() = runBlocking {
        setOverride(payload = "{\"a\":1}")

        val flag = server.callTool("get_feature_flag", mapOf("provider" to "statsig", "name" to "search_ranking")).json()["flag"]!!.jsonObject
        assertEquals("variant_a", flag["served"]!!.jsonObject["variant"]!!.jsonPrimitive.content)
        assertEquals("off", flag["served"]!!.jsonObject["state"]!!.jsonPrimitive.content)
        assertNull(flag["override"])

        val overridden = server.callTool("get_feature_flag", mapOf("provider" to "firebase", "name" to "new_checkout")).json()["flag"]!!.jsonObject
        assertEquals("control", overridden["override"]!!.jsonObject["variant"]!!.jsonPrimitive.content)
        assertEquals("{\"a\":1}", overridden["override"]!!.jsonObject["payload"]!!.jsonPrimitive.content)
        assertEquals(true, overridden["published"]!!.jsonPrimitive.boolean)

        val listed = server.callTool("list_feature_flags").json()["flags"]!!.jsonArray.map { it.jsonObject }
        assertEquals("control", listed.first { it["name"]!!.jsonPrimitive.content == "new_checkout" }["override"]!!.jsonObject["variant"]!!.jsonPrimitive.content)
    }

    @Test
    fun `clear_feature_flag_override removes the override and can be repeated`() = runBlocking {
        setOverride(payload = "{}")

        val first = server.callTool("clear_feature_flag_override", mapOf("provider" to "firebase", "name" to "new_checkout"))
        val second = server.callTool("clear_feature_flag_override", mapOf("provider" to "firebase", "name" to "new_checkout"))

        assertEquals(false, first.isError)
        assertEquals(false, second.isError)
        assertTrue(featureFlagsRepository.overrides.isEmpty())
        assertNull(second.json()["override"])
        assertEquals("new_checkout", second.json()["flag"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `list_feature_flags returns the flags, the providers and truncates the payloads`() = runBlocking {
        val result = server.callTool("list_feature_flags").json()

        assertEquals(listOf("firebase", "statsig"), result["providers"]!!.jsonArray.map { it.jsonPrimitive.content })
        val flags = result["flags"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("dark_mode", "new_checkout", "search_ranking"), flags.map { it["name"]!!.jsonPrimitive.content })
        assertEquals(listOf("on", "custom", "off"), flags.map { it["state"]!!.jsonPrimitive.content })
        assertEquals(true, flags[1]["payloadTruncated"]!!.jsonPrimitive.boolean)
        assertEquals(200, flags[1]["payload"]!!.jsonPrimitive.content.length)
        assertEquals(false, result["hasMore"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `list_feature_flags filters by provider and query`() = runBlocking {
        val byProvider = server.callTool("list_feature_flags", mapOf("provider" to "statsig")).json()
        assertEquals(listOf("search_ranking"), byProvider["flags"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content })

        val byQuery = server.callTool("list_feature_flags", mapOf("query" to "treat")).json()
        assertEquals(listOf("new_checkout"), byQuery["flags"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content })
    }

    @Test
    fun `list_feature_flags reports hasMore`() = runBlocking {
        val result = server.callTool("list_feature_flags", mapOf("limit" to 2)).json()

        assertEquals(2, result["flags"]!!.jsonArray.size)
        assertEquals(true, result["hasMore"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `get_feature_flag returns the full payload`() = runBlocking {
        val result = server.callTool("get_feature_flag", mapOf("provider" to "firebase", "name" to "new_checkout")).json()

        val flag = result["flag"]!!.jsonObject
        assertEquals("treatment", flag["variant"]!!.jsonPrimitive.content)
        assertEquals(longPayload, flag["payload"]!!.jsonPrimitive.content)
    }

    @Test
    fun `get_feature_flag with an unknown flag is an error`() = runBlocking {
        val result = server.callTool("get_feature_flag", mapOf("provider" to "firebase", "name" to "nope"))

        assertEquals(true, result.isError)
        assertTrue(result.text().contains("nope"))
    }
}

private class FakeFeatureFlagsRepository(
    private val publishedFlags: List<FeatureFlagDomainModel>,
) : FeatureFlagsRepository {

    val overrides = mutableMapOf<Pair<String, String>, FeatureFlagOverrideDomainModel>()
    val targets = mutableListOf<DeviceIdAndPackageNameDomainModel>()

    private val flags get() = publishedFlags.map { it.copy(override = overrides[it.provider to it.name]) }

    override fun observeOverrides(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<FeatureFlagOverrideDomainModel>> = error("not used")

    override suspend fun setOverride(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
        variant: String,
        payload: String?,
    ) {
        targets += deviceIdAndPackageName
        overrides[provider to name] = FeatureFlagOverrideDomainModel(provider = provider, name = name, variant = variant, payload = payload)
    }

    override suspend fun clearOverride(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ) {
        targets += deviceIdAndPackageName
        overrides.remove(provider to name)
    }

    override fun observeFeatureFlags(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        filter: String?,
    ): Flow<List<FeatureFlagDomainModel>> = error("not used")

    override fun observeProviders(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<List<String>> = error("not used")

    override fun observeSelectedProvider(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): Flow<String?> = error("not used")

    override suspend fun selectProvider(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
    ) = error("not used")

    override fun observeFeatureFlag(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ): Flow<FeatureFlagDomainModel?> = error("not used")

    override suspend fun searchFeatureFlags(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String?,
        filter: String?,
        limit: Int,
    ): List<FeatureFlagDomainModel> = flags
        .filter { provider == null || it.provider == provider }
        .filter {
            filter == null ||
                it.name.contains(filter, ignoreCase = true) ||
                it.variant.contains(filter, ignoreCase = true) ||
                it.payload?.contains(filter, ignoreCase = true) == true
        }
        .take(limit)

    override suspend fun getFeatureFlag(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
        provider: String,
        name: String,
    ): FeatureFlagDomainModel? = flags.firstOrNull { it.provider == provider && it.name == name }

    override suspend fun getProviders(
        deviceIdAndPackageName: DeviceIdAndPackageNameDomainModel,
    ): List<String> = flags.map { it.provider }.distinct()
}
