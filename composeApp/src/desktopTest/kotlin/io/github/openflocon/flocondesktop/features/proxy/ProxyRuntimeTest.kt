package io.github.openflocon.flocondesktop.features.proxy

import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProxyRuntimeTest {

    @Test
    fun `reads the major version of node`() {
        assertEquals(20, nodeMajor("v20.11.1"))
        assertEquals(18, nodeMajor("v18.0.0\n"))
        assertNull(nodeMajor("node: command not found"))
    }

    @Test
    fun `reads a sha256 file`() {
        assertEquals("abc123", parseSha256("ABC123  flocon-proxy-macos-arm64\n"))
        assertEquals("abc123", parseSha256("abc123"))
    }

    @Test
    fun `names the release asset of each platform`() {
        assertEquals("flocon-proxy-macos-arm64", ProxyRuntime.binaryAssetName("macos-arm64"))
        assertEquals("flocon-proxy-linux-arm64", ProxyRuntime.binaryAssetName("linux-arm64"))
        assertEquals("flocon-proxy-windows-x64.exe", ProxyRuntime.binaryAssetName("windows-x64"))
    }

    @Test
    fun `downloads from the release of the version, then from the latest one`() {
        assertEquals(
            listOf(
                "https://github.com/openflocon/Flocon/releases/download/1.2.3",
                "https://github.com/openflocon/Flocon/releases/latest/download",
            ),
            ProxyRuntime.releaseDownloadUrls("1.2.3"),
        )
    }

    @Test
    fun `gives the command that installs node on each platform`() {
        assertEquals("brew install node", installNodeCommand("macos-arm64"))
        assertEquals("winget install OpenJS.NodeJS.LTS", installNodeCommand("windows-x64"))
        assert("nvm install --lts" in installNodeCommand("linux-x64"))
    }

    @Test
    fun `looks for node in a Homebrew installed in the home folder`() {
        assertTrue("/Users/me/homebrew/bin/node" in fixedNodeCandidates("/Users/me", windows = false, env = emptyMap()))
    }

    @Test
    fun `looks for node in the Windows install folders`() {
        val candidates = fixedNodeCandidates("C:\\Users\\me", windows = true, env = mapOf("ProgramFiles" to "C:\\Program Files"))
        assertTrue("C:\\Program Files\\nodejs\\node.exe" in candidates)
    }

    @Test
    fun `trusts a chain when one of the managers does`() {
        val manager = CompositeTrustManager(listOf(trustManager(trusts = false), trustManager(trusts = true)))
        manager.checkServerTrusted(emptyArray(), "RSA")
    }

    @Test
    fun `refuses a chain no manager trusts`() {
        val manager = CompositeTrustManager(listOf(trustManager(trusts = false), trustManager(trusts = false)))
        assertFailsWith<CertificateException> { manager.checkServerTrusted(emptyArray(), "RSA") }
    }

    @Test
    fun `has no system trust context on Linux`() {
        assertNull(systemTrustSslContext("linux-x64"))
    }

    private fun trustManager(trusts: Boolean) = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            if (!trusts) throw CertificateException("not trusted")
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
