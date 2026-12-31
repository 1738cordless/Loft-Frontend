package dev.cordless.loft.data.emulators

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun little(value: Int, size: Int) = ByteArray(size) { (value shr (it * 8)).toByte() }

/** A made-up PARAM.SFO with these texts. */
internal fun sfo(vararg texts: Pair<String, String>): ByteArray {
    val keys = ByteArrayOutputStream()
    val values = ByteArrayOutputStream()
    val rows = ByteArrayOutputStream()
    texts.forEach { (key, value) ->
        val bytes = value.encodeToByteArray() + 0
        rows.write(little(keys.size(), 2) + little(0x0204, 2) + little(bytes.size, 4) + little(bytes.size + 4, 4) + little(values.size(), 4))
        keys.write(key.encodeToByteArray() + 0)
        values.write(bytes + ByteArray(4))
    }
    val keyStart = 20 + rows.size()
    val header = byteArrayOf(0) + "PSF".encodeToByteArray() + little(0x0101, 4) + little(keyStart, 4) + little(keyStart + keys.size(), 4) + little(texts.size, 4)
    return header + rows.toByteArray() + keys.toByteArray() + values.toByteArray()
}

internal fun zipOf(vararg files: Pair<String, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        files.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
