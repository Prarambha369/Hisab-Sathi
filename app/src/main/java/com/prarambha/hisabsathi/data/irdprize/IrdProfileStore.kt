package com.prarambha.hisabsathi.data.irdprize

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The customer details the IRD enrollment form asks for. Stored only on the phone. */
data class IrdProfile(
    val name: String = "",
    val mobile: String = "",
    val address: String = ""
)

private val Context.irdProfileDataStore: DataStore<Preferences> by preferencesDataStore(name = "ird_profile")

@Singleton
class IrdProfileStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val nameKey = stringPreferencesKey("name")
    private val mobileKey = stringPreferencesKey("mobile")
    private val addressKey = stringPreferencesKey("address")

    val profile: Flow<IrdProfile> = context.irdProfileDataStore.data.map { p ->
        IrdProfile(p[nameKey].orEmpty(), p[mobileKey].orEmpty(), p[addressKey].orEmpty())
    }

    suspend fun current(): IrdProfile = profile.first()

    suspend fun save(profile: IrdProfile) {
        context.irdProfileDataStore.edit { p ->
            p[nameKey] = profile.name.trim()
            p[mobileKey] = profile.mobile.trim()
            p[addressKey] = profile.address.trim()
        }
    }

    suspend fun clear() {
        context.irdProfileDataStore.edit { it.clear() }
    }
}
