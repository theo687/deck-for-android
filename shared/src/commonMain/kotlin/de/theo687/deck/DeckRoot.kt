package de.theo687.deck

import de.theo687.deck.data.DueDay
import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.BoxWithConstraints
import de.theo687.deck.ui.settings.SettingsPlatform
import de.theo687.deck.ui.settings.SettingsScreen
import de.theo687.deck.ui.common.PlatformBackHandler
import de.theo687.deck.resources.Res
import de.theo687.deck.resources.nav_boards
import de.theo687.deck.resources.nav_boards_fill
import de.theo687.deck.resources.nav_changes
import de.theo687.deck.resources.nav_changes_fill
import de.theo687.deck.resources.nav_tasks
import de.theo687.deck.resources.nav_tasks_fill
import de.theo687.deck.ui.boards.BoardCustomizeSheet
import de.theo687.deck.ui.boards.BoardScreen
import de.theo687.deck.ui.boards.BoardsScreen
import de.theo687.deck.ui.boards.DueSummary
import de.theo687.deck.ui.common.boardColor
import de.theo687.deck.ui.common.TabBar
import de.theo687.deck.ui.common.TabItem
import de.theo687.deck.ui.tasks.TaskGroup
import de.theo687.deck.ui.boards.CardDetailContent
import de.theo687.deck.ui.changes.ChangesScreen
import de.theo687.deck.ui.common.DeckIcon
import de.theo687.deck.ui.login.LoginScreen
import de.theo687.deck.ui.tasks.TasksScreen
import de.theo687.deck.ui.theme.DeckTheme
import de.theo687.deck.ui.theme.ThemeMode

/** Plattform-Einschübe der Oberfläche. */
class DeckUiPlatform(
    val settings: @Composable (state: de.theo687.deck.data.sync.SettingsState, onChange: ((de.theo687.deck.data.sync.SettingsState) -> de.theo687.deck.data.sync.SettingsState) -> Unit) -> SettingsPlatform,
    /** Läuft einmal in der angemeldeten App, z. B. Berechtigungsabfrage und Update-Hinweis. */
    val effects: @Composable (snackbar: SnackbarHostState, openSettings: () -> Unit) -> Unit = { _, _ -> },
)

/** Wurzel der App: Theme, Login oder angemeldete Oberfläche. */
@Composable
fun DeckRoot(vm: MainViewModel, ui: DeckUiPlatform, widgetBoard: Pair<Long, Boolean>? = null, onWidgetBoardHandled: () -> Unit = {}) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val mode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.Dark)
    DeckTheme(mode = mode, palette = settings.palette, overridesDark = settings.colorsDark, overridesLight = settings.colorsLight) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val session by vm.session.collectAsStateWithLifecycle()
            val current = session
            val adding by vm.addingAccount.collectAsStateWithLifecycle()
            if (current == null || adding) {
                val loginUi by vm.loginUi.collectAsStateWithLifecycle()
                PlatformBackHandler(enabled = current != null, onBack = vm::cancelAddAccount)
                LoginScreen(loginUi, onStart = vm::startLogin, onCancel = vm::cancelLogin, onClose = if (current != null) vm::cancelAddAccount else null)
            } else {
                // Beim Kontowechsel beginnt die Oberfläche neu, damit kein Board des anderen Kontos offen bleibt.
                key(current.slot) {
                    MainShell(
                        vm, ui, widgetBoard = widgetBoard, onWidgetBoardHandled = onWidgetBoardHandled, me = current.name,
                        darkNow = mode == ThemeMode.Dark || (mode == ThemeMode.System && isSystemInDarkTheme()),
                    )
                }
            }
        }
    }
}

