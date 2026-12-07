package com.flocon.data.remote.mock

import com.flocon.data.remote.models.FloconOutgoingMessageDataModel
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class MockDeviceResponderTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val device = scenario("s") {
        android("Pixel 8", app = "App", packageName = "a.b") {
            databases {
                database("db") {
                    table("users") {
                        column("id", "INTEGER", primaryKey = true)
                        column("name", "TEXT")
                        row(1, "Jane")
                        row(2, "Marc")
                    }
                }
            }
            sharedPreferences {
                preferences("p") { string("k", "v") }
            }
            files {
                root("files", "Files", "/data/files") { file("a.txt", 10, 1.minutes.ago) }
            }
            featureFlags("amplitude") {
                flag("volume", state = "custom", variant = "treatment", payload = """{"volume":0.6}""")
                flag("dark_mode", state = "on", variant = "on")
            }
        }
    }.devices.single()

    private fun responder() = MockDeviceResponder(device, Instant.fromEpochMilliseconds(1_800_000_000_000), json)

    private fun query(sql: String, responder: MockDeviceResponder = responder()): String {
        val body = """{"query":${Json.encodeToString(String.serializer(), sql)},"requestId":"r1","database":"db"}"""
        val reply = responder.respond(FloconOutgoingMessageDataModel("database", "query", body)).single() as MockReply.Message
        return reply.body
    }

    @Test
    fun `lists the tables`() {
        assertTrue(query("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name").contains("users"))
    }

    @Test
    fun `selects the rows with a limit`() {
        val body = query("SELECT * FROM users LIMIT 1 OFFSET 1")
        assertTrue(body.contains("Marc"))
        assertTrue(!body.contains("Jane"))
    }

    @Test
    fun `unsupported sql is an error`() {
        assertTrue(query("DROP TABLE users").contains("Error"))
    }

    @Test
    fun `updates a row, as long as it holds the previous values`() {
        val responder = responder()
        val update = """UPDATE "users" SET "name" = 'O''Brien' WHERE "id" = '1' AND "name" IS 'Jane'"""

        assertTrue(query(update, responder).contains("affectedCount\\\\\\\":1"))
        assertTrue(query("SELECT * FROM users", responder).contains("O'Brien"))
        assertTrue(query(update, responder).contains("affectedCount\\\\\\\":0"))
    }

    @Test
    fun `removes a preference key`() {
        val responder = responder()
        val reply = responder.respond(
            FloconOutgoingMessageDataModel("shared_preferences", "remove_shared_preference_value", """{"requestId":"r","sharedPreferenceName":"p","key":"k"}"""),
        ).single() as MockReply.Message
        assertEquals("get_shared_preference_value", reply.method)
        assertTrue(!reply.body.contains("\"k\""))
    }

    @Test
    fun `lists a root by its id`() {
        val reply = responder().respond(
            FloconOutgoingMessageDataModel("files", "list_files", """{"requestId":"r","path":"files","isConstantPath":true,"withFoldersSize":false}"""),
        ).single() as MockReply.Message
        assertTrue(reply.body.contains("/data/files/a.txt"))
    }

    @Test
    fun `setup_overrides registers the flags again with the override and the served value`() {
        val reply = responder().respond(
            FloconOutgoingMessageDataModel(
                "feature_flags",
                "setup_overrides",
                """{"overrides":[{"provider":"amplitude","name":"volume","variant":"control","payload":"{\"volume\":0.3}"}]}""",
            ),
        ).single() as MockReply.Message

        assertEquals("register", reply.method)
        val flags = Json.parseToJsonElement(reply.body).jsonObject["flags"]!!.jsonArray.map { it.jsonObject }
        val volume = flags.first { it["name"]!!.jsonPrimitive.content == "volume" }
        assertEquals("control", volume["variant"]!!.jsonPrimitive.content)
        assertEquals("off", volume["state"]!!.jsonPrimitive.content)
        assertEquals("""{"volume":0.3}""", volume["payload"]!!.jsonPrimitive.content)
        assertEquals("treatment", volume["served"]!!.jsonObject["variant"]!!.jsonPrimitive.content)
        val darkMode = flags.first { it["name"]!!.jsonPrimitive.content == "dark_mode" }
        assertEquals("on", darkMode["variant"]!!.jsonPrimitive.content)
    }
}
