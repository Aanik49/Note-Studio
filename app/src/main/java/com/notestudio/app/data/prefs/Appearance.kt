package com.notestudio.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class NoteFont(val label: String) { DEFAULT("Default"), SERIF("Serif"), MONO("Mono") }

/** Kept modest: the home cards have fixed heights. */
val TEXT_SCALES = listOf(0.9f to "Small", 1f to "Normal", 1.15f to "Large")

val RETENTION_CHOICES = listOf(7, 30, 90).map { it to "$it days" }

data class Appearance(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val font: NoteFont = NoteFont.DEFAULT,
    val textScale: Float = 1f,
    val grid: Boolean = false,
    /** How long a note stays in Recently deleted. */
    val retentionDays: Int = 30,
)

private val THEME = stringPreferencesKey("theme")
private val FONT = stringPreferencesKey("font")
private val TEXT_SCALE = floatPreferencesKey("textScale")
private val GRID = booleanPreferencesKey("grid")
private val RETENTION = intPreferencesKey("retentionDays")

private fun Preferences.appearance(): Appearance {
    val default = Appearance()
    return Appearance(
        theme = ThemeMode.entries.firstOrNull { it.name == this[THEME] } ?: default.theme,
        font = NoteFont.entries.firstOrNull { it.name == this[FONT] } ?: default.font,
        textScale = this[TEXT_SCALE] ?: default.textScale,
        grid = this[GRID] ?: default.grid,
        retentionDays = this[RETENTION] ?: default.retentionDays,
    )
}

class AppearancePrefs(private val context: Context) {
    val value = context.dataStore.data.map { it.appearance() }

    suspend fun change(transform: (Appearance) -> Appearance) {
        context.dataStore.edit {
            val next = transform(it.appearance())
            it[THEME] = next.theme.name
            it[FONT] = next.font.name
            it[TEXT_SCALE] = next.textScale
            it[GRID] = next.grid
            it[RETENTION] = next.retentionDays
        }
    }
}
