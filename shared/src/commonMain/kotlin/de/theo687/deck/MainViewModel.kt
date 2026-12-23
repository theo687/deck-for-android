package de.theo687.deck

import de.theo687.deck.data.DueDay
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.theo687.deck.data.DeckRepository
import de.theo687.deck.data.ToggleResult
import de.theo687.deck.data.local.CardEntity
import de.theo687.deck.data.local.StackEntity
import de.theo687.deck.data.remote.AttachmentDto
import de.theo687.deck.data.remote.BoardDetailDto
import de.theo687.deck.data.remote.CommentDto
import de.theo687.deck.data.remote.LabelDto
import de.theo687.deck.data.remote.UserDto
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import de.theo687.deck.data.Account
import de.theo687.deck.data.Accounts
import de.theo687.deck.data.auth.LoginFailedException
import de.theo687.deck.data.auth.LoginFlowV2
import de.theo687.deck.data.local.BoardEntity
import de.theo687.deck.data.local.ChangeEventEntity
import de.theo687.deck.data.sync.SettingsState
import de.theo687.deck.ui.tasks.Person
import de.theo687.deck.ui.tasks.TaskGroup
import de.theo687.deck.ui.tasks.TaskItem
import de.theo687.deck.ui.tasks.allPeople
import de.theo687.deck.ui.tasks.buildTasks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Einmalige Ereignisse für die Oberfläche (Snackbar mit „Rückgängig“, Rückfrage). */
sealed interface UiEvent {
    data class Message(val text: String, val undoCardId: Long? = null) : UiEvent
    data class AskCreateDoneStack(val boardId: Long, val cardId: Long) : UiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(private val platform: DeckPlatform) : ViewModel() {
    private val loginFlow = LoginFlowV2()

    private val accounts = Accounts(platform)

    /** Das aktive Konto; null = niemand angemeldet. */
    val session = MutableStateFlow(accounts.active())
    val accountList = MutableStateFlow(accounts.all())
    /** true = Anmeldung eines weiteren Kontos läuft neben dem bestehenden. */
    val addingAccount = MutableStateFlow(false)
    val loginUi = MutableStateFlow<LoginUi>(LoginUi.Idle)
    val refreshing = MutableStateFlow(false)
    val refreshError = MutableStateFlow<String?>(null)

