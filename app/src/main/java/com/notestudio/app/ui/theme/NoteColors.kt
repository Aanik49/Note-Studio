package com.notestudio.app.ui.theme

import androidx.compose.ui.graphics.Color

/** Notes store the key, so each theme can map it. */
enum class NoteColor(val key: String, val label: String, val light: Color, val dark: Color) {
    DEFAULT("default", "Default", Color(0xFFFCFBFE), Color(0xFF1E1B2E)),
    ROSE("rose", "Rose", Color(0xFFFFE4EF), Color(0xFF3A1F2C)),
    PEACH("peach", "Peach", Color(0xFFFFEBDD), Color(0xFF3A2A1E)),
    LEMON("lemon", "Lemon", Color(0xFFFFF6CC), Color(0xFF35301A)),
    MINT("mint", "Mint", Color(0xFFDFF8EC), Color(0xFF1A3328)),
    SKY("sky", "Sky", Color(0xFFE0F0FF), Color(0xFF1A2A3D));

    fun color(isDark: Boolean): Color = if (isDark) dark else light

    companion object {
        fun of(key: String): NoteColor = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
