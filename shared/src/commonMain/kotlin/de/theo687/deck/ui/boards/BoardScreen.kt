package de.theo687.deck.ui.boards

import org.jetbrains.compose.resources.DrawableResource
import de.theo687.deck.resources.ic_up
import de.theo687.deck.resources.ic_search
import de.theo687.deck.resources.ic_plus
import de.theo687.deck.resources.ic_close
import de.theo687.deck.resources.ic_check_circle
import de.theo687.deck.resources.ic_card_plus
import de.theo687.deck.resources.ic_back
import de.theo687.deck.resources.Res
import de.theo687.deck.ui.common.FitText
import de.theo687.deck.data.DueDay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.theo687.deck.data.local.CardAssigneeEntity
import de.theo687.deck.data.local.CardEntity
import de.theo687.deck.data.local.StackEntity
import de.theo687.deck.ui.common.AvatarStack
import de.theo687.deck.ui.common.DeckIcon
import de.theo687.deck.ui.common.FilterPill
import de.theo687.deck.ui.common.IconBtn
import de.theo687.deck.ui.common.Pickr
import de.theo687.deck.ui.common.PrimaryButton
import de.theo687.deck.ui.common.RefreshBox
import de.theo687.deck.ui.common.Skeletons
import de.theo687.deck.ui.common.StateBlock
import de.theo687.deck.ui.common.SystemBarIcons
import de.theo687.deck.ui.common.dealIn
import de.theo687.deck.ui.common.initials
import de.theo687.deck.ui.common.pluralCards
import de.theo687.deck.ui.common.relDay
import de.theo687.deck.ui.common.weekdayLong
import de.theo687.deck.ui.tasks.isDoneStack
import de.theo687.deck.ui.theme.DeckTheme
import de.theo687.deck.ui.theme.OnPastel
import kotlinx.coroutines.launch

/** Ein Wisch-Seitenbreite: die nächste Seite schaut 38 dp heraus. */
private object PeekPage : PageSize {
    override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int) = (availableSpace - 38.dp.roundToPx()).coerceAtLeast(0)
}

/**
 * Board wie im Entwurf: Kopf in der Farbe des Boards (Zurück, „Nur meine“, Mitglieder, Titel, Kennzahlen),
 * darunter das Mini-Board (jede Linie eine Karte) und wischbare Stapel; rechts unten die Werkzeugleiste.
 */
