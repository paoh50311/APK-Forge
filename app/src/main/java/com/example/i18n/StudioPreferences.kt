package com.example.i18n

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "apk_forge_prefs")

class StudioPreferences(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("app_language")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyCertCn = stringPreferencesKey("cert_cn")
    private val keyCertOrg = stringPreferencesKey("cert_org")
    private val keyCertOu = stringPreferencesKey("cert_ou")
    private val keyCertCountry = stringPreferencesKey("cert_country")

    val languageFlow: Flow<AppLanguage> = context.studioDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[keyLanguage])
    }

    val themeModeFlow: Flow<ThemeMode> = context.studioDataStore.data.map { prefs ->
        ThemeMode.fromCode(prefs[keyThemeMode])
    }

    val certConfigFlow: Flow<CertSubjectConfig> = context.studioDataStore.data.map { prefs ->
        CertSubjectConfig(
            commonName = prefs[keyCertCn] ?: "APK Forge Studio",
            organization = prefs[keyCertOrg] ?: "Mobile Craft",
            orgUnit = prefs[keyCertOu] ?: "Engineering",
            country = prefs[keyCertCountry] ?: "MM",
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.studioDataStore.edit { it[keyLanguage] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.studioDataStore.edit { it[keyThemeMode] = mode.code }
    }

    suspend fun saveCertConfig(config: CertSubjectConfig) {
        context.studioDataStore.edit {
            it[keyCertCn] = config.commonName
            it[keyCertOrg] = config.organization
            it[keyCertOu] = config.orgUnit
            it[keyCertCountry] = config.country
        }
    }
}

data class CertSubjectConfig(
    val commonName: String = "APK Forge Studio",
    val organization: String = "Mobile Craft",
    val orgUnit: String = "Engineering",
    val country: String = "MM",
)
