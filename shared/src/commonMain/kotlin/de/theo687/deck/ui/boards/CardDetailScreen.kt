package de.theo687.deck.ui.boards

import de.theo687.deck.ui.common.oneDecimal
import de.theo687.deck.resources.ic_close
import de.theo687.deck.resources.ic_clip
import de.theo687.deck.resources.ic_check
import de.theo687.deck.resources.ic_arrow_right
import de.theo687.deck.resources.Res
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import de.theo687.deck.data.DueDay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.theo687.deck.data.local.CardAssigneeEntity
import de.theo687.deck.data.local.CardEntity
import de.theo687.deck.data.local.StackEntity
import de.theo687.deck.data.remote.AttachmentDto
import de.theo687.deck.data.remote.BoardDetailDto
import de.theo687.deck.data.remote.CommentDto
import de.theo687.deck.data.remote.LabelDto
import de.theo687.deck.data.remote.UserDto
import de.theo687.deck.ui.common.AvatarStack
import de.theo687.deck.ui.common.DeckIcon
import de.theo687.deck.ui.common.IconBtn
import de.theo687.deck.ui.common.Leaf
import de.theo687.deck.ui.common.NoLeaf
import de.theo687.deck.ui.common.Pickr
import de.theo687.deck.ui.common.PrimaryButton
import de.theo687.deck.ui.common.relDay
import de.theo687.deck.ui.tasks.isDoneStack
import de.theo687.deck.ui.theme.DeckTheme
import de.theo687.deck.ui.theme.OnPastel