@Composable
fun BoardScreen(
    title: String,
    color: Color,
    stacks: List<StackEntity>,
    cards: List<CardEntity>,
    assignees: List<CardAssigneeEntity>,
    me: String,
    loading: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onShift: (cardId: Long, delta: Int) -> Unit,
    onMove: (cardId: Long, stackId: Long) -> Unit,
    onDelete: (cardId: Long) -> Unit,
    onOpenCard: (Long) -> Unit,
    onCreate: (stackId: Long, title: String, dueEpochDay: Long?) -> Unit,
    /** Vom Board-Widget: sofort das Blatt „Neue Karte“ öffnen. */
    startWithNewCard: Boolean = false,
    onNewCardStarted: () -> Unit = {},
) {
    val c = DeckTheme.colors
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { stacks.size }
    var onlyMine by rememberSaveable { mutableStateOf(false) }
    var members by remember { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(startWithNewCard) { if (startWithNewCard) { creating = true; onNewCardStarted() } }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var railOpen by rememberSaveable { mutableStateOf(false) }
    val lists = stacks.associate { it.id to rememberLazyListState() }
    val search = remember { FocusRequester() }

    val byCard = assignees.groupBy { it.cardId }
    val today = DueDay.today()
    val doneStackIds = stacks.filter { isDoneStack(it.title) }.map { it.id }.toSet()
    val open = cards.filter { !it.done && it.stackId !in doneStackIds }
    val late = open.count { c -> c.dueEpochDay?.let { it < today } == true }
    val next = open.mapNotNull { it.dueEpochDay }.filter { it >= today }.minOrNull()
    val shown = cards.filter { card ->
        (!onlyMine || byCard[card.id].orEmpty().any { it.uid == me }) &&
            (query.isBlank() || card.title.contains(query, ignoreCase = true) || card.labels.contains(query, ignoreCase = true))
    }
    val memberNames = assignees.filter { a -> cards.any { it.id == a.cardId } }.map { it.displayName }.distinct().sorted()

    SystemBarIcons(color, MaterialTheme.colorScheme.background)
    Column(Modifier.fillMaxSize().background(color).statusBarsPadding()) {
        // Kopf: Zurück, Filter, Mitglieder
        Row(Modifier.padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconBtn(Res.drawable.ic_back, "Zurück zu den Boards", OnPastel, onBack)
            Box(Modifier.weight(1f))
            Box(Modifier.semantics { stateDescription = if (onlyMine) "An" else "Aus" }) {
                FilterPill("Nur meine", onlyMine, OnPastel, onClick = { onlyMine = !onlyMine })
            }
            Box(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(99.dp)).clickable(role = Role.Button) { members = true }
                    .semantics { contentDescription = "Mitglieder: " + memberNames.joinToString(", ") },
                contentAlignment = Alignment.Center,
            ) {
                AvatarStack(memberNames, ring = color, max = 3, modifier = Modifier.padding(start = 3.dp))
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 14.dp)) {
            Text(title, color = OnPastel, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 42.sp, lineHeight = 44.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull("${open.size} offen", if (late > 0) "$late überfällig" else null, next?.let { "nächste Frist ${relDay(it, today)}" }).joinToString(", "),
                color = OnPastel, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp),
            )
        }
        // Mini-Board: jede Linie eine Karte
        if (stacks.isNotEmpty()) MiniBoard(stacks, shown, pager.currentPage, doneStackIds) { i -> scope.launch { pager.animateScrollToPage(i) } }

        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(MaterialTheme.colorScheme.background)) {
            when {
                stacks.isEmpty() && loading -> Skeletons()
                stacks.isEmpty() -> StateBlock(Res.drawable.ic_card_plus, "Hier ist es ruhig", "Dieses Board hat noch keine Stapel.")
                else -> Column(Modifier.fillMaxSize()) {
                    AnimatedVisibility(searching) {
                        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            DeckField(query, { query = it }, "Karte suchen", Modifier.weight(1f).focusRequester(search), height = 48.dp)
                            IconBtn(Res.drawable.ic_close, "Suche schließen", MaterialTheme.colorScheme.onBackground, { searching = false; query = "" })
                        }
                        LaunchedEffect(Unit) { search.requestFocus() }
                    }
                    HorizontalPager(
                        pager, modifier = Modifier.weight(1f), pageSize = PeekPage,
                        contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 12.dp,
                    ) { page ->
                        val stack = stacks[page]
                        val list = shown.filter { it.stackId == stack.id }
                        val doneStack = stack.id in doneStackIds
                        RefreshBox(loading, onRefresh) {
                            if (list.isEmpty()) {
                                if (query.isNotBlank() || onlyMine) StateBlock(Res.drawable.ic_close, "Nichts gefunden", "Keine Karte passt zu Suche oder Filter.")
                                else if (doneStack) StateBlock(Res.drawable.ic_check_circle, "Noch nichts erledigt", "Fertige Karten landen hier.")
                                else StateBlock(Res.drawable.ic_card_plus, "Hier ist es ruhig", "Über das Plus legst du eine Karte an.")
                            }
                            LazyColumn(Modifier.fillMaxSize(), state = lists.getValue(stack.id), contentPadding = PaddingValues(top = 18.dp, bottom = 116.dp)) {
                                itemsIndexed(list, key = { _, card -> card.id }) { n, card ->
                                    BoardCard(
                                        card, byCard[card.id].orEmpty(), today, color, doneStack, Modifier.animateItem().dealIn(n),
                                        stacks = stacks, isFirst = n == 0, isLast = n == list.lastIndex,
                                        onOpen = { onOpenCard(card.id) }, onShift = { onShift(card.id, it) }, onMove = { onMove(card.id, it) }, onDelete = { onDelete(card.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (stacks.isNotEmpty()) Rail(
                open = railOpen, color = color, onToggle = { railOpen = !railOpen },
                onTop = { railOpen = false; stacks.getOrNull(pager.currentPage)?.let { s -> scope.launch { lists.getValue(s.id).animateScrollToItem(0) } } },
                onSearch = { railOpen = false; searching = true },
                onNew = { railOpen = false; creating = true },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }

    if (members) {
        AlertDialog(
            onDismissRequest = { members = false },
            title = { Text("Mitglieder") },
            text = { Text(if (memberNames.isEmpty()) "Auf diesem Board ist noch niemand zugewiesen." else memberNames.joinToString("\n")) },
            confirmButton = { TextButton(onClick = { members = false }) { Text("OK") } },
        )
    }
    if (creating) NewCardSheet(
        boardTitle = title, color = color, stacks = stacks.filter { it.id !in doneStackIds }.ifEmpty { stacks },
        initial = stacks.getOrNull(pager.currentPage)?.takeIf { it.id !in doneStackIds }?.id,
        today = today, onDismiss = { creating = false },
        onCreate = { s, t, d -> creating = false; onCreate(s, t, d) },
    )
}

/** Jede Linie eine Karte: alle Stapel auf einen Blick, Tippen springt zur Seite. */
@Composable
private fun MiniBoard(stacks: List<StackEntity>, cards: List<CardEntity>, current: Int, doneIds: Set<Long>, onPick: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val many = stacks.size > 3
    Row(
        Modifier.fillMaxWidth().then(if (many) Modifier.horizontalScroll(scroll) else Modifier).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        stacks.forEachIndexed { i, s ->
            val on = i == current
            val n = cards.count { it.stackId == s.id }
            val a by animateFloatAsState(if (on) 1f else 0.62f, label = "mapAlpha")
            Column(
                (if (many) Modifier.width(104.dp) else Modifier.weight(1f)).heightIn(min = 64.dp).alpha(a)
                    .clickable(role = Role.Tab) { onPick(i) }
                    .semantics { contentDescription = "${s.title}, ${pluralCards(n)}"; stateDescription = if (on) "Gewählt" else "" },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(bottom = 5.dp).drawBehindLine(if (on) OnPastel else Color.Transparent), horizontalArrangement = Arrangement.SpaceBetween) {
                    FitText(s.title, MaterialTheme.typography.bodyLarge.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp), OnPastel, Modifier.weight(1f))
                    Text(n.toString(), color = OnPastel, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                }
                repeat(n.coerceAtMost(6)) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(OnPastel.copy(alpha = if (s.id in doneIds) 0.3f else if (on) 1f else 0.55f)))
                }
            }
        }
    }
}

private fun Modifier.drawBehindLine(color: Color): Modifier = drawBehind {
    val w = 2.dp.toPx()
    drawLine(color, androidx.compose.ui.geometry.Offset(0f, size.height - w / 2), androidx.compose.ui.geometry.Offset(size.width, size.height - w / 2), w)
}

/** Werkzeugleiste rechts unten: Hauptknopf mit Karte im Hintergrund klappt Neue Karte, Suchen, Nach oben auf. */
@Composable
private fun Rail(open: Boolean, color: Color, onToggle: () -> Unit, onTop: () -> Unit, onSearch: () -> Unit, onNew: () -> Unit, modifier: Modifier = Modifier) {
    val tilt by animateFloatAsState(if (open) -24f else -13f, label = "tilt")
    val plus by animateFloatAsState(if (open) 45f else 0f, label = "plus")
    Column(modifier.navigationBarsPadding().padding(end = 16.dp, bottom = 24.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AnimatedVisibility(open, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RailItem("Nach oben", Res.drawable.ic_up, onTop)
                RailItem("Suchen", Res.drawable.ic_search, onSearch)
                RailItem("Neue Karte", Res.drawable.ic_card_plus, onNew)
            }
        }
        Box(Modifier.padding(end = 4.dp, bottom = 2.dp).size(width = 56.dp, height = 68.dp)) {
            Box(Modifier.matchParentSizeCompat().graphicsLayer { rotationZ = tilt; transformOrigin = TransformOrigin(0.8f, 1f) }.clip(RoundedCornerShape(14.dp)).background(color))
            Box(
                Modifier.matchParentSizeCompat().shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics { contentDescription = "Funktionen"; stateDescription = if (open) "Offen" else "Zu" },
                contentAlignment = Alignment.Center,
            ) { DeckIcon(Res.drawable.ic_plus, tint = MaterialTheme.colorScheme.onPrimary, size = 28.dp, modifier = Modifier.graphicsLayer { rotationZ = plus }) }
        }
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.size(width = 56.dp, height = 68.dp)

@Composable
private fun RailItem(label: String, icon: DrawableResource, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).shadow(6.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DeckIcon(icon, tint = MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Karte im Stapel; langes Drücken öffnet das Menü zum Sortieren und Verschieben. */
@Composable
private fun BoardCard(
    card: CardEntity, people: List<CardAssigneeEntity>, today: Long, color: Color, inDoneStack: Boolean, modifier: Modifier,
    stacks: List<StackEntity>, isFirst: Boolean, isLast: Boolean, onOpen: () -> Unit, onShift: (Int) -> Unit, onMove: (Long) -> Unit, onDelete: () -> Unit,
) {
    val c = DeckTheme.colors
    var menu by rememberSaveable(card.id) { mutableStateOf(false) }
    var askDelete by rememberSaveable(card.id) { mutableStateOf(false) }
    if (askDelete) DeleteCardDialog(card.title, onConfirm = { askDelete = false; onDelete() }, onDismiss = { askDelete = false })
    Box(modifier.padding(bottom = 10.dp)) {
        CardFace(
            title = card.title, due = card.dueEpochDay, done = card.done || inDoneStack, today = today, boardColor = color,
            checklist = checklistProgress(card.description), comments = card.commentsCount,
            labels = card.labels.split('\u001f').filter { it.isNotBlank() }, people = people.map { it.displayName },
            onClick = onOpen, onLongClick = { menu = true },
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Nach oben") }, enabled = !isFirst, onClick = { menu = false; onShift(-1) }, modifier = Modifier.heightIn(min = 48.dp))
            DropdownMenuItem(text = { Text("Nach unten") }, enabled = !isLast, onClick = { menu = false; onShift(1) }, modifier = Modifier.heightIn(min = 48.dp))
            HorizontalDivider(color = c.line)
            Text("Verschieben nach", color = c.ink2, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            stacks.filter { it.id != card.stackId }.forEach { s ->
                DropdownMenuItem(text = { Text(s.title) }, onClick = { menu = false; onMove(s.id) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            HorizontalDivider(color = c.line)
            DropdownMenuItem(text = { Text("Löschen", color = c.err) }, onClick = { menu = false; askDelete = true }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}

/** Eingabefeld wie `.field` im Entwurf: 52 dp, 15 dp Radius, feine Linie. */
@Composable
fun DeckField(
    value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 52.dp, imeAction: ImeAction = ImeAction.Done, onDone: (() -> Unit)? = null,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    singleLine: Boolean = true,
) {
    val c = DeckTheme.colors
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = singleLine,
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(imeAction = imeAction, keyboardType = keyboardType),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = height).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surface)
                    .border(1.5.dp, c.line, RoundedCornerShape(15.dp)).padding(horizontal = 16.dp, vertical = if (singleLine) 0.dp else 14.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) Text(placeholder, color = c.ink2, fontSize = 16.sp)
                inner()
            }
        },
    )
}

/** Neue Karte als Blatt: Titel, Stapel, Frist (Offen, Heute, Morgen, nächster Freitag). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewCardSheet(
    boardTitle: String, color: Color, stacks: List<StackEntity>, initial: Long?, today: Long,
    onDismiss: () -> Unit, onCreate: (stackId: Long, title: String, due: Long?) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var stackIdx by rememberSaveable { mutableStateOf(stacks.indexOfFirst { it.id == initial }.coerceAtLeast(0)) }
    var dueIdx by rememberSaveable { mutableStateOf(0) }
    val friday = run {
        var d = today + 2
        while (DueDay.weekday(d) != 5) d++ // 5 = Freitag
        d
    }
    val dues = listOf("Offen" to null, "Heute" to today, "Morgen" to today + 1, weekdayLong(friday) to friday)
    val focus = remember { FocusRequester() }
    val submit = { if (text.isNotBlank() && stacks.isNotEmpty()) onCreate(stacks[stackIdx.coerceIn(0, stacks.lastIndex)].id, text.trim(), dues[dueIdx].second) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), dragHandle = null,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().background(color).padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(boardTitle, color = OnPastel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                    IconBtn(Res.drawable.ic_close, "Schließen", OnPastel, onDismiss)
                }
                Text("Neue Karte", color = OnPastel, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 4.dp))
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)) {
                DeckField(text, { text = it }, "Was ist zu tun?", Modifier.focusRequester(focus), onDone = submit)
                SheetLabel("Stapel")
                Pickr(stacks.map { it.title }, stackIdx, { stackIdx = it }, selectedColor = color, selectedInk = OnPastel)
                SheetLabel("Fällig")
                Pickr(dues.map { it.first }, dueIdx, { dueIdx = it }, selectedColor = color, selectedInk = OnPastel)
            }
            Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp)) {
                PrimaryButton("Karte anlegen", submit, enabled = text.isNotBlank())
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
