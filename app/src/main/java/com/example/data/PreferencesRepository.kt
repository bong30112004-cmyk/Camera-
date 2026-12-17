package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AspectRatioOption
import com.example.model.IosFilterPreset
import com.example.model.PerformanceProfile
import com.example.model.PhotographicStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.luminaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "luminacam_preferences"
)

data class UserCameraPreferences(
    val showGrid: Boolean = true,
    val hapticFeedback: Boolean = true,
    val mirrorFrontCamera: Boolean = true,
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val selectedStyle: PhotographicStyle = PhotographicStyle.STANDARD,
    val styleTone: Float = 0f,
    val styleWarmth: Float = 0f,
    val selectedFilter: IosFilterPreset = IosFilterPreset.ORIGINAL
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val MIRROR_FRONT = booleanPreferencesKey("mirror_front")
        val PERFORMANCE_PROFILE = stringPreferencesKey("performance_profile")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val PHOTOGRAPHIC_STYLE = stringPreferencesKey("photographic_style")
        val STYLE_TONE = floatPreferencesKey("style_tone")
        val STYLE_WARMTH = floatPreferencesKey("style_warmth")
        val FILTER_PRESET = stringPreferencesKey("filter_preset")
    }

    val preferencesFlow: Flow<UserCameraPreferences> = context.luminaDataStore.data.map { prefs ->
        UserCameraPreferences(
            showGrid = prefs[Keys.SHOW_GRID] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            mirrorFrontCamera = prefs[Keys.MIRROR_FRONT] ?: true,
            performanceProfile = PerformanceProfile.fromId(prefs[Keys.PERFORMANCE_PROFILE]),
            aspectRatio = AspectRatioOption.fromId(prefs[Keys.ASPECT_RATIO]),
            selectedStyle = PhotographicStyle.fromId(prefs[Keys.PHOTOGRAPHIC_STYLE]),
            styleTone = prefs[Keys.STYLE_TONE] ?: 0f,
            styleWarmth = prefs[Keys.STYLE_WARMTH] ?: 0f,
            selectedFilter = IosFilterPreset.fromId(prefs[Keys.FILTER_PRESET])
        )
    }

    suspend fun setShowGrid(enabled: Boolean) {
        context.luminaDataStore.edit { it[Keys.SHOW_GRID] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.luminaDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setMirrorFrontCamera(enabled: Boolean) {
        context.luminaDataStore.edit { it[Keys.MIRROR_FRONT] = enabled }
    }

    suspend fun setPerformanceProfile(profile: PerformanceProfile) {
        context.luminaDataStore.edit { it[Keys.PERFORMANCE_PROFILE] = profile.id }
    }

    suspend fun setAspectRatio(aspectRatio: AspectRatioOption) {
        context.luminaDataStore.edit { it[Keys.ASPECT_RATIO] = aspectRatio.id }
    }

    suspend fun setPhotographicStyle(style: PhotographicStyle, tone: Float, warmth: Float) {
        context.luminaDataStore.edit {
            it[Keys.PHOTOGRAPHIC_STYLE] = style.id
            it[Keys.STYLE_TONE] = tone
            it[Keys.STYLE_WARMTH] = warmth
        }
    }

    suspend fun setFilterPreset(filter: IosFilterPreset) {
        context.luminaDataStore.edit { it[Keys.FILTER_PRESET] = filter.id }
    }
}
