package com.notestudio.app.ui.home

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.notestudio.app.R
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.greetingFor
import com.notestudio.app.ui.components.EmptyState
import com.notestudio.app.ui.components.NoteActions
import com.notestudio.app.ui.components.NoteCard
import com.notestudio.app.ui.components.PinnedCard
import com.notestudio.app.ui.components.card
import com.notestudio.app.ui.editor.Tool
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalDarkTheme
import com.notestudio.app.ui.theme.mdp
import com.notestudio.app.ui.theme.msp
import java.time.LocalTime

private data class QuickAction(
    val label: String,
    val createLabel: String,
    @param:DrawableRes val art: Int,
    /** What the new note opens with, or null for plain notes. */
    val tool: Tool? = null,
)

private val quickActions = listOf(
    QuickAction("New Note", "Text Note", R.drawable.quick_0),
    QuickAction("Checklist", "Checklist", R.drawable.quick_1),
    QuickAction("Photo", "Photo Note", R.drawable.quick_2, Tool.PHOTO),
    QuickAction("Voice", "Voice Note", R.drawable.quick_3, Tool.VOICE),
    QuickAction("Drawing", "Drawing Note", R.drawable.quick_4, Tool.DRAW),
)

/** Announces a control whose feature is not built yet. */
private typealias Pending = (feature: String, phase: Int) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    insets: PaddingValues,
    notes: List<Note>?,
    actions: NoteActions,
    onNewNote: () -> Unit,
    onNewChecklist: () -> Unit,
    onNewWith: (Tool) -> Unit,
    onSeeAll: (pinnedOnly: Boolean) -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val pending: Pending = { feature, phase ->
        Toast.makeText(context, "$feature arrives in Phase $phase", Toast.LENGTH_SHORT).show()
    }
    var creating by rememberSaveable { mutableStateOf(false) }
    val create: (QuickAction) -> Unit = {
        when {
            it.tool != null -> onNewWith(it.tool)
            it.art == R.drawable.quick_1 -> onNewChecklist()
            else -> onNewNote()
        }
    }
    val (pinned, recent) = notes.orEmpty().partition { it.isPinned }

    Box(Modifier.fillMaxSize().padding(bottom = insets.calculateBottomPadding())) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().statusBarsPadding()) {
                // The wave starts at mock y=160, i.e. 85 px below the 75 px status bar.
                // The art has a light background baked in, so dark mode goes without it.
                if (!LocalDarkTheme.current) {
                    Image(
                        painterResource(R.drawable.home_wave),
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.TopEnd).offset(y = 85.mdp).size(322.mdp, 250.mdp),
                    )
                }
                Column(Modifier.padding(horizontal = 41.mdp)) {
                    Spacer(Modifier.height(10.mdp))
                    Header(onPremium = { pending("Premium", 9) }, onSettings = onSettings)
                    Spacer(Modifier.height(46.mdp))
                    Text(
                        "${greetingFor(LocalTime.now().hour)} 👋",
                        color = colors.heading, fontSize = 55.msp, lineHeight = 62.msp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                    Text("Let's make today productive.", color = colors.muted, fontSize = 31.5f.msp, lineHeight = 40.msp)
                    Spacer(Modifier.height(29.mdp))
                    SearchField(onClick = onSearch)
                    Spacer(Modifier.height(22.mdp))
                    QuickActions(create)
                    if (pinned.isNotEmpty()) {
                        Spacer(Modifier.height(50.mdp))
                        SectionTitle(R.drawable.ic_pin, "Pinned Notes") { onSeeAll(true) }
                        Spacer(Modifier.height(20.mdp))
                        PinnedCard(pinned.first(), actions)
                    }
                    if (recent.isNotEmpty()) {
                        Spacer(Modifier.height(48.mdp))
                        SectionTitle(R.drawable.ic_clock_section, "Recent Notes") { onSeeAll(false) }
                        Spacer(Modifier.height(20.mdp))
                        Column(verticalArrangement = Arrangement.spacedBy(18.mdp)) {
                            recent.take(10).forEach { NoteCard(it, actions) }
                        }
                    }
                    // Null means still loading, which must not flash the empty state.
                    if (notes != null && notes.isEmpty()) {
                        EmptyState("No notes yet", "Write your first note", onNewNote)
                    }
                    Spacer(Modifier.height(30.mdp))
                }
            }
        }
        CreateButton(
            Modifier.align(Alignment.BottomEnd).padding(end = 39.mdp, bottom = 29.mdp),
            onClick = { creating = true },
        )
    }

    if (creating) {
        ModalBottomSheet(onDismissRequest = { creating = false }) {
            quickActions.forEach { action ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            creating = false
                            create(action)
                        }
                        .padding(horizontal = 41.mdp, vertical = 14.mdp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Art(action.art, size = 80, corner = 26)
                    Text(action.createLabel, Modifier.padding(start = 30.mdp), color = colors.heading, fontSize = 30.msp)
                }
            }
            Spacer(Modifier.height(40.mdp))
        }
    }
}

