package com.notestudio.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalDarkTheme
import com.notestudio.app.ui.theme.NoteColor

/**
 * The background of the writing screens: a wash from the note's color at the top, with two soft glows.
 * Drawn, not an image, so it works in both themes and at any size.
 */
@Composable
fun Modifier.pageBackground(colorKey: String = NoteColor.DEFAULT.key): Modifier {
    val colors = LocalAppColors.current
    val dark = LocalDarkTheme.current
    val note = NoteColor.of(colorKey)
    val tint = when {
        note != NoteColor.DEFAULT -> note.color(dark)
        dark -> Color(0xFF241D42)
        else -> Color(0xFFE9E0FF)
    }
    val base = if (note == NoteColor.DEFAULT) colors.background else lerp(note.color(dark), colors.background, 0.55f)
    val glow = colors.accent.copy(alpha = 0.10f)
    val warm = Color(0xFFFF8FB1).copy(alpha = if (dark) 0.05f else 0.09f)
    return drawBehind {
        drawRect(base)
        drawRect(Brush.verticalGradient(listOf(tint, base), endY = size.height * 0.45f))
        fun glowAt(color: Color, center: Offset, radius: Float) =
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
        glowAt(glow, Offset(size.width, size.height * 0.08f), size.width * 0.6f)
        glowAt(warm, Offset(0f, size.height * 0.82f), size.width * 0.7f)
    }
}

/** A floating circle for a screen's top actions. */
@Composable
fun RoundButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier
            .size(44.dp)
            .card(46, colors.card, colors.cardBorder)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}
