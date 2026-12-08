package com.prarambha.hisabsathi.presentation.ui.features.settings.aimodels

import androidx.lifecycle.ViewModel
import com.prarambha.hisabsathi.data.ai.byok.ByokConfig
import com.prarambha.hisabsathi.data.ai.byok.ByokProtocol
import com.prarambha.hisabsathi.data.ai.byok.ByokProvider
import com.prarambha.hisabsathi.data.ai.byok.ByokSettings
import com.prarambha.hisabsathi.data.ai.byok.ByokState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class ByokViewModel @Inject constructor(
    private val settings: ByokSettings,
) : ViewModel() {

    val state: StateFlow<ByokState> = settings.state

    /** Saves provider, URL, model and (if typed) a new key. Returns an error to show, or null. */
    fun save(provider: ByokProvider, baseUrl: String, model: String, newKey: String): String? {
        val url = baseUrl.trim().ifEmpty { provider.defaultBaseUrl }
        ByokProtocol.baseUrlProblem(url)?.let { return it }
        if (model.isBlank()) return "Enter a model name"
        if (newKey.isBlank() && !state.value.hasKey) return "Paste your API key"
        settings.setConfig(ByokConfig(provider, url, model.trim()))
        if (newKey.isNotBlank()) settings.saveKey(newKey)
        return null
    }

    fun acceptDisclosure() {
        settings.acceptDisclosure(state.value.config.host)
        settings.setEnabled(true)
    }

    fun turnOff() = settings.setEnabled(false)

    fun forget() = settings.forget()
}
