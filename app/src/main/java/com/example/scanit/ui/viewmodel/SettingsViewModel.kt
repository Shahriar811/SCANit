package com.example.scanit.ui.viewmodel

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.scanit.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SettingsViewModel(private val dataStore: DataStore<Preferences>) : ViewModel() {

    companion object {
        const val GROQ_MODEL = "openai/gpt-oss-120b"
        const val DEFAULT_GLASS_INTENSITY = 75
        val GLASS_INTENSITY_STEPS = listOf(25, 50, 75, 100)
    }

    private val isDarkThemeKey = booleanPreferencesKey("is_dark_theme")
    private val pdfPageSizeKey = stringPreferencesKey("pdf_page_size")
    private val ocrIgnoreNumbersKey = booleanPreferencesKey("ocr_ignore_numbers")
    private val glassIntensityKey = intPreferencesKey("glass_intensity")

    val isDarkTheme: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[isDarkThemeKey] ?: true
    }

    val pdfPageSize: Flow<String> = dataStore.data.map { preferences ->
        preferences[pdfPageSizeKey] ?: "A4"
    }

    val ocrIgnoreNumbers: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[ocrIgnoreNumbersKey] ?: false
    }

    val glassIntensity: Flow<Int> = dataStore.data.map { preferences ->
        val stored = preferences[glassIntensityKey] ?: DEFAULT_GLASS_INTENSITY
        GLASS_INTENSITY_STEPS.minByOrNull { kotlin.math.abs(it - stored) } ?: DEFAULT_GLASS_INTENSITY
    }

    val groqApiKey: String
        get() = BuildConfig.GROQ_API_KEY

    fun setDarkTheme(isDarkTheme: Boolean) {
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences[isDarkThemeKey] = isDarkTheme
            }
        }
    }

    fun setPdfPageSize(size: String) {
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences[pdfPageSizeKey] = size
            }
        }
    }

    fun setOcrIgnoreNumbers(ignore: Boolean) {
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences[ocrIgnoreNumbersKey] = ignore
            }
        }
    }

    fun setGlassIntensity(intensity: Int) {
        val snapped = GLASS_INTENSITY_STEPS.minByOrNull { kotlin.math.abs(it - intensity) } ?: DEFAULT_GLASS_INTENSITY
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences[glassIntensityKey] = snapped
            }
        }
    }
}
