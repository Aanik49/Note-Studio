package com.notestudio.app.ui.checklist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.R
import com.notestudio.app.domain.ChecklistItem
import com.notestudio.app.domain.ChecklistSort
import com.notestudio.app.domain.arrange
import com.notestudio.app.domain.checklistShareText
import com.notestudio.app.domain.progress
import com.notestudio.app.ui.attach.Attachments
import com.notestudio.app.ui.components.RoundButton
import com.notestudio.app.ui.components.card
import com.notestudio.app.ui.components.pageBackground
import com.notestudio.app.ui.editor.NoteMenu
import com.notestudio.app.ui.theme.LocalAppColors

private val EDGE = 24.dp

/** Layout follows `design/ref_checklist.png`: clean rows; the pencil reveals delete and reorder. */
@Composable
fun ChecklistScreen(
    viewModel: ChecklistViewModel,
    onShare: (String) -> Unit,
    onOpenList: (String) -> Unit,
    onClose: () -> Unit,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flush() }

    val colors = LocalAppColors.current
    val list = rememberLazyListState()
    val drag = remember(list) { DragState(list) }
    val addField = remember { FocusRequester() }
    var newItem by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    val (done, total) = progress(viewModel.items)
    val addNew = {
        viewModel.add(newItem)
        newItem = ""
    }
    // Text still in the input row when leaving becomes an item rather than being lost.
    val close = {
        addNew()
        onClose()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { addNew() }
    val stored by viewModel.lists.collectAsStateWithLifecycle(initialValue = emptyList())
    // A new list is not stored until it has something in it, but it is the open tab all the same.
    val lists = stored.map {
        ListTab(it.id, if (it.id == viewModel.id && !it.isLocked) viewModel.title else it.title)
    }.let { tabs -> if (tabs.any { it.id == viewModel.id }) tabs else tabs + ListTab(viewModel.id, viewModel.title) }
        .map { if (it.title.isBlank()) it.copy(title = "Untitled") else it }

    Row(
        Modifier
            .fillMaxSize()
            .pageBackground(viewModel.colorKey)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
      ListRail(lists, viewModel.id) {
          addNew()
          viewModel.flush()
          onOpenList(it)
      }
      Box(Modifier.weight(1f).fillMaxHeight()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton("Back", close) { Text("←", color = colors.accent, fontSize = 20.sp) }
                Spacer(Modifier.weight(1f))
                NoteMenu(
                    viewModel,
                    onShare = { onShare(checklistShareText(viewModel.title, viewModel.items)) },
                    onClose = close,
                    button = { open ->
                        RoundButton("Checklist settings", open) {
                            Icon(painterResource(R.drawable.ic_gear), null, Modifier.size(22.dp), tint = colors.accent)
                        }
                    },
                    extra = { dismiss ->
                        DropdownMenuItem(
                            text = { Text("Add section") },
                            onClick = {
                                dismiss()
                                editing = true
                                viewModel.add("", isSection = true)
                            },
                        )
                        ChecklistSort.entries.forEach {
                            DropdownMenuItem(
                                text = { Text(if (it == viewModel.sort) "✓ ${it.label}" else it.label) },
                                onClick = {
                                    dismiss()
                                    viewModel.sortBy(it)
                                },
                            )
                        }
                    },
                )
            }
            Header(viewModel, done, total, editing) { editing = !editing }

            Attachments(viewModel)

            LazyColumn(Modifier.weight(1f), state = list) {
                items(arrange(viewModel.items, viewModel.sort), key = { it.id }) { item ->
                    val dragged = drag.id == item.id
                    Column(
                        Modifier
                            .then(if (dragged) Modifier else Modifier.animateItem())
                            .zIndex(if (dragged) 1f else 0f)
                            .graphicsLayer { translationY = if (dragged) drag.offset else 0f }
                            .padding(horizontal = EDGE)
                            .padding(bottom = 10.dp),
                    ) {
                        ItemRow(
                            item,
                            viewModel,
                            editing,
                            // Dragging only makes sense while the manual order is what is shown.
                            handle = if (viewModel.sort == ChecklistSort.MANUAL) {
                                drag.handle(item.id, viewModel::move)
                            } else {
                                null
                            },
                        )
                    }
                }
                item(key = "add") {
                    Column(Modifier.padding(horizontal = EDGE).padding(bottom = 96.dp)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .card(32, colors.card, colors.accent.copy(alpha = 0.3f))
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("+", color = colors.accent, fontSize = 22.sp, modifier = Modifier.width(38.dp))
                            BasicTextField(
                                value = newItem,
                                onValueChange = { newItem = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(addField)
                                    .semantics { contentDescription = "New item" },
                                enabled = viewModel.isLoaded,
                                singleLine = true,
                                textStyle = LocalTextStyle.current.merge(TextStyle(color = colors.heading, fontSize = 16.sp)),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Next,
                                ),
                                // Keeps the keyboard open for the next item.
                                keyboardActions = KeyboardActions(onNext = { addNew() }),
                                decorationBox = { field ->
                                    Box {
                                        if (newItem.isEmpty()) Text("Add an item", color = colors.muted)
                                        field()
                                    }
                                },
                            )
                        }
                        if (done > 0) {
                            TextButton(
                                onClick = { clearing = true },
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_trash), null, Modifier.size(18.dp))
                                Text("Delete checked items", Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = {
                addNew()
                addField.requestFocus()
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).semantics { contentDescription = "Add item" },
            shape = CircleShape,
            containerColor = colors.fab,
            contentColor = Color.White,
        ) { Text("+", fontSize = 30.sp, fontWeight = FontWeight.Light) }
      }
    }

    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text("Delete checked items?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeChecked()
                        clearing = false
                    },
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { clearing = false }) { Text("Cancel") } },
        )
    }
}

