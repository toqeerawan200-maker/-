package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "al_baheth_settings")

enum class ThemeMode(val id: String, val urduLabel: String) {
    SYSTEM("system", "سسٹم کے مطابق"),
    LIGHT("light", "روشن (Light)"),
    DARK("dark", "تاریک (Dark)");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class FontStyleOption(val id: String, val urduLabel: String) {
    NASKH("naskh", "اردو نسخ (واضح)"),
    NASTALIQ("nastaliq", "اردو نستعلیق"),
    AMIRI("amiri", "عربی امیری (کلاسیکی)");

    companion object {
        fun fromId(id: String?): FontStyleOption = entries.firstOrNull { it.id == id } ?: NASKH
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontSizeSp: Float = 16f,
    val fontStyle: FontStyleOption = FontStyleOption.NASKH,
    val githubRepoSlug: String = BuildConfig.GITHUB_REPO_SLUG,
    val lastInstalledReleasePublishedAt: String = ""
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val GITHUB_REPO = stringPreferencesKey("github_repo_slug")
        val LAST_RELEASE_AT = stringPreferencesKey("last_release_published_at")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE]),
                fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 16f).coerceIn(13f, 28f),
                fontStyle = FontStyleOption.fromId(prefs[Keys.FONT_STYLE]),
                githubRepoSlug = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() }
                    ?: BuildConfig.GITHUB_REPO_SLUG,
                lastInstalledReleasePublishedAt = prefs[Keys.LAST_RELEASE_AT].orEmpty()
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setFontSizeSp(sizeSp: Float) {
        context.settingsDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(13f, 28f) }
    }

    suspend fun setFontStyle(style: FontStyleOption) {
        context.settingsDataStore.edit { it[Keys.FONT_STYLE] = style.id }
    }

    suspend fun setGithubRepoSlug(slug: String) {
        context.settingsDataStore.edit { it[Keys.GITHUB_REPO] = slug.trim() }
    }

    suspend fun setLastInstalledReleasePublishedAt(publishedAt: String) {
        context.settingsDataStore.edit { it[Keys.LAST_RELEASE_AT] = publishedAt.trim() }
    }
}
