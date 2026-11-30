package com.prarambha.hisabsathi.data.irdprize

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * F-Droid stub: ML Kit is proprietary, so F-Droid builds have no bill text recognition.
 * The photo is still saved with the bill; the fields are typed by hand.
 */
@Singleton
class BillTextRecognizer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val isAvailable: Boolean = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun recognize(uri: Uri): String? = null
}
