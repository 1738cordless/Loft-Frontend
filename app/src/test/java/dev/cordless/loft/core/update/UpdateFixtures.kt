package dev.cordless.loft.core.update

import okio.Buffer
import java.io.File

val ThisLoft = InstalledApp("dev.cordless.loft.dev", "dev", 10001, "0.1.0 (1)", 33)
const val LOFT_KEY = "aa11"

fun buildOf(
    code: Long = 10101,
    name: String = "0.1.1 (1)",
    file: String = "Loft-Dev-0.1.1-1.apk",
    bytes: ByteArray = ApkBytes,
    url: String = "https://github.com/1738cordless/Loft-Frontend/releases/download/v0.1.1/$file",
) = UpdateBuild(code, name, file, bytes.size.toLong(), sha256(bytes), url)

val ApkBytes = ByteArray(300_000) { (it * 31 % 251).toByte() }

fun manifestOf(vararg builds: String, notes: String = "\"Faster shelves\"", format: Int = 1) =
    """{"format":$format,"builds":[${builds.joinToString()}],"notes":[$notes]}"""

fun manifestBuild(
    code: Long = 10101,
    name: String = "0.1.1 (1)",
    file: String = "Loft-Dev-0.1.1-1.apk",
    packageName: String = "dev.cordless.loft.dev",
    channel: String = "dev",
    minSdk: Int = 30,
    size: Long = ApkBytes.size.toLong(),
    sha: String = sha256(ApkBytes),
) = """{"packageName":"$packageName","channel":"$channel","versionCode":$code,"versionName":"$name","minSdk":$minSdk,
    "file":"$file","size":$size,"sha256":"$sha","signer":"$LOFT_KEY"}"""

fun releaseOf(base: String, vararg files: String, draft: Boolean = false) =
    """{"draft":$draft,"prerelease":true,"body":null,"assets":[${
        files.joinToString { """{"name":"$it","browser_download_url":"$base$it"}""" }
    }]}"""

fun ByteArray.buffer() = Buffer().write(this)

class FakeStore : UpdateStore {
    override suspend fun awaitLoaded() = Unit
    override var checksByItself = true
    override var lastCheck = 0L
    override var memory = UpdateMemory()
}

class FakePlatform : UpdatePlatform {
    var installed = ApkIdentity(ThisLoft.packageName, ThisLoft.versionCode, 30, setOf(LOFT_KEY))
    var archive: ApkIdentity? = installed.copy(versionCode = 10101)
    var space = Long.MAX_VALUE
    var allowed = true
    var hasInstaller = true
    var installStartFailure: UpdateProblem? = null
    var activeSessions = mutableSetOf<Int>()
    var nextSessionId = 100
    var lastSessionId = -1
    var onStartInstall: ((Int) -> Unit)? = null
    var copies = true
    var returns = 0
    val opened = mutableListOf<String>()

    override fun installed() = installed
    override fun inspect(apk: File) = archive
    override fun freeSpace(dir: File): Long { dir.mkdirs(); return space }
    override fun mayInstall() = allowed
    override fun copyToDownloads(apk: File) = copies.also { opened += "copy ${apk.name}" }
    override fun openInstallPermission() = true.also { opened += "permission" }
    override fun startInstallSession(apk: File): InstallStart {
        opened += "installer ${apk.name}"
        installStartFailure?.let { return InstallStart.Failed(it) }
        if (!hasInstaller) return InstallStart.Failed(UpdateProblem.InstallerMissing)
        val id = nextSessionId++
        lastSessionId = id
        onStartInstall?.invoke(id)
        return InstallStart.Started(id)
    }
    override fun hasActiveInstallSession(sessionId: Int) = sessionId in activeSessions
    override fun openDownloads() = true.also { opened += "downloads" }
    override fun onReturned() { returns++ }
}
