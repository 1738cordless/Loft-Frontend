package dev.cordless.loft.data.catalog

import java.text.Normalizer

/** How folder names are compared: "Mega-CD", "mega cd" and "MEGA_CD" are the same, and accents don't matter. */
fun folderKey(name: String): String {
    val isPlain = name.all { it.code < 128 }
    val text = if (isPlain) name else Normalizer.normalize(name, Normalizer.Form.NFD)
    return buildString(text.length) {
        for (letter in text) {
            val isLeftOut = letter == '-' || letter == '_' || letter == '.' || letter.isWhitespace() ||
                !isPlain && letter.category == CharCategory.NON_SPACING_MARK
            if (!isLeftOut) append(letter.lowercaseChar())
        }
    }
}

/** Tells which system a folder is for. The whole name has to fit, so "nds firmware" is not a Nintendo DS folder. */
class SystemFolders(systems: List<SystemDef>) {
    private val byKey = HashMap<String, SystemDef>().apply {
        systems.forEach { system -> system.folders.forEach { putIfAbsent(folderKey(it), system) } }
        systems.forEach { putIfAbsent(folderKey(it.id), it) }
        // Two systems with one name can't be told apart by it.
        systems.groupBy { folderKey(it.name) }.forEach { (key, named) -> named.singleOrNull()?.let { putIfAbsent(key, it) } }
    }

    fun systemFor(folderName: String): SystemDef? = byKey[folderKey(folderName)]
}
