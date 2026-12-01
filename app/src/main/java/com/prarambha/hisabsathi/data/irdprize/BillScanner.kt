package com.prarambha.hisabsathi.data.irdprize

import android.net.Uri
import android.util.Log
import com.prarambha.hisabsathi.BuildConfig
import com.prarambha.hisabsathi.data.repository.ModelRepository
import com.prarambha.hisabsathi.domain.irdprize.BillAiPrompt
import com.prarambha.hisabsathi.domain.irdprize.BillExtraction
import com.prarambha.hisabsathi.domain.irdprize.BillTextParser
import com.prarambha.hisabsathi.domain.service.LlmService
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withTimeoutOrNull

/** Outcome of scanning a bill photo. */
data class BillScanResult(
    val extraction: BillExtraction,
    /** False when no text could be read (blurry photo, offline before the first download...). */
    val textFound: Boolean,
    /** Why nothing was read, when it's something the user can fix. */
    val problem: String? = null
)

/**
 * Bill photo -> fields, fully on the phone:
 * 1. Tesseract reads the text (language files are downloaded once, on the first scan),
 * 2. [BillTextParser] picks out PAN, bill number, date and total,
 * 3. if something is still missing and an AI model is downloaded, the on-device model fills the
 *    gaps; its answers are only kept when they appear in the text ([BillAiPrompt]).
 */
@Singleton
class BillScanner @Inject constructor(
    private val recognizer: BillTextRecognizer,
    private val llmService: LlmService,
    private val modelRepository: ModelRepository
) {
    val canReadText: Boolean get() = recognizer.isAvailable

    /** True when the first scan will download the ~5 MB language files. */
    fun needsDownload(): Boolean = recognizer.needsLanguageFiles()

    suspend fun scan(uri: Uri): BillScanResult {
        if (recognizer.needsLanguageFiles()) {
            try {
                recognizer.downloadLanguageFiles()
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Language file download failed", e)
                return BillScanResult(
                    BillExtraction(),
                    textFound = false,
                    problem = "Connect to the internet once to download the text-reading files (5 MB), then scan again."
                )
            }
        }
        val text = recognizer.recognize(uri) ?: return BillScanResult(BillExtraction(), textFound = false)
        val parsed = BillTextParser.parse(text)
        val complete = parsed.sellerName != null && parsed.sellerPan != null &&
            parsed.billNumber != null && parsed.billDate != null && parsed.amount != null
        if (complete) return BillScanResult(parsed, textFound = true)

        val ai = askModel(text) ?: return BillScanResult(parsed, textFound = true)
        val merged = parsed.fillGapsFrom(ai)
        return BillScanResult(merged.copy(usedAi = merged != parsed), textFound = true)
    }

    private suspend fun askModel(text: String): BillExtraction? {
        if (!modelRepository.isModelDownloaded()) return null
        return try {
            if (!llmService.isInitialized()) {
                val file = modelRepository.getModelFile()
                if (!file.exists()) return null
                llmService.initialize(file.absolutePath, modelRepository.contextTokens()).getOrNull() ?: return null
            }
            val reply = withTimeoutOrNull(AI_TIMEOUT_MS) {
                llmService.generateResponse(BillAiPrompt.build(text)).getOrNull()
            } ?: return null
            BillAiPrompt.parse(reply, text)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.e(TAG, "On-device model could not read the bill", e)
            null
        }
    }

    private companion object {
        const val TAG = "BillScanner"
        const val AI_TIMEOUT_MS = 60_000L
    }
}
