package io.github.openflocon.flocondesktop.features.proxy

import co.touchlab.kermit.Logger
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.time.Duration
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * How Flocon runs the proxy, from the lightest to the heaviest:
 * 1. With the Node.js of the computer (most developers have it): the JS bundle shipped in the app (~5 MB).
 * 2. Without Node: the standalone binary (~100 MB, Bun inside), downloaded once from the GitHub release
 *    of this version of Flocon (else from the latest release, e.g. for a dev build), checked against its SHA-256,
 *    and kept in the Flocon folder.
 */
internal object ProxyRuntime {

    /** The JS bundle in the app resources, built by `bun run build:node` in proxy/. */
    private const val BUNDLE_RESOURCE = "/proxy/flocon-proxy.mjs"
    private const val MIN_NODE_MAJOR = 18
    private const val RELEASES_URL = "https://github.com/openflocon/Flocon/releases"

    /** The command to run the proxy with Node, or null when Node or the bundle is missing. */
    fun nodeCommand(versionDir: File): List<String>? {
        val node = findNode() ?: return null
        val bundle = extractBundle(versionDir) ?: return null
        return listOf(node, bundle.absolutePath)
    }

    /** The standalone binary of this version, already downloaded, or null. */
    fun downloadedBinary(versionDir: File): File? = File(versionDir, binaryAssetName()).takeIf { it.isFile && it.length() > 0 }

    /**
     * Downloads the standalone binary of [appVersion] into [versionDir], checks its SHA-256 and makes it executable.
     * [onProgress] gets 0..1, or null while the size is unknown.
     */
    fun downloadBinary(appVersion: String, versionDir: File, onProgress: (Float?) -> Unit): File {
        val asset = binaryAssetName()
        val client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            // behind a company proxy that inspects TLS, its root CA is in the OS store but not in the JVM's
            .apply { systemTrustSslContext()?.let(::sslContext) }
            .build()

        // the release of this version, else the latest one: a dev build, or a release published without the binaries
        var lastStatus = 0
        val (url, expectedSha) = releaseDownloadUrls(appVersion).firstNotNullOfOrNull { base ->
            val url = "$base/$asset"
            val response = client.send(HttpRequest.newBuilder(URI("$url.sha256")).build(), HttpResponse.BodyHandlers.ofString())
            lastStatus = response.statusCode()
            when (lastStatus) {
                200 -> url to parseSha256(response.body())
                404 -> null
                else -> error("Cannot download the proxy (HTTP $lastStatus)")
            }
        } ?: error("No standalone proxy for this platform in the Flocon releases (HTTP $lastStatus)")

        versionDir.mkdirs()
        val temp = File(versionDir, "$asset.part")
        val response = client.send(HttpRequest.newBuilder(URI(url)).build(), HttpResponse.BodyHandlers.ofInputStream())
        check(response.statusCode() == 200) { "Cannot download the proxy (HTTP ${response.statusCode()})" }
        val total = response.headers().firstValueAsLong("content-length").orElse(-1L)
        val digest = MessageDigest.getInstance("SHA-256")
        response.body().use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var read = 0L
                onProgress(if (total > 0) 0f else null)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    read += n
                    if (total > 0) onProgress(read.toFloat() / total)
                }
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        if (actualSha != expectedSha) {
            temp.delete()
            error("The downloaded proxy is corrupted (SHA-256 mismatch)")
        }
        val binary = File(versionDir, asset)
        Files.move(temp.toPath(), binary.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        binary.setExecutable(true)
        return binary
    }

