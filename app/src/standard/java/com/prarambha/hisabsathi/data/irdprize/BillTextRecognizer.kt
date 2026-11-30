package com.prarambha.hisabsathi.data.irdprize

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.prarambha.hisabsathi.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Reads text from a bill photo with ML Kit's bundled on-device models (Latin + Devanagari).
 * Runs offline; the image never leaves the phone.
 */
@Singleton
class BillTextRecognizer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val isAvailable: Boolean = true

    private val latin: TextRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val devanagari: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    /** Returns the recognized text, or null if the image couldn't be read. */
    suspend fun recognize(uri: Uri): String? = withContext(Dispatchers.IO) {
        // Decode a downscaled copy: full-size 50+ MP camera photos would run out of memory.
        val bitmap = try {
            loadScaled(uri)
        } catch (e: Throwable) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Could not open bill image", e)
            null
        } ?: return@withContext null
        val image = InputImage.fromBitmap(bitmap, 0)
        // The Devanagari model also reads Latin script, but the Latin model is sharper on
        // English-only bills, so use it when the bill has (almost) no Devanagari text.
        val dev = run(devanagari, image)
        val devanagariLetters = dev?.count { it in 'ऀ'..'ॿ' } ?: 0
        val text = if (devanagariLetters >= 5) dev else run(latin, image) ?: dev
        bitmap.recycle()
        text?.takeIf { it.isNotBlank() }
    }

    /** Longest side at most [MAX_SIDE] px, rotated upright from EXIF. */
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

    private suspend fun run(recognizer: TextRecognizer, image: InputImage): String? =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result -> if (cont.isActive) cont.resume(result.text) }
                .addOnFailureListener { e ->
                    if (BuildConfig.DEBUG) Log.e(TAG, "Text recognition failed", e)
                    if (cont.isActive) cont.resume(null)
                }
        }

    private companion object {
        const val TAG = "BillTextRecognizer"
        const val MAX_SIDE = 2400
    }
}