@Composable
private fun CreateButton(modifier: Modifier, onClick: () -> Unit) {
    val fab = LocalAppColors.current.fab
    Box(
        modifier
            .size(102.mdp)
            .shadow(16.mdp, CircleShape, spotColor = fab)
            .clip(CircleShape)
            .background(fab)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Create" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.mdp, 6.mdp).clip(CircleShape).background(Color.White))
        Box(Modifier.size(6.mdp, 40.mdp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun Art(@DrawableRes art: Int, size: Int, corner: Int) {
    Image(
        painterResource(art),
        contentDescription = null,
        modifier = Modifier.size(size.mdp).clip(RoundedCornerShape(corner.mdp)),
    )
}

@Composable
private fun Header(onPremium: () -> Unit, onSettings: () -> Unit) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().height(96.mdp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(R.drawable.header_logo),
            contentDescription = null,
            modifier = Modifier.offset(x = 1.mdp).size(100.mdp, 92.mdp).clip(RoundedCornerShape(28.mdp)),
        )
        Box(Modifier.padding(horizontal = 16.mdp).size(2.mdp, 70.mdp).background(colors.cardBorder))
        Column(Modifier.weight(1f)) {
            Text("Note Studio", color = colors.heading, fontSize = 35.msp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("Capture • Organize • Achieve", color = colors.muted, fontSize = 21.msp, maxLines = 1)
        }
        Row(
            Modifier
                .widthIn(min = 172.mdp)
                .height(50.mdp)
                .clip(CircleShape)
                .background(Color(0xFFFFF0B8))
                .clickable(role = Role.Button, onClick = onPremium)
                .padding(horizontal = 14.mdp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_crown), null, Modifier.size(34.mdp), tint = Color(0xFFF2A300))
            Text(
                "Premium", Modifier.padding(start = 8.mdp),
                color = Color(0xFFC27A00), fontSize = 23.msp, fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            Modifier
                .padding(start = 27.mdp)
                .size(56.mdp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_gear), "Settings", Modifier.size(48.mdp), tint = colors.heading)
        }
    }
}

@Composable
private fun SearchField(onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(98.mdp)
            .card(32, colors.card, colors.cardBorder)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 30.mdp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(44.mdp), tint = colors.muted)
        Text("Search your notes...", Modifier.weight(1f).padding(start = 27.mdp), color = colors.muted, fontSize = 26.5f.msp)
        Icon(painterResource(R.drawable.ic_filter), "Filter", Modifier.size(40.mdp), tint = colors.accent)
    }
}

@Composable
private fun QuickActions(onCreate: (QuickAction) -> Unit) {
    // Tiles sit 12 px inside the page margin in the mock; columns are wider than tiles so labels fit.
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.mdp), horizontalArrangement = Arrangement.SpaceBetween) {
        quickActions.forEach { action ->
            Column(
                Modifier
                    .width(135.mdp)
                    .clickable(role = Role.Button) { onCreate(action) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Art(action.art, size = 115, corner = 36)
                Text(
                    action.label, color = LocalAppColors.current.heading, fontSize = 23.msp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(@DrawableRes icon: Int, title: String, onSeeAll: () -> Unit) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().height(46.mdp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(42.mdp), tint = colors.heading)
        Text(
            title, Modifier.weight(1f).padding(start = 14.mdp),
            color = colors.heading, fontSize = 35.msp, fontWeight = FontWeight.Bold,
        )
        Text(
            "See all  →", Modifier.clickable(role = Role.Button, onClick = onSeeAll),
            color = colors.accent, fontSize = 25.msp, fontWeight = FontWeight.SemiBold,
        )
    }
}

