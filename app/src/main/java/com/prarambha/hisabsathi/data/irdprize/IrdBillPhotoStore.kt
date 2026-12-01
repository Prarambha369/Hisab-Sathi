package com.prarambha.hisabsathi.data.irdprize

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.prarambha.hisabsathi.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bill photos for the IRD Bill Prize, kept in the app's private `attachments/` folder (already
 * shared through the FileProvider and included in backups). Paths are stored relative, e.g.
 * `attachments/ird_bill_1700000000000.jpg`.
 */
@Singleton
class IrdBillPhotoStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dir: File
        get() = File(context.filesDir, DIR).also { if (!it.exists()) it.mkdirs() }

    private val authority: String get() = "${context.packageName}.fileprovider"

    /** A new empty file for the camera to write into, and its content Uri. */
    fun newCaptureTarget(): Pair<String, Uri> {
        val file = File(dir, "$PREFIX${System.currentTimeMillis()}.jpg")
        return relative(file) to FileProvider.getUriForFile(context, authority, file)
    }

    /** Copies a picked image into private storage. Returns its relative path. */
    suspend fun importFrom(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val mime = context.contentResolver.getType(uri)
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?.takeIf { it in setOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
            val file = File(dir, "$PREFIX${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            relative(file)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Could not import bill photo", e)
            null
        }
    }

    fun file(relativePath: String): File = File(context.filesDir, relativePath)

    /** True when the camera actually wrote a photo (it leaves an empty file on cancel). */
    fun hasContent(relativePath: String): Boolean = file(relativePath).let { it.exists() && it.length() > 0 }

    /** Content Uri for handing the photo to the portal's file picker. */
    fun contentUri(relativePath: String): Uri? =
        file(relativePath).takeIf { it.exists() }?.let { FileProvider.getUriForFile(context, authority, it) }

    fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank() || !relativePath.startsWith("$DIR/$PREFIX")) return
        runCatching { file(relativePath).delete() }
    }

    fun deleteAll() {
        dir.listFiles { f -> f.name.startsWith(PREFIX) }?.forEach { runCatching { it.delete() } }
    }

    private fun relative(file: File): String = "$DIR/${file.name}"

    private companion object {
        const val DIR = "attachments"
        const val PREFIX = "ird_bill_"
        const val TAG = "IrdBillPhotoStore"
    }
}
