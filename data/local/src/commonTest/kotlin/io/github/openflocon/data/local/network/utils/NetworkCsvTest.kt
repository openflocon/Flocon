package io.github.openflocon.data.local.network.utils

import io.github.openflocon.domain.network.models.FloconNetworkCallDomainModel
import io.github.openflocon.domain.network.models.responseBody
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkCsvTest {

    private val file = File.createTempFile("network", ".csv")

    @AfterTest
    fun tearDown() {
        file.delete()
    }

    private fun call(id: String, requestBody: String, responseBody: String) = FloconNetworkCallDomainModel(
        callId = id,
        appInstance = 1L,
        request = FloconNetworkCallDomainModel.Request(
            url = "https://api.example.com/notes",
            startTime = 1_700_000_000_000L,
            startTimeFormatted = "",
            method = "POST",
            methodFormatted = "POST",
            headers = mapOf("Content-Type" to "application/json"),
            body = requestBody,
            byteSize = requestBody.length.toLong(),
            byteSizeFormatted = "",
            isMocked = false,
            specificInfos = FloconNetworkCallDomainModel.Request.SpecificInfos.Http,
            domainFormatted = "api.example.com",
            queryFormatted = "/notes",
        ),
        response = FloconNetworkCallDomainModel.Response.Success(
            durationMs = 12.0,
            durationFormatted = "",
            body = responseBody,
            headers = mapOf("Server" to "test"),
            byteSize = responseBody.length.toLong(),
            byteSizeFormatted = "",
            specificInfos = FloconNetworkCallDomainModel.Response.Success.SpecificInfos.Http(200),
            isImage = false,
            statusFormatted = "200",
        ),
    )

    private fun exportAndImport(vararg calls: FloconNetworkCallDomainModel): List<FloconNetworkCallDomainModel> {
        calls.toList().exportToCsv(file)
        return importNetworkCallsFromCsv(file, appInstance = 1L)
    }

    @Test
    fun `bodies with backslashes are the same after an export and an import`() {
        val request = """{"title":"The \"best\" note","folder":"C:\\notes"}"""
        val response = """{"text":"first line\nsecond line","symbol":"\u20ac","html":"<a href=\"/\">home<\/a>"}"""

        val imported = exportAndImport(call("1", request, response), call("2", "", "{}"))

        assertEquals(listOf("1", "2"), imported.map { it.callId })
        assertEquals(request, imported.first().request.body)
        assertEquals(response, imported.first().responseBody())
    }

    @Test
    fun `a body that ends with a backslash does not stop the import`() {
        val imported = exportAndImport(call("1", "", "C:\\notes\\"), call("2", "", "{}"))

        assertEquals(listOf("C:\\notes\\", "{}"), imported.map { it.responseBody() })
    }

    @Test
    fun `quotes, commas and line breaks are kept`() {
        val response = "{\n  \"a\": \"b, c\",\n  \"d\": \"\"\n}\n"

        assertEquals(response, exportAndImport(call("1", "", response)).single().responseBody())
    }
}
