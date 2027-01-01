package dev.cordless.loft.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract

/** Opens Android's file manager in the device's own storage, not in its list of recent pictures. */
fun Intent.startingInStorage(): Intent =
    putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:"))

/** Lets the player pick files of the given types in the file manager: one, or [several]. Loft may only read what was picked. */
class OpenFiles(private val several: Boolean) : ActivityResultContract<Array<String>, List<Uri>>() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.singleOrNull() ?: "*/*").putExtra(Intent.EXTRA_MIME_TYPES, input)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, several).startingInStorage()

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        val many = intent?.clipData
        return if (many != null) List(many.itemCount) { many.getItemAt(it).uri } else listOfNotNull(intent?.data)
    }
}
