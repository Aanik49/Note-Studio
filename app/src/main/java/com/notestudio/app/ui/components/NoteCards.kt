package com.notestudio.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.notestudio.app.R
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.attachmentSummary
import com.notestudio.app.domain.timeLabel
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalDarkTheme
import com.notestudio.app.ui.theme.NoteColor
import com.notestudio.app.ui.theme.mdp
import com.notestudio.app.ui.theme.msp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What a note card can do with its note. */
class NoteActions(
    val open: (Note) -> Unit,
    val togglePin: (Note) -> Unit,
    val share: (Note) -> Unit,
    val delete: (Note) -> Unit,
)

private val REMINDER_TIME = DateTimeFormatter.ofPattern("d MMM, h:mm a")
private val CardShadow = Color(0x668A6BE0)

fun Modifier.card(corner: Int, color: Color, border: Color): Modifier {
    val shape = RoundedCornerShape(corner.mdp)
    return shadow(8.mdp, shape, ambientColor = CardShadow, spotColor = CardShadow)
        .clip(shape).background(color).border(1.mdp, border, shape)
}

/** Cards have a fixed height, so larger text needs a taller card. */
@Composable
private fun textGrowth() = LocalDensity.current.fontScale.coerceAtLeast(1f)

@Composable
fun PinnedCard(note: Note, actions: NoteActions) {
    val colors = LocalAppColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(192.mdp * textGrowth())
            .card(32, colors.pinned, colors.pinnedBar.copy(alpha = 0.35f))
            .clickable { actions.open(note) },
    ) {
        // Light background baked into the art, as on the home screen.
        if (!LocalDarkTheme.current) {
            Image(
                painterResource(R.drawable.pinned_art),
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).size(301.mdp, 190.mdp),
            )
        }
        Box(Modifier.fillMaxHeight().width(10.mdp).background(colors.pinnedBar))
        Column(Modifier.padding(start = 45.mdp, top = 34.mdp, end = 250.mdp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_pin), null, Modifier.size(30.mdp), tint = colors.accent)
                Text(
                    note.displayTitle, Modifier.padding(start = 14.mdp),
                    color = colors.heading, fontSize = 30.msp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                note.content.replace('\n', ' '), Modifier.padding(top = 8.mdp), color = colors.muted,
                fontSize = 27.msp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TimeRow(note, Modifier.padding(top = 18.mdp))
        }
        Overflow(note, actions, Modifier.align(Alignment.CenterEnd).padding(end = 18.mdp))
    }
}

/** [menu] replaces the default overflow menu, for screens such as the trash. */
@Composable
fun NoteCard(note: Note, actions: NoteActions, menu: List<Pair<String, () -> Unit>>? = null) {
    val colors = LocalAppColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(194.mdp * textGrowth())
            .card(32, NoteColor.of(note.colorKey).color(LocalDarkTheme.current), colors.cardBorder)
            .clickable { actions.open(note) },
    ) {
        Row(Modifier.padding(start = 29.mdp, top = 31.mdp)) {
            Image(
                painterResource(thumbnail(note)),
                contentDescription = null,
                modifier = Modifier.size(132.mdp).clip(RoundedCornerShape(26.mdp)),
            )
            Column(Modifier.padding(start = 34.mdp, end = 70.mdp).offset(y = (-5).mdp)) {
                Text(
                    note.displayTitle, color = colors.heading, fontSize = 31.msp, lineHeight = 40.msp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    note.content.replace('\n', ' '), color = colors.muted, fontSize = 27.5f.msp,
                    lineHeight = 36.msp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                note.tags.firstOrNull()?.let { TagChip(it) }
                TimeRow(note, Modifier.padding(top = 7.mdp))
            }
        }
        Overflow(note, actions, Modifier.align(Alignment.TopEnd).padding(top = 28.mdp, end = 18.mdp), menu)
    }
}

/** Half as wide as [NoteCard], so it has no thumbnail and shows more text instead. */
@Composable
fun GridCard(note: Note, actions: NoteActions) {
    val colors = LocalAppColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(300.mdp * textGrowth())
            .card(32, NoteColor.of(note.colorKey).color(LocalDarkTheme.current), colors.cardBorder)
            .clickable { actions.open(note) },
    ) {
        Column(Modifier.padding(start = 24.mdp, top = 28.mdp, end = 24.mdp)) {
            Text(
                note.displayTitle, Modifier.padding(end = 40.mdp), color = colors.heading, fontSize = 30.msp,
                lineHeight = 38.msp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                note.content, Modifier.padding(top = 8.mdp), color = colors.muted, fontSize = 26.msp,
                lineHeight = 34.msp, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            timeLabel(note.updatedAt, System.currentTimeMillis()),
            Modifier.align(Alignment.BottomStart).padding(24.mdp), color = colors.muted, fontSize = 21.msp,
        )
        Overflow(note, actions, Modifier.align(Alignment.TopEnd).padding(top = 20.mdp, end = 10.mdp))
    }
}

@Composable
fun EmptyState(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 80.mdp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = LocalAppColors.current.muted, fontSize = 30.msp)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

private fun thumbnail(note: Note): Int = when {
    note.type == NoteType.CHECKLIST -> R.drawable.thumb_list
    "Travel" in note.tags -> R.drawable.thumb_mountains
    "Personal" in note.tags -> R.drawable.thumb_heart
    else -> R.drawable.quick_0
}

@Composable
private fun TagChip(tag: String) {
    val (background, text) = when (tag) {
        "List" -> Color(0xFFCFF8E8) to Color(0xFF079A5E)
        "Travel" -> Color(0xFFD3EBFF) to Color(0xFF1668D6)
        "Personal" -> Color(0xFFFFD8E9) to Color(0xFFD81B72)
        else -> Color(0xFFEDE3FD) to Color(0xFF6A3BE1)
    }
    Text(
        tag,
        Modifier
            .padding(top = 3.mdp)
            .clip(RoundedCornerShape(14.mdp))
            .background(background)
            .padding(horizontal = 11.mdp),
        color = text, fontSize = 20.msp, lineHeight = 30.msp, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun TimeRow(note: Note, modifier: Modifier = Modifier) {
    val muted = LocalAppColors.current.muted
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_clock), null, Modifier.size(22.mdp), tint = muted)
        Text(
            timeLabel(note.updatedAt, System.currentTimeMillis()) +
                note.reminderAt?.let { "  ·  ⏰ " + REMINDER_TIME.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }.orEmpty() +
                attachmentSummary(note.attachments).let { if (it.isEmpty()) "" else "  ·  $it" },
            Modifier.padding(start = 10.mdp),
            color = muted, fontSize = 21.msp, lineHeight = 28.msp,
        )
    }
}

@Composable
private fun Overflow(
    note: Note,
    actions: NoteActions,
    modifier: Modifier,
    menu: List<Pair<String, () -> Unit>>? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val tint = LocalAppColors.current.heading
    val items: List<Pair<String, () -> Unit>> = menu ?: listOfNotNull(
        (if (note.isPinned) "Unpin" else "Pin") to { actions.togglePin(note) },
        // A private note is shared only from inside it, after the PIN.
        ("Share" to { actions.share(note) }).takeIf { !note.isLocked },
        "Delete" to { actions.delete(note) },
    )
    Box(modifier) {
        Column(
            Modifier
                .size(40.mdp, 60.mdp)
                .clickable(role = Role.Button) { open = true }
                .semantics { contentDescription = "Note options" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.mdp, Alignment.CenterVertically),
        ) {
            repeat(3) { Box(Modifier.size(6.mdp).clip(CircleShape).background(tint)) }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}