private enum class Tab(val label: String, val icon: DrawableResource, val fill: DrawableResource) {
    Boards("Boards", Res.drawable.nav_boards, Res.drawable.nav_boards_fill),
    Tasks("Aufgaben", Res.drawable.nav_tasks, Res.drawable.nav_tasks_fill),
    Changes("Änderungen", Res.drawable.nav_changes, Res.drawable.nav_changes_fill),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(vm: MainViewModel, ui: DeckUiPlatform, widgetBoard: Pair<Long, Boolean>?, onWidgetBoardHandled: () -> Unit, me: String, darkNow: Boolean) {
    var tab by rememberSaveable { mutableStateOf(Tab.Boards) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var openBoardId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openBoardTitle by rememberSaveable { mutableStateOf("") }
    var fly by remember { mutableStateOf<FlyState?>(null) }
    var startNewCard by remember { mutableStateOf(false) }
    var openCardId by rememberSaveable { mutableStateOf<Long?>(null) }
    var askDoneStack by remember { mutableStateOf<UiEvent.AskCreateDoneStack?>(null) }
    val boards by vm.boards.collectAsStateWithLifecycle()
    LaunchedEffect(widgetBoard, boards.size) {
        val (id, newCard) = widgetBoard ?: return@LaunchedEffect
        val b = boards.firstOrNull { it.id == id } ?: return@LaunchedEffect
        settingsOpen = false; openCardId = null
        openBoardTitle = b.title; openBoardId = id; startNewCard = newCard
        onWidgetBoardHandled()
    }
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val pending by vm.pendingCount.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val changeEvents by vm.changeEvents.collectAsStateWithLifecycle()
    val unread by vm.unreadEvents.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val stats by vm.boardStats.collectAsStateWithLifecycle()
    val allAssignees by vm.assignees.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val refreshError by vm.refreshError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val account by vm.session.collectAsStateWithLifecycle()
    val accountList by vm.accountList.collectAsStateWithLifecycle()
    var customizeBoardId by remember { mutableStateOf<Long?>(null) }
    val c = DeckTheme.colors

    ui.effects(snackbar) { settingsOpen = true }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Message -> {
                    val r = snackbar.showSnackbar(e.text, actionLabel = if (e.undoCardId != null) "Rückgängig" else null, duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed && e.undoCardId != null) vm.toggleDone(e.undoCardId, fromUndo = true)
                }
                is UiEvent.AskCreateDoneStack -> askDoneStack = e
            }
        }
    }

    // Zurück schließt zuerst die Einstellungen, dann das Board; die Karte schließt das Sheet selbst.
    PlatformBackHandler(enabled = openCardId == null && (settingsOpen || openBoardId != null)) {
        if (settingsOpen) settingsOpen = false else openBoardId = null
    }

    val showBar = openBoardId == null && !settingsOpen
    val nextCards by vm.nextCards.collectAsStateWithLifecycle()
    val due = remember(tasks, me) { dueSummary(tasks, me) }
    val boardColorsByTitle = remember(boards) { boards.mapIndexed { i, b -> b.title to boardColor(b.color, i) }.toMap() }
    val tabItems = Tab.entries.map { TabItem(it.label, it.icon, it.fill, if (it == Tab.Changes) unread else 0) }

    Scaffold(
        containerColor = if (showBar) c.head else MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    data, shape = RoundedCornerShape(17.dp),
                    containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background,
                    actionColor = MaterialTheme.colorScheme.background,
                )
            }
        },
        bottomBar = { if (showBar) TabBar(tabItems, tab.ordinal) { tab = Tab.entries[it] } },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            AnimatedContent(
                targetState = Triple(openBoardId, settingsOpen, tab),
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "screen",
            ) { (boardId, inSettings, currentTab) ->
                when {
                    inSettings -> SettingsScreen(
                        ui.settings(settings, vm::updateSettings), settings, account = account, accounts = accountList,
                        onSwitchAccount = vm::switchAccount, onAddAccount = vm::addAccount, darkNow = darkNow, onBack = { settingsOpen = false },
                        onChange = vm::updateSettings, onLogout = vm::logout,
                    )
                    boardId != null -> {
                        val stacks by remember(boardId) { vm.stacks(boardId) }.collectAsStateWithLifecycle(emptyList())
                        val cards by remember(boardId) { vm.boardCards(boardId) }.collectAsStateWithLifecycle(emptyList())
                        val board = boards.firstOrNull { it.id == boardId }
                        BoardScreen(
                            title = board?.title ?: openBoardTitle, color = boardColor(board?.color, boards.indexOf(board)),
                            stacks = stacks, cards = cards, assignees = allAssignees, me = me, loading = refreshing, onRefresh = vm::refresh,
                            onBack = { openBoardId = null },
                            onShift = vm::shiftCard, onMove = vm::moveCard, onDelete = vm::deleteCard,
                            onOpenCard = { openCardId = it },
                            onCreate = { stackId, t, dueDay -> vm.createCard(boardId, stackId, t, dueDay) },
                            startWithNewCard = startNewCard, onNewCardStarted = { startNewCard = false },
                        )
                    }
                    currentTab == Tab.Boards -> BoardsScreen(
                        boards = boards,
                        openCounts = stats.associate { it.boardId to it.open },
                        nextCards = nextCards,
                        newCounts = changeEvents.filter { !it.isRead }.groupingBy { it.boardTitle }.eachCount(),
                        due = due, me = me, loading = refreshing, error = refreshError, onRetry = vm::refresh,
                        onOpenSettings = { settingsOpen = true }, onOpenTasks = { tab = Tab.Tasks },
                        onCustomize = { customizeBoardId = it.id },
                        onOpen = { b, rect ->
                            openBoardTitle = b.title
                            fly = FlyState(rect, boardColor(b.color, boards.indexOf(b)), b.id)
                        },
                    )
                    currentTab == Tab.Changes -> ChangesScreen(
                        changeEvents, me = me, boardColors = boardColorsByTitle, refreshing = refreshing, onRefresh = vm::refresh, onOpenCard = { openCardId = it },
                        onReadAll = vm::markEventsRead, onOpenSettings = { settingsOpen = true },
                    )
                    else -> TasksScreen(
                        tasks, me, loading = refreshing, error = refreshError, onRetry = vm::refresh,
                        onToggle = { vm.togglePerson(it, me) }, onTick = { vm.toggleDone(it) }, onOpen = { openCardId = it },
                        onOpenSettings = { settingsOpen = true },
                    )
                }
            }
            if (pending > 0) {
                Text(
                    "$pending Änderung(en) warten auf Synchronisierung",
                    fontSize = 13.sp, color = c.ink2,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp, start = 20.dp, end = 20.dp)
                        .clip(RoundedCornerShape(12.dp)).background(c.sunk).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }

    // Übergang ins Board: die Karte des Stapels wächst zum ganzen Board (Kopf in Board-Farbe, darunter das Blatt), dann blendet sie aus.
    fly?.let { f -> BoardFly(f, onArrived = { openBoardId = f.boardId }, onDone = { fly = null }) }

    // Kartendetail als unteres Blatt (wie im Entwurf), über allem.
    openCardId?.let { cardId ->
        val card by remember(cardId) { vm.card(cardId) }.collectAsStateWithLifecycle(null)
        val current = card
        val stacks by remember(current?.boardId) { vm.stacks(current?.boardId ?: -1) }.collectAsStateWithLifecycle(emptyList())
        LaunchedEffect(cardId) { vm.loadComments(cardId) }
        val detail by vm.boardDetail.collectAsStateWithLifecycle()
        val files by vm.attachments.collectAsStateWithLifecycle()
        LaunchedEffect(current?.id) { current?.let { vm.loadAttachments(it) } }
        LaunchedEffect(current?.boardId) { current?.boardId?.let { vm.loadBoardDetail(it) } }
        if (current != null) {
            ModalBottomSheet(
                onDismissRequest = { openCardId = null },
                // Ohne diesen Abstand liegt der Kopf unter iOS hinter Uhrzeit und Akkuanzeige.
                modifier = Modifier.statusBarsPadding(),
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), dragHandle = null,
                scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
            ) {
                val cardBoard = boards.firstOrNull { it.id == current.boardId }
                CardDetailContent(
                    card = current, boardTitle = cardBoard?.title.orEmpty(), boardColor = boardColor(cardBoard?.color, boards.indexOf(cardBoard)), stacks = stacks, people = allAssignees.filter { it.cardId == cardId }, comments = comments,
                    boardDetail = detail, attachments = files, onOpenAttachment = { vm.openAttachment(current, it) }, onToggleLabel = { l, on -> vm.setLabel(current, l, on) }, onToggleAssignee = { u, on -> vm.setAssignee(current, u, on) },
                    onClose = { openCardId = null },
                    onSave = { t, d, due -> vm.updateCard(cardId, t, d, due) },
                    onMove = { vm.moveCard(cardId, it) },
                    onTick = { vm.toggleDone(cardId); openCardId = null },
                    onDelete = { openCardId = null; vm.deleteCard(cardId) },
                    onComment = { vm.addComment(cardId, it) },
                )
            }
        }
    }

    // Langer Druck auf ein Board: eigene Farbe und Reihenfolge.
    boards.firstOrNull { it.id == customizeBoardId }?.let { board ->
        val index = boards.indexOf(board)
        BoardCustomizeSheet(
            title = board.title, color = boardColor(board.color, index), ownColor = vm.ownColor(board.id),
            canMoveUp = index > 0, canMoveDown = index < boards.lastIndex,
            onColor = { vm.setBoardColor(board.id, it) }, onMove = { vm.moveBoard(board.id, it) },
            onDismiss = { customizeBoardId = null },
        )
    }

    askDoneStack?.let { ask ->
        AlertDialog(
            onDismissRequest = { askDoneStack = null },
            title = { Text("Spalte „Erledigt“ fehlt") },
            text = { Text("Dieses Board hat keine Spalte „Erledigt“. Soll ich sie anlegen und die Karte dorthin verschieben?") },
            confirmButton = { TextButton(onClick = { vm.createDoneStackAndMark(ask.boardId, ask.cardId); askDoneStack = null }) { Text("Anlegen") } },
            dismissButton = { TextButton(onClick = { askDoneStack = null }) { Text("Abbrechen") } },
        )
    }
}

