package com.prarambha.hisabsathi.data.irdprize

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.googlecode.tesseract.android.TessBaseAPI
import com.prarambha.hisabsathi.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads text from a bill photo with Tesseract (open source, runs on the phone, both flavors).
 *
 * The English and Nepali language files (tessdata_fast, ~5 MB together) are downloaded once from
 * the tesseract-ocr project on GitHub the first time a bill is scanned. The photo itself never
 * leaves the phone.
 */
@Singleton
class BillTextRecognizer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val isAvailable: Boolean = true

    /** Parent of `tessdata/`, as TessBaseAPI.init expects. */
    private val dataDir: File get() = File(context.filesDir, "tesseract")
    private val tessDir: File get() = File(dataDir, "tessdata").also { if (!it.exists()) it.mkdirs() }

    private val mutex = Mutex()

    /** True when the language files still have to be downloaded before the first scan. */
    fun needsLanguageFiles(): Boolean = LANGUAGES.any { (name, size) -> File(tessDir, "$name.traineddata").length() != size }

    /** Downloads any missing language file. Throws IOException when offline. */
    suspend fun downloadLanguageFiles() = withContext(Dispatchers.IO) {
        for ((name, size) in LANGUAGES) {
            val target = File(tessDir, "$name.traineddata")
            if (target.length() == size) continue
            val tmp = File(tessDir, "$name.traineddata.part")
            val connection = URL("$BASE_URL/$name.traineddata").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("HTTP ${connection.responseCode} for $name.traineddata")
                }
                connection.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } finally {
                connection.disconnect()
            }
            if (tmp.length() != size) {
                tmp.delete()
                throw IOException("$name.traineddata is incomplete")
            }
            if (!tmp.renameTo(target)) throw IOException("Could not save $name.traineddata")
        }
    }

    /** Returns the recognized text, or null if the image couldn't be read. */
    suspend fun recognize(uri: Uri): String? = withContext(Dispatchers.IO) {
        if (needsLanguageFiles()) return@withContext null
        val bitmap = try {
            loadScaled(uri)?.let(::toGrayscale)
        } catch (e: Throwable) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Could not open bill image", e)
            null
        } ?: return@withContext null

        mutex.withLock {
            val api = TessBaseAPI()
            try {
                if (!api.init(dataDir.absolutePath, LANGUAGE_STRING)) return@withLock null
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                api.setImage(bitmap)
                api.getUTF8Text()?.takeIf { it.isNotBlank() }
            } catch (e: Throwable) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Text recognition failed", e)
                null
            } finally {
                api.recycle()
                bitmap.recycle()
            }
        }
    }

    /** Longest side at most [MAX_SIDE] px (full camera photos would run out of memory), EXIF-upright. */
    private fun loadScaled(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null; only the size fields matter.
        val stream = resolver.openInputStream(uri) ?: return null
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val degrees = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (degrees == 0f) return decoded
        val rotated = Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true
        )
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    /** Grayscale with a little extra contrast helps Tesseract on thermal-paper bills. */
    private fun toGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val contrast = 1.3f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
        if (out !== src) src.recycle()
        return out
    }

    private companion object {
        const val TAG = "BillTextRecognizer"
        const val MAX_SIDE = 2400
        const val BASE_URL = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main"
        const val LANGUAGE_STRING = "eng+nep"

        /** File name to exact size (tessdata_fast @ main, checked 2026-12-01). */
        val LANGUAGES = listOf("eng" to 4_113_088L, "nep" to 1_002_911L)
    }
}
