package com.bekode.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bekode.app.core.AppLanguage
import com.bekode.app.core.RenderPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mpiforDataStore by preferencesDataStore(name = "mpifor_settings")

data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val activeProviderId: String = "",
    val activeModelId: String = "",
    val activeBaseUrl: String = "",
    val fallbackProviderId: String = "",
    val modelFallback: Boolean = false,
    val visionFramePermission: Boolean = true,
    val allowWebMedia: Boolean = false,
    val defaultRenderPreset: RenderPreset = RenderPreset.FULL_HD_30,
    val previewQuality: String = "720p",
    val lowRamSafeMode: Boolean = true,
    val externalProducerUrl: String = "",
    val tinyAsrLanguage: String = "ru",
    val autoDetectTinyLid: Boolean = true,
    val sileroVadThreshold: Float = 0.45f,
    val githubRepo: String = "",
    val githubBranch: String = "main",
)

class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.mpiforDataStore.data.map { prefs ->
        val langCode = prefs[KEY_LANGUAGE] ?: AppLanguage.SYSTEM.code
        val presetId = prefs[KEY_RENDER_PRESET] ?: RenderPreset.FULL_HD_30.id
        AppSettings(
            language = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.SYSTEM,
            activeProviderId = prefs[KEY_ACTIVE_PROVIDER] ?: "",
            activeModelId = prefs[KEY_ACTIVE_MODEL] ?: "",
            activeBaseUrl = prefs[KEY_ACTIVE_BASE_URL] ?: "",
            fallbackProviderId = prefs[KEY_FALLBACK_PROVIDER] ?: "",
            modelFallback = prefs[KEY_MODEL_FALLBACK] ?: false,
            visionFramePermission = prefs[KEY_VISION_PERMISSION] ?: true,
            allowWebMedia = prefs[KEY_ALLOW_WEB_MEDIA] ?: false,
            defaultRenderPreset = RenderPreset.entries.firstOrNull { it.id == presetId } ?: RenderPreset.FULL_HD_30,
            previewQuality = prefs[KEY_PREVIEW_QUALITY] ?: "720p",
            lowRamSafeMode = prefs[KEY_LOW_RAM_SAFE] ?: true,
            externalProducerUrl = prefs[KEY_EXTERNAL_PRODUCER_URL] ?: "",
            tinyAsrLanguage = prefs[KEY_TINYASR_LANG] ?: "ru",
            autoDetectTinyLid = prefs[KEY_TINYASR_LID] ?: true,
            sileroVadThreshold = prefs[KEY_VAD_THRESHOLD] ?: 0.45f,
            githubRepo = prefs[KEY_GITHUB_REPO] ?: "",
            githubBranch = prefs[KEY_GITHUB_BRANCH] ?: "main",
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.mpiforDataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setActiveProvider(providerId: String, modelId: String, baseUrl: String) {
        context.mpiforDataStore.edit {
            it[KEY_ACTIVE_PROVIDER] = providerId
            it[KEY_ACTIVE_MODEL] = modelId
            it[KEY_ACTIVE_BASE_URL] = baseUrl
        }
    }

    suspend fun setModelFallback(enabled: Boolean) {
        context.mpiforDataStore.edit { it[KEY_MODEL_FALLBACK] = enabled }
    }

    suspend fun setVisionFramePermission(enabled: Boolean) {
        context.mpiforDataStore.edit { it[KEY_VISION_PERMISSION] = enabled }
    }

    suspend fun setAllowWebMedia(enabled: Boolean) {
        context.mpiforDataStore.edit { it[KEY_ALLOW_WEB_MEDIA] = enabled }
    }

    suspend fun setRenderPreset(preset: RenderPreset) {
        context.mpiforDataStore.edit { it[KEY_RENDER_PRESET] = preset.id }
    }

    suspend fun setPreviewQuality(quality: String) {
        context.mpiforDataStore.edit { it[KEY_PREVIEW_QUALITY] = quality }
    }

    suspend fun setLowRamSafeMode(enabled: Boolean) {
        context.mpiforDataStore.edit { it[KEY_LOW_RAM_SAFE] = enabled }
    }

    suspend fun setExternalProducerUrl(url: String) {
        context.mpiforDataStore.edit { it[KEY_EXTERNAL_PRODUCER_URL] = url.trim() }
    }

    suspend fun setTinyAsrLanguage(lang: String) {
        context.mpiforDataStore.edit { it[KEY_TINYASR_LANG] = lang }
    }

    suspend fun setAutoDetectTinyLid(enabled: Boolean) {
        context.mpiforDataStore.edit { it[KEY_TINYASR_LID] = enabled }
    }

    suspend fun setSileroVadThreshold(value: Float) {
        context.mpiforDataStore.edit { it[KEY_VAD_THRESHOLD] = value.coerceIn(0.1f, 0.95f) }
    }

    suspend fun setGitHubTarget(repo: String, branch: String) {
        context.mpiforDataStore.edit {
            it[KEY_GITHUB_REPO] = repo.trim()
            it[KEY_GITHUB_BRANCH] = branch.trim().ifBlank { "main" }
        }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        private val KEY_ACTIVE_MODEL = stringPreferencesKey("active_model")
        private val KEY_ACTIVE_BASE_URL = stringPreferencesKey("active_base_url")
        private val KEY_FALLBACK_PROVIDER = stringPreferencesKey("fallback_provider")
        private val KEY_MODEL_FALLBACK = booleanPreferencesKey("model_fallback")
        private val KEY_VISION_PERMISSION = booleanPreferencesKey("vision_permission")
        private val KEY_ALLOW_WEB_MEDIA = booleanPreferencesKey("allow_web_media")
        private val KEY_RENDER_PRESET = stringPreferencesKey("render_preset")
        private val KEY_PREVIEW_QUALITY = stringPreferencesKey("preview_quality")
        private val KEY_LOW_RAM_SAFE = booleanPreferencesKey("low_ram_safe")
        private val KEY_EXTERNAL_PRODUCER_URL = stringPreferencesKey("external_producer_url")
        private val KEY_TINYASR_LANG = stringPreferencesKey("tinyasr_lang")
        private val KEY_TINYASR_LID = booleanPreferencesKey("tinyasr_lid")
        private val KEY_VAD_THRESHOLD = floatPreferencesKey("silero_vad_threshold")
        private val KEY_GITHUB_REPO = stringPreferencesKey("github_repo")
        private val KEY_GITHUB_BRANCH = stringPreferencesKey("github_branch")
    }
}
