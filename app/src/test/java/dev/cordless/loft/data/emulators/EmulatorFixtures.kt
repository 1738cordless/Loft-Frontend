package dev.cordless.loft.data.emulators

import java.io.File

/** Made-up emulators, so no test depends on what a real one looks like today. */
fun emulator(
    id: String,
    systems: List<String> = listOf("alpha"),
    extensions: List<String> = listOf("rom", "zip"),
    packages: List<String> = listOf("test.$id"),
    profiles: List<LaunchProfile> = listOf(addressProfile()),
    status: EvidenceStatus = EvidenceStatus.SourceVerified,
    cores: List<CoreDef> = emptyList(),
) = EmulatorDef(id, "Name of $id", packages, "https://example.org/$id", status, systems, extensions, cores, profiles)

fun addressProfile(
    id: String = "view",
    data: String? = "{file.uri}",
    extras: Map<String, ExtraDef> = emptyMap(),
    clip: ClipContent = ClipContent.Game,
) = LaunchProfile(
    id, emptyList(), "test.app.PlayActivity", "android.intent.action.VIEW", data,
    extras = extras, flags = listOf("NEW_TASK"), handover = Handover.ContentUri, grantReadUri = true, clip = clip,
)

fun pathProfile(extras: Map<String, String> = mapOf("ROM" to "{file.path}")) = LaunchProfile(
    "path", emptyList(), "test.app.PlayActivity", "android.intent.action.MAIN",
    extras = extras.mapValues { ExtraDef(ExtraType.Text, it.value) }, handover = Handover.FilePath,
)

fun idProfile(id: String = "id", type: ExtraType = ExtraType.Text, extensions: List<String> = emptyList()) = LaunchProfile(
    id, extensions, "test.app.PlayActivity", "android.intent.action.MAIN",
    extras = mapOf("id" to ExtraDef(type, "{file.id}")), handover = Handover.GameId,
)

fun build(packageName: String) = InstalledPackage(packageName, "1.0", 1)
fun installed(vararg packages: String) = packages.associateWith(::build)

fun game(
    name: String = "Game.rom",
    parts: List<String> = emptyList(),
    system: String = "alpha",
    isComplete: Boolean = true,
) = GameToLaunch("game-1", system, name, "content://files/tree/t/document/main", parts, isComplete)

fun bundledText() = File("src/main/assets/catalog/emulators.json").readText()
fun bundled() = (EmulatorCatalogParser.parse(bundledText()) as? EmulatorCatalogResult.Valid
    ?: error("Rejected: ${EmulatorCatalogParser.parse(bundledText())}")).catalog