/**
 * Kartendetail als Blatt: Kopf in der Board-Farbe mit Serifen-Titel, darunter Stapelwahl, Kalenderblatt mit Fakten,
 * Checkliste, Kommentare und unten der große Knopf „Als erledigt markieren“ / „Wieder öffnen“.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardDetailContent(
    card: CardEntity,
    boardTitle: String,
    boardColor: Color,
    stacks: List<StackEntity>,
    people: List<CardAssigneeEntity>,
    comments: List<CommentDto>,
    boardDetail: BoardDetailDto?,
    attachments: List<AttachmentDto>,
    onOpenAttachment: (AttachmentDto) -> Unit,
    onToggleLabel: (LabelDto, Boolean) -> Unit,
    onToggleAssignee: (UserDto, Boolean) -> Unit,
    onClose: () -> Unit,
    onSave: (title: String, description: String, dueEpochDay: Long?) -> Unit,
    onMove: (stackId: Long) -> Unit,
    onTick: () -> Unit,
    onComment: (String) -> Unit,
) {
    val c = DeckTheme.colors
    var title by rememberSaveable(card.id) { mutableStateOf(card.title) }
    var description by rememberSaveable(card.id) { mutableStateOf(card.description) }
    var due by rememberSaveable(card.id) { mutableStateOf(card.dueEpochDay) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var comment by rememberSaveable { mutableStateOf("") }
    var newItem by rememberSaveable { mutableStateOf("") }
    // Stand, auf dem die Eingaben aufsetzen: Änderungen vom Server übernehmen, solange hier nichts bearbeitet wurde.
    var baseTitle by rememberSaveable(card.id) { mutableStateOf(card.title) }
    var baseDescription by rememberSaveable(card.id) { mutableStateOf(card.description) }
    var baseDue by rememberSaveable(card.id) { mutableStateOf(card.dueEpochDay) }
    LaunchedEffect(card.title, card.description, card.dueEpochDay) {
        if (title == baseTitle) title = card.title
        if (description == baseDescription) description = card.description
        if (due == baseDue) due = card.dueEpochDay
        baseTitle = card.title; baseDescription = card.description; baseDue = card.dueEpochDay
    }
    val dirty = title != card.title || description != card.description || due != card.dueEpochDay
    // Beim Schließen (X, Wischen, Zurück) geht nichts verloren: offene Eingaben werden gespeichert.
    val saveOpenEdits by rememberUpdatedState {
        if (title != baseTitle || description != baseDescription || due != baseDue) onSave(title.ifBlank { card.title }, description, due)
    }
    DisposableEffect(card.id) { onDispose { saveOpenEdits() } }
    val today = DueDay.today()
    val labels = card.labels.split('\u001f').filter { it.isNotBlank() }
    val inDone = card.done || stacks.firstOrNull { it.id == card.stackId }?.let { isDoneStack(it.title) } == true
    val names = people.map { it.displayName }

    Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding().imePadding()) {
        // Kopf in der Farbe des Boards
        Column(Modifier.fillMaxWidth().background(boardColor).padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    boardTitle + if (labels.isNotEmpty()) ", " + labels.joinToString(", ") else "",
                    color = OnPastel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                IconBtn(Res.drawable.ic_close, "Schließen", OnPastel, onClose)
            }
            BasicTextField(
                value = title, onValueChange = { title = it },
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = OnPastel),
                cursorBrush = SolidColor(OnPastel),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 12.dp),
            )
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp)) {
            SheetLabel("Stapel", first = true)
            if (stacks.isNotEmpty()) Pickr(
                stacks.map { it.title }, stacks.indexOfFirst { it.id == card.stackId }.coerceAtLeast(0),
                { i -> if (stacks[i].id != card.stackId) onMove(stacks[i].id) }, selectedColor = boardColor, selectedInk = OnPastel,
            )

            // Fakten: Kalenderblatt, Frist, Zuständige
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val d = due
                if (d != null) Leaf(d, boardColor, d < today && !inDone, big = true) else NoLeaf()
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            d == null -> "Keine Frist gesetzt"
                            inDone && d < today -> "War fällig: ${formatDayLong(d)}"
                            inDone -> "Fällig: ${formatDayLong(d)}"
                            d < today -> relDay(d, today)
                            else -> "Fällig: " + relDay(d, today)
                        },
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        color = if (d != null && d < today && !inDone) c.err else MaterialTheme.colorScheme.onBackground,
                    )
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AvatarStack(names, ring = MaterialTheme.colorScheme.background)
                        Text(if (names.isEmpty()) "Niemand zuständig" else names.joinToString(" und "), fontSize = 14.sp, color = c.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (due == null) "Frist setzen" else "Frist ändern") { pickDate = true }
                if (due != null) Pill("Frist entfernen") { due = null }
                var openPeople by rememberSaveable { mutableStateOf(false) }
                Box {
                    Pill("Zuständig", enabled = boardDetail != null) { openPeople = true }
                    DropdownMenu(expanded = openPeople, onDismissRequest = { openPeople = false }) {
                        val members = boardDetail?.members.orEmpty()
                        if (members.isEmpty()) Text("Keine Mitglieder gefunden", color = c.ink2, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                        members.forEach { u ->
                            val on = people.any { it.uid == u.uid }
                            DropdownMenuItem(
                                text = { Text(u.displayname ?: u.uid) }, leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
                                onClick = { onToggleAssignee(u, !on) }, modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
                var openLabels by rememberSaveable { mutableStateOf(false) }
                Box {
                    Pill("Labels", enabled = boardDetail != null) { openLabels = true }
                    DropdownMenu(expanded = openLabels, onDismissRequest = { openLabels = false }) {
                        val all = boardDetail?.labels.orEmpty()
                        if (all.isEmpty()) Text("Dieses Board hat keine Labels", color = c.ink2, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                        all.forEach { l ->
                            val on = l.title in labels
                            DropdownMenuItem(
                                text = { Text(l.title) }, leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
                                onClick = { onToggleLabel(l, !on) }, modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }

            // Checkliste
            val items = parseChecklist(description)
            val progress = checklistProgress(description)
            SheetLabel(if (progress != null) "Checkliste" else "Checkliste anlegen", end = progress?.let { "${it.done} von ${it.total}" })
            items.forEach { it0 ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).drawBottomLine(c.line),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Checkbox) {
                            description = toggleChecklistLine(description, it0.lineIndex)
                            onSave(title.ifBlank { card.title }, description, due)
                        }.semantics { stateDescription = if (it0.checked) "Erledigt" else "Offen" },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(if (it0.checked) c.ok else Color.Transparent)
                                .border(2.dp, if (it0.checked) c.ok else c.ink2, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) { if (it0.checked) DeckIcon(Res.drawable.ic_check, tint = MaterialTheme.colorScheme.background, size = 16.dp) }
                        Text(
                            it0.text, fontSize = 16.sp, modifier = Modifier.weight(1f),
                            textDecoration = if (it0.checked) TextDecoration.LineThrough else null,
                            color = if (it0.checked) c.ink2 else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconBtn(Res.drawable.ic_close, "Punkt entfernen", c.ink2, onClick = {
                        description = removeChecklistLine(description, it0.lineIndex)
                        onSave(title.ifBlank { card.title }, description, due)
                    })
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeckField(newItem, { newItem = it }, "Punkt hinzufügen", Modifier.weight(1f), height = 48.dp)
                Pill("Hinzufügen", enabled = newItem.isNotBlank()) {
                    description = appendChecklistItem(description, newItem); newItem = ""
                    onSave(title.ifBlank { card.title }, description, due)
                }
            }

            SheetLabel("Beschreibung")
            DeckField(description, { description = it }, "Beschreibung (Markdown)", height = 110.dp, singleLine = false, imeAction = androidx.compose.ui.text.input.ImeAction.Default)
            if (description != card.description) {
                PrimaryButton("Beschreibung speichern", onClick = { onSave(title.ifBlank { card.title }, description, due) }, modifier = Modifier.padding(top = 10.dp))
            }

            if (attachments.isNotEmpty()) {
                SheetLabel("Anhänge")
                attachments.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpenAttachment(a) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DeckIcon(Res.drawable.ic_clip, tint = c.ink2)
                        Text(a.data, modifier = Modifier.weight(1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        a.extendedData?.filesize?.takeIf { it > 0 }?.let { Text(formatSize(it), color = c.ink2, fontSize = 13.sp) }
                    }
                }
            }

            SheetLabel("Kommentare")
            comments.forEach { m ->
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp))
                        .background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(m.actorDisplayName ?: m.actorId.orEmpty(), color = c.ink2, fontSize = 13.sp)
                    Text(m.message, fontSize = 15.5.sp, lineHeight = 21.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DeckField(comment, { comment = it }, "Kommentar schreiben", Modifier.weight(1f), onDone = { if (comment.isNotBlank()) { onComment(comment); comment = "" } })
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surface)
                        .clickable(enabled = comment.isNotBlank(), role = Role.Button) { onComment(comment); comment = "" }
                        .semantics { contentDescription = "Senden" },
                    contentAlignment = Alignment.Center,
                ) { DeckIcon(Res.drawable.ic_arrow_right, tint = if (comment.isNotBlank()) MaterialTheme.colorScheme.onSurface else c.ink2) }
            }
            if (dirty && title.isNotBlank()) {
                PrimaryButton("Änderungen speichern", onClick = { onSave(title, description, due) }, modifier = Modifier.padding(top = 16.dp))
            }
        }
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).drawBottomLine(c.line, top = true).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp)) {
            PrimaryButton(if (inDone) "Wieder öffnen" else "Als erledigt markieren", onClick = onTick)
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = due?.let { it * 86_400_000L })
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { due = it.floorDiv(86_400_000L) }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Abbrechen") } },
        ) { DatePicker(state) }
    }
}

private fun formatDayLong(epochDay: Long): String = de.theo687.deck.ui.common.dayOfMonth(epochDay).toString() + ". " + de.theo687.deck.ui.common.monthShort(epochDay)

/** Kleine Pille für Aktionen im Detail (Frist, Zuständig, Labels). */
@Composable
private fun Pill(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = DeckTheme.colors
    Text(
        text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (enabled) MaterialTheme.colorScheme.onBackground else c.ink2.copy(alpha = 0.5f),
        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(99.dp)).background(c.sunk)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 15.dp, vertical = 12.dp),
    )
}

/** Abschnittsüberschrift im Blatt: 14 sp, halbfett, Zweittext; optional ein Wert rechts. */
@Composable
internal fun SheetLabel(text: String, first: Boolean = false, end: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 24.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text, color = DeckTheme.colors.ink2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (end != null) Text(end, color = DeckTheme.colors.ink2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun Modifier.drawBottomLine(color: Color, top: Boolean = false): Modifier = this.then(
    Modifier.drawBehind {
        val y = if (top) 0.5f else size.height - 0.5f
        drawLine(color, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx())
    },
)

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "${oneDecimal(bytes / 1_048_576.0)} MB"
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