    /**
     * A PEM file with the CAs the proxy must trust to reach the real servers, besides its built-in ones:
     * the ones of `NODE_EXTRA_CA_CERTS` when the user set it, and the ones of the macOS keychain (where the root
     * of a company proxy that inspects TLS is installed). Null when there is nothing to add.
     */
    fun extraCaBundle(dir: File): File? {
        val pems = listOfNotNull(
            System.getenv("NODE_EXTRA_CA_CERTS")?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).readText() }.getOrNull() },
            if (currentPlatformFolder().startsWith("macos")) keychainCertificates() else null,
        ).filter { it.isNotBlank() }
        if (pems.isEmpty()) return null
        return try {
            dir.mkdirs()
            File(dir, "extra-ca.pem").apply { writeText(pems.joinToString("\n")) }
        } catch (e: Exception) {
            Logger.w(e) { "Cannot write the extra CA bundle" }
            null
        }
    }

    /** Every certificate of the keychains of the user, in PEM. Null when `security` fails. */
    private fun keychainCertificates(): String? = try {
        val process = ProcessBuilder("security", "find-certificate", "-a", "-p").redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        if (process.waitFor(15, TimeUnit.SECONDS) && process.exitValue() == 0) {
            output
        } else {
            process.destroyForcibly()
            null
        }
    } catch (e: Exception) {
        Logger.d { "Cannot read the keychain certificates: ${e.message}" }
        null
    }

    /** Where the binaries are, in order: the release of [appVersion], then the latest release. */
    fun releaseDownloadUrls(appVersion: String): List<String> = listOf("$RELEASES_URL/download/$appVersion", "$RELEASES_URL/latest/download")

    /** `flocon-proxy-macos-arm64`, `flocon-proxy-windows-x64.exe`…: the names of the release assets. */
    fun binaryAssetName(platform: String = currentPlatformFolder()): String = "flocon-proxy-$platform" + if (platform.startsWith("windows")) ".exe" else ""

    /** Copies the bundle out of the app (Node cannot read inside a jar), once per version. */
    private fun extractBundle(versionDir: File): File? {
        val stream = ProxyRuntime::class.java.getResourceAsStream(BUNDLE_RESOURCE) ?: return null
        val bundle = File(versionDir, "flocon-proxy.mjs")
        stream.use { input ->
            val bytes = input.readBytes()
            if (!bundle.isFile || bundle.length() != bytes.size.toLong()) {
                versionDir.mkdirs()
                bundle.writeBytes(bytes)
            }
        }
        return bundle
    }

    /**
     * Node from the PATH, then from the usual install folders: an app started from the Dock or the Start menu
     * does not get the PATH of the shell, where nvm, volta or Homebrew add it.
     */
    private fun findNode(): String? = nodeCandidates().firstOrNull { isUsableNode(it) }

    private fun nodeCandidates(): List<String> {
        val home = System.getProperty("user.home")
        val windows = currentPlatformFolder().startsWith("windows")
        // nvm: the most recent version installed
        val nvm = File(home, ".nvm/versions/node").listFiles()
            ?.sortedByDescending { nodeMajor(it.name) ?: 0 }
            ?.map { File(it, "bin/node").path }
            .orEmpty()
        return (fixedNodeCandidates(home, windows, System.getenv()) + nvm + listOfNotNull(nodeFromLoginShell(windows))).distinct()
    }

    /** The `node` the login shell of the user resolves: it knows the PATH set up in .zshrc / .zprofile. Null when none. */
    private fun nodeFromLoginShell(windows: Boolean): String? {
        if (windows) return null
        val shell = System.getenv("SHELL")?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val process = ProcessBuilder(shell, "-lc", "command -v node").redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return null
            }
            // a login shell can print a banner: the path is the last line
            output.lines().map { it.trim() }.lastOrNull { it.startsWith("/") }
        } catch (e: Exception) {
            Logger.d { "No Node from the login shell: ${e.message}" }
            null
        }
    }

    private fun isUsableNode(path: String): Boolean = try {
        val process = ProcessBuilder(path, "--version").redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0 && (nodeMajor(output) ?: 0) >= MIN_NODE_MAJOR
    } catch (e: Exception) {
        Logger.d { "No usable Node at $path: ${e.message}" }
        false
    }
}

/** "v20.11.1" → 20. */
internal fun nodeMajor(version: String): Int? = version.trim().removePrefix("v").substringBefore('.').toIntOrNull()

/** The first word of a `sha256sum` line (or the bare hash), lower case. */
internal fun parseSha256(text: String): String = text.trim().substringBefore(' ').lowercase()

/** The usual places of Node, besides the PATH. [env] is the environment of the process. */
internal fun fixedNodeCandidates(home: String, windows: Boolean, env: Map<String, String>): List<String> = if (windows) {
    listOfNotNull(
        "node",
        env["ProgramFiles"]?.let { "$it\\nodejs\\node.exe" },
        env["LOCALAPPDATA"]?.let { "$it\\Programs\\nodejs\\node.exe" },
        env["NVM_SYMLINK"]?.let { "$it\\node.exe" },
        "$home\\AppData\\Local\\Volta\\bin\\node.exe",
    )
} else {
    listOf(
        "node",
        "/opt/homebrew/bin/node",
        "/usr/local/bin/node",
        "/usr/bin/node",
        // Homebrew installed in the home folder (no admin rights)
        "$home/homebrew/bin/node",
        "$home/.volta/bin/node",
        "$home/.local/share/fnm/aliases/default/bin/node",
    )
}

/**
 * An SSL context that trusts the JVM's CAs *and* the ones of the OS (macOS keychain, Windows store), or null when
 * the OS store cannot be read. Company proxies that inspect TLS install their root CA there, not in the JVM.
 */
internal fun systemTrustSslContext(platform: String = currentPlatformFolder()): SSLContext? = try {
    val osStoreType = when {
        platform.startsWith("macos") -> "KeychainStore"
        platform.startsWith("windows") -> "Windows-ROOT"
        else -> return null
    }
    val defaultManager = x509TrustManager(null)
    val osStore = KeyStore.getInstance(osStoreType).apply { load(null, null) }
    val osManager = x509TrustManager(osStore)
    SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(CompositeTrustManager(listOf(defaultManager, osManager))), null)
    }
} catch (e: Exception) {
    Logger.w(e) { "Cannot read the system certificates, using the ones of the JVM" }
    null
}

private fun x509TrustManager(store: KeyStore?): X509TrustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    .apply { init(store) }
    .trustManagers
    .filterIsInstance<X509TrustManager>()
    .first()

/** Trusts a chain when any of the managers does. */
internal class CompositeTrustManager(private val managers: List<X509TrustManager>) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = check { it.checkClientTrusted(chain, authType) }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = check { it.checkServerTrusted(chain, authType) }

    override fun getAcceptedIssuers(): Array<X509Certificate> = managers.flatMap { it.acceptedIssuers.asList() }.toTypedArray()

    private fun check(block: (X509TrustManager) -> Unit) {
        var first: CertificateException? = null
        for (manager in managers) {
            try {
                block(manager)
                return
            } catch (e: CertificateException) {
                if (first == null) first = e
            }
        }
        throw first ?: CertificateException("No trust manager")
    }
}
