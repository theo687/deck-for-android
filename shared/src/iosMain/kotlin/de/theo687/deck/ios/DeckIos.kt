package de.theo687.deck.ios

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.window.ComposeUIViewController
import androidx.room.Room
import de.theo687.deck.DeckRoot
import de.theo687.deck.DeckUiPlatform
import de.theo687.deck.MainViewModel
import de.theo687.deck.data.Accounts
import de.theo687.deck.data.KeyValueStore
import de.theo687.deck.data.local.DeckDatabase
import de.theo687.deck.data.local.createDeckDatabase
import de.theo687.deck.ui.common.BackDispatcher
import de.theo687.deck.ui.common.statusBarListener
import de.theo687.deck.widget.WidgetSnapshot
import de.theo687.deck.widget.widgetSnapshot
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import platform.UIKit.UIViewController

/** Einstiegspunkt für die Swift-Hülle. Genau eine Instanz pro Prozess. */
class DeckIos(
    private val host: IosHost,
    settingsStore: KeyValueStore,
    metaStore: KeyValueStore,
    private val databasePath: String,
) {
    private val databases = mutableMapOf<Int, DeckDatabase>()
    private val platform = IosDeckPlatform(host, settingsStore, metaStore, ::dao, ::writeWidget)
    private val accounts = Accounts(platform)
    private val viewModel by lazy { MainViewModel(platform) }
    private val scope = MainScope()
    private val meta = metaStore

    init {
        platform.scheduleSync(platform.settings.load(), loggedIn = accounts.active() != null)
    }

    /** Je Konto eine Datenbank neben der bisherigen deck.db. Nur vom Hauptthread aufgerufen. */
    private fun dao(slot: Int) = databases.getOrPut(slot) {
        val path = if (slot == 0) databasePath else databasePath.removeSuffix(".db") + "_$slot.db"
        createDeckDatabase(Room.databaseBuilder<DeckDatabase>(name = path))
    }.dao()

    /** Abgleich aus einem iOS-Hintergrundfenster; die Rückgabe bricht ihn ab, wenn die Zeit ausläuft. */
    fun backgroundRefresh(done: (Boolean) -> Unit): () -> Unit {
        // iOS führt jeden Auftrag nur einmal aus, also gleich den nächsten einplanen.
        platform.scheduleSync(platform.settings.load(), loggedIn = accounts.active() != null)
        val job = scope.launch {
            var success = false
            try {
                success = runCatching { backgroundSync(platform, accounts, host) }.getOrDefault(false)
                runCatching { writeWidget() }
            } finally {
                done(success)
            }
        }
        return { job.cancel() }
    }

    /** Beim Verlassen der App: erst dann ist das Widget wieder zu sehen. */
    fun publishWidget() {
        scope.launch { runCatching { writeWidget() } }
    }

    private suspend fun writeWidget() {
        val account = accounts.active()
        val dao = account?.let { accounts.dao(it.slot) }
        val rows = account?.let { accounts.look(it.slot).recolor(dao!!.taskRowsOnce()) }.orEmpty()
        val snapshot = widgetSnapshot(rows, dao?.allAssignees().orEmpty(), account?.name, platform.settings.load())
        host.updateWidget(Json.encodeToString(WidgetSnapshot.serializer(), snapshot))
    }

    fun viewController(): UIViewController {
        statusBarListener = host::setDarkStatusBarIcons
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) = host.openUrl(uri)
        }
        val ui = DeckUiPlatform(
            settings = { _, onChange -> iosSettingsPlatform(host, onChange) },
            effects = { _, _ -> IosNotificationPrompt(host, meta, viewModel) },
        )
        return ComposeUIViewController {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { DeckRoot(viewModel, ui) }
        }
    }

    /** Wischen vom linken Rand. */
    fun back() = BackDispatcher.back()
}