    private val repository: StateFlow<DeckRepository?> = session
        .map { a -> a?.let(accounts::repository) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** null = Standard: nur „Ich“. */
    private val selection = MutableStateFlow<Set<String>?>(null)

    val boards: StateFlow<List<BoardEntity>> = repository
        .flatMapLatest { it?.boards ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tasks: StateFlow<TasksUi> = repository.flatMapLatest { repo ->
        if (repo == null) flowOf(TasksUi())
        else combine(repo.taskRows, repo.assignees, selection, session) { rows, assignees, sel, account ->
            val me = account?.name.orEmpty()
            val effective = sel ?: setOf(me)
            TasksUi(
                people = allPeople(assignees, me),
                selected = effective,
                groups = buildTasks(rows, assignees, effective, DueDay.today()),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TasksUi())

    private var loginJob: Job? = null

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val pendingCount: StateFlow<Int> = repository
        .flatMapLatest { it?.pendingCount ?: flowOf(0) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val changeEvents: StateFlow<List<ChangeEventEntity>> = repository
        .flatMapLatest { it?.events ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val unreadEvents: StateFlow<Int> = repository
        .flatMapLatest { it?.unreadEvents ?: flowOf(0) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun markEventsRead() {
        val repo = repository.value ?: return
        viewModelScope.launch { repo.markEventsRead() }
    }

    val settings = MutableStateFlow(platform.settings.load())

    fun updateSettings(change: (SettingsState) -> SettingsState) {
        val old = settings.value
        val next = change(old)
        settings.value = next
        platform.settings.save(next)
        // Nur neu planen, wenn sich der Abgleich selbst ändert (nicht bei Farben oder Darstellung).
        if (next.syncEnabled != old.syncEnabled || next.intervalMinutes != old.intervalMinutes) {
            platform.scheduleSync(next, loggedIn = session.value != null)
        }
    }

    val nextCards: StateFlow<Map<Long, NextCard>> = repository
        .flatMapLatest { it?.taskRows ?: flowOf(emptyList()) }
        .map { rows ->
            rows.filter { !it.done && !de.theo687.deck.ui.tasks.isDoneStack(it.stackTitle) }
                .groupBy { it.boardId }
                .mapValues { (_, l) -> l.first().let { NextCard(it.title, it.dueEpochDay) } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val boardStats: StateFlow<List<de.theo687.deck.data.local.BoardStat>> = repository
        .flatMapLatest { it?.boardStats ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val assignees: StateFlow<List<de.theo687.deck.data.local.CardAssigneeEntity>> = repository
        .flatMapLatest { it?.assignees ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val comments = MutableStateFlow<List<CommentDto>>(emptyList())

    fun stacks(boardId: Long): kotlinx.coroutines.flow.Flow<List<StackEntity>> =
        repository.flatMapLatest { it?.stacks(boardId) ?: flowOf(emptyList()) }

    fun boardCards(boardId: Long): kotlinx.coroutines.flow.Flow<List<CardEntity>> =
        repository.flatMapLatest { it?.boardCards(boardId) ?: flowOf(emptyList()) }

    fun card(cardId: Long): kotlinx.coroutines.flow.Flow<CardEntity?> =
        repository.flatMapLatest { it?.card(cardId) ?: flowOf(null) }

    /** Abhaken bzw. Wieder öffnen; [fromUndo] verhindert, dass das Rückgängig-Ergebnis selbst wieder „Rückgängig“ anbietet. */
    fun toggleDone(cardId: Long, fromUndo: Boolean = false) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            val result = repo.toggleDone(cardId)
            refreshWidget()
            when (val r = result) {
                is ToggleResult.Changed -> _events.emit(
                    UiEvent.Message(
                        if (r.markedDone) "Nach „${r.targetTitle}“ verschoben" else "Wieder geöffnet, zurück in „${r.targetTitle}“",
                        undoCardId = if (fromUndo) null else cardId,
                    ),
                )
                is ToggleResult.NeedsDoneStack -> _events.emit(UiEvent.AskCreateDoneStack(r.boardId, cardId))
                ToggleResult.Unavailable -> _events.emit(UiEvent.Message("Aktion nicht möglich"))
            }
        }
    }

    fun createDoneStackAndMark(boardId: Long, cardId: Long) = online("Spalte „Erledigt“ konnte nicht angelegt werden") {
        it.createDoneStack(boardId)
        toggleDone(cardId)
    }

    private suspend fun refreshWidget() {
        runCatching { platform.refreshWidgets() }
    }

    fun shiftCard(cardId: Long, delta: Int) {
        val repo = repository.value ?: return
        viewModelScope.launch { repo.shiftCard(cardId, delta) }
    }

    fun moveCard(cardId: Long, stackId: Long) {
        val repo = repository.value ?: return
        viewModelScope.launch { repo.moveCard(cardId, stackId) }
    }

    fun deleteCard(cardId: Long) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            repo.deleteCard(cardId)
            refreshWidget()
            _events.emit(UiEvent.Message("Karte gelöscht"))
        }
    }

    fun updateCard(cardId: Long, title: String, description: String, dueEpochDay: Long?) {
        val repo = repository.value ?: return
        viewModelScope.launch { repo.updateCard(cardId, title, description, dueEpochDay) }
    }

    fun createCard(boardId: Long, stackId: Long, title: String, dueEpochDay: Long? = null) = online("Karte konnte nicht angelegt werden (offline?)") {
        it.createCard(boardId, stackId, title, dueEpochDay)
    }

    /** Labels und Mitglieder des geöffneten Boards (für die Auswahl im Kartendetail). */
    val boardDetail = MutableStateFlow<BoardDetailDto?>(null)

    fun loadBoardDetail(boardId: Long) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            boardDetail.value = null
            boardDetail.value = runCatching { repo.boardDetail(boardId) }.getOrNull()
        }
    }

    fun setLabel(card: CardEntity, label: LabelDto, on: Boolean) = online("Label konnte nicht geändert werden (offline?)") { it.setLabel(card, label, on) }

    fun setAssignee(card: CardEntity, user: UserDto, on: Boolean) = online("Zuständigkeit konnte nicht geändert werden (offline?)") { it.setAssignee(card, user, on) }

    val attachments = MutableStateFlow<List<AttachmentDto>>(emptyList())

    fun loadAttachments(card: CardEntity) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            attachments.value = emptyList()
            attachments.value = runCatching { repo.attachments(card) }.getOrDefault(emptyList()).filter { it.type == "deck_file" }
        }
    }

    /** Lädt den Anhang und öffnet ihn mit einer passenden App. */
    fun openAttachment(card: CardEntity, attachment: AttachmentDto) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            try {
                platform.openAttachment(repo, card, attachment)
            } catch (e: Exception) {
                _events.emit(UiEvent.Message("Anhang konnte nicht geöffnet werden"))
            }
        }
    }

    fun loadComments(cardId: Long) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            comments.value = emptyList()
            comments.value = runCatching { repo.comments(cardId) }.getOrDefault(emptyList())
        }
    }

