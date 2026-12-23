package de.theo687.deck.ios

import de.theo687.deck.DeckPlatform
import de.theo687.deck.data.DeckRepository
import de.theo687.deck.data.KeyValueStore
import de.theo687.deck.data.local.CardEntity
import de.theo687.deck.data.local.DeckDao
import de.theo687.deck.data.remote.AttachmentDto
import de.theo687.deck.data.sync.AppSettings
import de.theo687.deck.data.sync.SettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

internal class IosDeckPlatform(
    private val host: IosHost,
    settingsStore: KeyValueStore,
    override val meta: KeyValueStore,
    private val daoFor: (Int) -> DeckDao,
    private val writeWidget: suspend () -> Unit,
) : DeckPlatform {
    override val settings = AppSettings(settingsStore)
    override fun credentials(slot: Int) = host.credentials(slot)
    override fun dao(slot: Int) = daoFor(slot)

    override suspend fun refreshWidgets() = writeWidget()

    override fun scheduleSync(settings: SettingsState, loggedIn: Boolean) {
        // Nach erfolgreicher Anmeldung liegt der Browser noch über der App.
        if (loggedIn) host.closeBrowser()
        host.scheduleRefresh(loggedIn && settings.syncEnabled, settings.intervalMinutes)
    }

    override suspend fun openAttachment(repository: DeckRepository, card: CardEntity, attachment: AttachmentDto) {
        val safeName = attachment.data.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "datei" }
        val path = Path(host.attachmentDirectory(), "${attachment.id}_$safeName")
        withContext(Dispatchers.IO) {
            val sink = SystemFileSystem.sink(path).buffered()
            try {
                repository.downloadAttachment(card, attachment) { buffer, length -> sink.write(buffer, 0, length) }
            } finally {
                sink.close()
            }
        }
        host.previewFile(path.toString())
    }
}