private fun dueSummary(ui: TasksUi, me: String): DueSummary {
    val today = DueDay.today()
    val mine = ui.groups.filterKeys { it != TaskGroup.Done }.values.flatten().filter { t -> t.people.any { it.uid == me } }
    return DueSummary(
        overdue = mine.count { t -> t.dueEpochDay.let { it != null && it < today } },
        today = mine.count { it.dueEpochDay == today },
        tomorrow = mine.count { it.dueEpochDay == today + 1 },
    )
}

private data class FlyState(val from: androidx.compose.ui.geometry.Rect, val color: androidx.compose.ui.graphics.Color, val boardId: Long)

@Composable
private fun BoardFly(f: FlyState, onArrived: () -> Unit, onDone: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val windowWidth = maxWidth
    val windowHeight = maxHeight
    val density = androidx.compose.ui.platform.LocalDensity.current
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(f) {
        progress.animateTo(1f, tween(260, easing = androidx.compose.animation.core.CubicBezierEasing(.3f, .8f, .3f, 1f)))
        onArrived()
        // Erst ausblenden, wenn das Board darunter steht, sonst scheint die Liste durch.
        alpha.animateTo(0f, tween(160, delayMillis = 120))
        onDone()
    }
    val statusTop = WindowInsets.statusBars.getTop(density)
    val headerH = statusTop + with(density) { 240.dp.toPx() }
    val targetH = with(density) { windowHeight.toPx() }
    val targetW = with(density) { windowWidth.toPx() }
    val sheet = MaterialTheme.colorScheme.background
    val p = progress.value
    fun mix(a: Float, b: Float) = a + (b - a) * p
    Box(
        Modifier
            .offset { androidx.compose.ui.unit.IntOffset(mix(f.from.left, 0f).toInt(), mix(f.from.top, 0f).toInt()) }
            .size(with(density) { mix(f.from.width, targetW).toDp() }, with(density) { mix(f.from.height, targetH).toDp() })
            .graphicsLayer { this.alpha = alpha.value }
            .clip(RoundedCornerShape((20f * (1f - p)).dp))
            .background(f.color)
            .drawBehind {
                // Das Blatt unter dem Kopf kommt während des Flugs dazu.
                if (size.height > headerH) drawRoundRect(
                    sheet, topLeft = androidx.compose.ui.geometry.Offset(0f, headerH),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height - headerH + 26.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(26.dp.toPx()), alpha = p,
                )
            },
    )
}
