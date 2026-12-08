package com.prarambha.hisabsathi.data.ai.byok

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Kill switch for the whole BYOK feature. Even when true, nothing leaves the phone until the
 * user saves a key and accepts [ByokDisclosure] for that host (see [ByokState.active]).
 */
object ByokFeature {
    const val ENABLED = true
}

data class ByokState(
    val enabled: Boolean = false,
    val config: ByokConfig = ByokConfig(
        ByokProvider.OPENAI_COMPATIBLE,
        ByokProvider.OPENAI_COMPATIBLE.defaultBaseUrl,
        ByokProvider.OPENAI_COMPATIBLE.defaultModel,
    ),
    /** When the user accepted the "what leaves your phone" disclosure for [ByokConfig.host]; 0 = never. */
    val disclosureAcceptedAt: Long = 0L,
    val acceptedHost: String = "",
    val hasKey: Boolean = false,
) {
    /** Cloud chat is used only with the flag on, a key, and consent given for the current host. */
    val active: Boolean
        get() = ByokFeature.ENABLED && enabled && hasKey && disclosureAcceptedAt > 0 && acceptedHost == config.host
}

/**
 * Non-secret BYOK settings (provider, URL, model, consent). The API key itself is in [ByokKeyStore].
 * Changing the provider URL to a new host withdraws consent until the user accepts again.
 */
@Singleton
class ByokSettings @Inject constructor(
    @ApplicationContext context: Context,
    private val keyStore: ByokKeyStore,
) {
    private val prefs = context.getSharedPreferences("byok_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ByokState> = _state.asStateFlow()

    fun setConfig(config: ByokConfig) {
        prefs.edit()
            .putString(PROVIDER, config.provider.name)
            .putString(BASE_URL, config.baseUrl.trim())
            .putString(MODEL, config.model.trim())
            .apply()
        refresh()
    }

    fun acceptDisclosure(host: String) {
        prefs.edit().putLong(ACCEPTED_AT, System.currentTimeMillis()).putString(ACCEPTED_HOST, host).apply()
        refresh()
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(ENABLED, enabled).apply()
        refresh()
    }

    fun saveKey(apiKey: String) {
        keyStore.save(apiKey)
        refresh()
    }

    /** Turns BYOK off and forgets the key and consent. */
    fun forget() {
        keyStore.clear()
        prefs.edit().clear().apply()
        refresh()
    }

    private fun refresh() {
        _state.value = read()
    }

    private fun read(): ByokState {
        val provider = runCatching { ByokProvider.valueOf(prefs.getString(PROVIDER, null) ?: "") }
            .getOrDefault(ByokProvider.OPENAI_COMPATIBLE)
        return ByokState(
            enabled = prefs.getBoolean(ENABLED, false),
            config = ByokConfig(
                provider,
                prefs.getString(BASE_URL, null) ?: provider.defaultBaseUrl,
                prefs.getString(MODEL, null) ?: provider.defaultModel,
            ),
            disclosureAcceptedAt = prefs.getLong(ACCEPTED_AT, 0L),
            acceptedHost = prefs.getString(ACCEPTED_HOST, "") ?: "",
            hasKey = keyStore.hasKey(),
        )
    }

    private companion object {
        const val ENABLED = "enabled"
        const val PROVIDER = "provider"
        const val BASE_URL = "base_url"
        const val MODEL = "model"
        const val ACCEPTED_AT = "disclosure_accepted_at"
        const val ACCEPTED_HOST = "disclosure_accepted_host"
    }
}