    fun addComment(cardId: Long, text: String) = online("Kommentar konnte nicht gesendet werden (offline?)") {
        it.addComment(cardId, text)
        comments.value = runCatching { it.comments(cardId) }.getOrDefault(comments.value)
    }

    /** Aktionen, die den Server brauchen (kein Offline-Queue): Fehler als Meldung statt Absturz. */
    private fun online(errorText: String, block: suspend (DeckRepository) -> Unit) {
        val repo = repository.value ?: return
        viewModelScope.launch {
            try {
                block(repo)
            } catch (e: Exception) {
                _events.emit(UiEvent.Message(errorText))
            }
        }
    }

    init {
        if (session.value != null) refresh()
    }

    fun startLogin(serverInput: String) {
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            try {
                val s = loginFlow.start(serverInput)
                loginUi.value = LoginUi.Waiting(s.loginUrl)
                val account = accounts.add(loginFlow.awaitCredentials(s))
                addingAccount.value = false
                platform.scheduleSync(settings.value, loggedIn = true)
                loginUi.value = LoginUi.Idle
                show(account)
            } catch (e: LoginFailedException) {
                loginUi.value = LoginUi.Failed(e.message ?: "Anmeldung fehlgeschlagen")
            }
        }
    }

    fun cancelLogin() {
        loginJob?.cancel()
        loginUi.value = LoginUi.Idle
    }

    fun addAccount() {
        addingAccount.value = true
    }

    fun cancelAddAccount() {
        cancelLogin()
        addingAccount.value = false
    }

    fun switchAccount(slot: Int) {
        if (slot == session.value?.slot) return
        val account = accounts.find(slot) ?: return
        accounts.activate(slot)
        show(account)
    }

    /** Stellt die Oberfläche auf [account] um und gleicht ab. */
    private fun show(account: Account?) {
        selection.value = null
        comments.value = emptyList()
        attachments.value = emptyList()
        boardDetail.value = null
        refreshError.value = null
        refreshing.value = false
        session.value = account
        accountList.value = accounts.all()
        refresh()
        viewModelScope.launch { refreshWidget() }
    }

    fun setBoardColor(boardId: Long, color: String?) {
        repository.value?.setBoardColor(boardId, color)
        viewModelScope.launch { refreshWidget() }
    }

    fun moveBoard(boardId: Long, delta: Int) {
        repository.value?.moveBoard(boards.value.map { it.id }, boardId, delta)
        viewModelScope.launch { refreshWidget() }
    }

    /** Boards, deren Farbe vom Server abweicht. */
    fun ownColor(boardId: Long): String? = repository.value?.boardColors?.get(boardId)

    fun togglePerson(uid: String, me: String) = selection.update { cur ->
        val set = (cur ?: setOf(me)).toMutableSet()
        if (!set.add(uid)) set.remove(uid)
        set
    }

    fun refresh() {
        val repo = repository.value ?: return
        viewModelScope.launch {
            refreshing.value = true
            refreshError.value = null
            try {
                repo.refresh()
                refreshWidget()
            } catch (e: Exception) {
                // Nach einem Kontowechsel gehört der Fehler nicht mehr zur Anzeige.
                if (repo === repository.value) refreshError.value = e.message ?: "Aktualisieren fehlgeschlagen"
            } finally {
                if (repo === repository.value) refreshing.value = false
            }
        }
    }

    /** Meldet das aktive Konto ab; gibt es weitere, wird das nächste angezeigt. */
    fun logout() {
        val slot = session.value?.slot ?: return
        viewModelScope.launch {
            accounts.remove(slot)
            val next = accounts.active()
            platform.scheduleSync(settings.value, loggedIn = next != null)
            show(next)
        }
    }
}
