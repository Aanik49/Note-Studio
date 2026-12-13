package com.notestudio.app.ui.checklist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notestudio.app.ui.theme.LocalAppColors

/** One checklist in the side tabs. */
data class ListTab(val id: String, val title: String)

private val TABS = listOf(Color(0xFFC3E0BC), Color(0xFFFFADAD), Color(0xFFADD8E6), Color(0xFFFFDF99), Color(0xFFD5C2FF))
private val TAB_TEXT = Color(0xFF1F1740)

private val WIDTH = 48.dp
private val TAB_HEIGHT = 124.dp

private fun color(index: Int) = TABS[index % TABS.size]

private val closedShape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)

/**
 * The coloured tabs of `design/ref_checklist.png`: every checklist by title, the open one solid. "More" shows the full titles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListRail(lists: List<ListTab>, currentId: String, onOpen: (String) -> Unit) {
    val colors = LocalAppColors.current
    val state = rememberLazyListState()
    var all by rememberSaveable { mutableStateOf(false) }
    val current = lists.indexOfFirst { it.id == currentId }
    LaunchedEffect(current) {
        if (current >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == current }) state.scrollToItem(current)
    }
    fun open(id: String) {
        if (id != currentId) onOpen(id)
    }

    Column(Modifier.width(WIDTH).fillMaxHeight()) {
        LazyColumn(Modifier.weight(1f), state = state) {
            itemsIndexed(lists, key = { _, list -> list.id }) { index, list ->
                val selected = list.id == currentId
                // The open tab is solid and wider; the rest are faded back.
                Box(
                    Modifier
                        .height(TAB_HEIGHT)
                        .padding(start = if (selected) 4.dp else 10.dp, top = 3.dp, bottom = 3.dp)
                        .fillMaxWidth()
                        .clip(closedShape)
                        .background(if (selected) color(index) else color(index).copy(alpha = 0.35f))
                        .selectable(selected, role = Role.Tab) { open(list.id) },
                    contentAlignment = Alignment.Center,
                ) { TabTitle(list.title, if (selected) TAB_TEXT else colors.heading, selected) }
            }
        }
        Box(
            Modifier
                .padding(start = 10.dp, top = 6.dp, bottom = 10.dp)
                .height(76.dp)
                .fillMaxWidth()
                .clip(closedShape)
                .background(colors.navSelected)
                .clickable(role = Role.Button) { all = true },
            contentAlignment = Alignment.Center,
        ) { TabTitle("More", colors.accent, true) }
    }

    if (all) {
        ModalBottomSheet(onDismissRequest = { all = false }, containerColor = colors.card) {
            Text(
                "All checklists",
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                color = colors.heading,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
                itemsIndexed(lists, key = { _, list -> list.id }) { index, list ->
                    val selected = list.id == currentId
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) colors.navSelected else Color.Transparent)
                            .selectable(selected, role = Role.Tab) {
                                all = false
                                open(list.id)
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(color(index)))
                        Text(
                            list.title,
                            Modifier.weight(1f).padding(horizontal = 14.dp),
                            color = colors.heading,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selected) Text("✓", color = colors.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabTitle(title: String, color: Color, bold: Boolean) = Text(
    title,
    Modifier.sideways().padding(horizontal = 14.dp),
    color = color,
    fontSize = 13.sp,
    fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

/** Turns the content to read bottom to top, measuring it with width and height swapped. */
private fun Modifier.sideways() = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer(
            x = (placeable.height - placeable.width) / 2,
            y = (placeable.width - placeable.height) / 2,
        ) { rotationZ = -90f }
    }
}