/** Large title, the edit button, and how far along the list is. */
@Composable
private fun Header(viewModel: ChecklistViewModel, done: Int, total: Int, editing: Boolean, onEdit: () -> Unit) {
    val colors = LocalAppColors.current
    val titleStyle = LocalTextStyle.current.merge(TextStyle(
        color = colors.heading, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
    ))
    Column(Modifier.padding(horizontal = EDGE).padding(top = 8.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = viewModel.title,
                onValueChange = viewModel::rename,
                modifier = Modifier.weight(1f).semantics { contentDescription = "Title" },
                enabled = viewModel.isLoaded,
                textStyle = titleStyle,
                cursorBrush = SolidColor(colors.accent),
                decorationBox = { field ->
                    Box {
                        if (viewModel.title.isEmpty()) Text("Title", style = titleStyle, color = colors.muted)
                        field()
                    }
                },
            )
            RoundButton("Edit items", onEdit) {
                Text(if (editing) "✓" else "✎", fontSize = 20.sp, color = colors.accent)
            }
        }
        Text(
            if (total == 0) "Checklist" else "Checklist · $done of $total done",
            Modifier.padding(top = 4.dp), color = colors.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.accent.copy(alpha = 0.18f))) {
            val part = if (total == 0) 0f else done.toFloat() / total
            Box(Modifier.fillMaxWidth(part).height(6.dp).clip(CircleShape).background(colors.fab))
        }
    }
}

@Composable
private fun CheckSquare(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .size(24.dp)
            .clip(shape)
            .background(if (checked) colors.accent else Color.Transparent)
            .border(1.5.dp, if (checked) colors.accent else colors.muted, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ItemRow(item: ChecklistItem, viewModel: ChecklistViewModel, editing: Boolean, handle: Modifier?) {
    val colors = LocalAppColors.current
    // A section heading sits on the page; items are cards.
    val surface = if (item.isSection) {
        Modifier
    } else {
        Modifier.card(32, if (item.isChecked) lerp(colors.card, colors.navSelected, 0.6f) else colors.card, colors.cardBorder)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(surface).padding(horizontal = if (item.isSection) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!item.isSection) {
            // 48 dp touch target around the small square.
            Box(
                Modifier
                    .size(width = 38.dp, height = 48.dp)
                    .toggleable(value = item.isChecked, role = Role.Checkbox) { viewModel.setChecked(item.id, it) },
                contentAlignment = Alignment.CenterStart,
            ) { CheckSquare(item.isChecked) }
        }
        BasicTextField(
            value = item.text,
            onValueChange = { viewModel.setText(item.id, it) },
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            textStyle = LocalTextStyle.current.merge(TextStyle(
                color = if (item.isChecked) colors.muted else colors.heading,
                fontSize = if (item.isSection) 18.sp else 16.sp,
                fontWeight = if (item.isSection) FontWeight.Bold else FontWeight.SemiBold,
                textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
            )),
            cursorBrush = SolidColor(colors.accent),
            decorationBox = { field ->
                Box {
                    if (item.isSection && item.text.isEmpty()) Text("Section name", color = colors.muted)
                    field()
                }
            },
        )
        if (editing) {
            Text(
                "✕",
                Modifier
                    .clickable(role = Role.Button) { viewModel.remove(item.id) }
                    .semantics { contentDescription = "Delete item" }
                    .padding(12.dp),
                color = colors.muted,
            )
            if (handle != null) {
                Box(
                    handle.size(40.dp).semantics { contentDescription = "Drag to reorder" },
                    contentAlignment = Alignment.Center,
                ) { Text("≡", color = colors.muted, fontSize = 22.sp) }
            }
        }
    }
}

/** Drag to reorder: the row follows the finger and swaps with whichever row its middle passes over. */
// shortcut: no auto-scroll while dragging past the screen edge; add it if long lists need it.
private class DragState(private val list: LazyListState) {
    var id by mutableStateOf<String?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    fun handle(itemId: String, move: (String, String) -> Unit): Modifier = Modifier.pointerInput(itemId) {
        detectDragGestures(
            onDragStart = {
                id = itemId
                offset = 0f
            },
            onDragEnd = { id = null },
            onDragCancel = { id = null },
            onDrag = { change, amount ->
                change.consume()
                offset += amount.y
                val visible = list.layoutInfo.visibleItemsInfo
                val current = visible.firstOrNull { it.key == itemId } ?: return@detectDragGestures
                val middle = current.offset + current.size / 2 + offset
                val target = visible.firstOrNull {
                    it.key != itemId && it.key != "add" && middle >= it.offset && middle <= it.offset + it.size
                } ?: return@detectDragGestures
                // The row jumps to the target's slot, so take that jump back out of the offset.
                offset -= if (target.offset > current.offset) target.size.toFloat() else -target.size.toFloat()
                move(itemId, target.key as String)
            },
        )
    }
}
