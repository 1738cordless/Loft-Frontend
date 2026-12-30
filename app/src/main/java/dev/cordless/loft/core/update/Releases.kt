package dev.cordless.loft.core.update

import dev.cordless.loft.core.settings.LoftJson
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

const val MANIFEST_NAME = "loft-update.json"
private const val MANIFEST_FORMAT = 1

@Serializable
data class Release(val draft: Boolean = false, val assets: List<ReleaseAsset> = emptyList()) {
    fun addressOf(file: String): String? = assets.firstOrNull { it.name == file }?.address
}

@Serializable
data class ReleaseAsset(val name: String, @SerialName("browser_download_url") val address: String)

@Serializable
data class ReleaseManifest(val format: Int, val builds: List<JsonElement> = emptyList(), val notes: List<String> = emptyList())

@Serializable
data class ManifestBuild(
    val packageName: String,
    val channel: String,
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val file: String,
    val size: Long,
    val sha256: String,
)

/** GitHub's list, newest first. A release Loft cannot read is skipped; null means it is not a list at all. */
fun readReleases(json: String): List<Release>? {
    val list = parse(json) as? JsonArray ?: return null
    return list.mapNotNull { decode(Release.serializer(), it) }
        .filter { !it.draft && it.addressOf(MANIFEST_NAME) != null }
}

fun readManifest(json: String): ReleaseManifest? =
    parse(json)?.let { decode(ReleaseManifest.serializer(), it) }?.takeIf { it.format == MANIFEST_FORMAT }

/** The builds of one release that belong to [app] and run on this device. */
fun fittingBuilds(release: Release, manifest: ReleaseManifest, app: InstalledApp, rules: AddressRules): List<UpdateBuild> =
    manifest.builds.mapNotNull { decode(ManifestBuild.serializer(), it) }.mapNotNull { build ->
        val address = release.addressOf(build.file)
        val fits = build.packageName == app.packageName &&
            build.channel == app.channel &&
            build.minSdk <= app.androidLevel &&
            build.isSound() &&
            address != null && rules.allowsFile(address)
        if (!fits) return@mapNotNull null
        UpdateBuild(
            build.versionCode, build.versionName, build.file, build.size, build.sha256.lowercase(), address,
            manifest.notes.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }

/** The highest version, if it is higher than the installed one. */
fun newestFor(app: InstalledApp, builds: List<UpdateBuild>): UpdateBuild? =
    builds.maxByOrNull { it.versionCode }?.takeIf { it.versionCode > app.versionCode }

private val SafeFile = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,120}\\.apk")
private val Sha256 = Regex("[0-9a-fA-F]{64}")

// The file name becomes a path on the device, so it may never point anywhere else.
private fun ManifestBuild.isSound() =
    SafeFile.matches(file) && Sha256.matches(sha256) && size > 0 && versionCode > 0 && versionName.isNotBlank()

private fun parse(json: String): JsonElement? = try {
    LoftJson.parseToJsonElement(json)
} catch (_: SerializationException) {
    null
}

private fun <T> decode(strategy: DeserializationStrategy<T>, json: JsonElement): T? = try {
    LoftJson.decodeFromJsonElement(strategy, json)
} catch (_: IllegalArgumentException) {
    null
}
