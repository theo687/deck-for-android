package de.theo687.deck.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import de.theo687.deck.data.local.CardAssigneeEntity
import de.theo687.deck.data.local.TaskRow
import de.theo687.deck.data.sync.SettingsState
import de.theo687.deck.ui.common.boardColor
import de.theo687.deck.ui.tasks.isDoneStack
import de.theo687.deck.ui.theme.baseTokens
import kotlinx.serialization.Serializable

/**
 * Alles, was das iOS-Widget anzeigt. Die App schreibt den Stand als JSON; das Widget liest ihn nur
 * und braucht weder Zugangsdaten noch Datenbank.
 */
@Serializable
data class WidgetSnapshot(
    val signedIn: Boolean,
    val items: List<WidgetItem>,
    val light: WidgetColors,
    val dark: WidgetColors,
)

@Serializable
data class WidgetItem(val title: String, val board: String, val color: String, val due: Long? = null)

/** Farben als „RRGGBB“. */
@Serializable
data class WidgetColors(val bg: String, val surface: String, val ink: String, val ink2: String, val err: String)

private const val MAX_ITEMS = 20

/** Offene Karten, die [me] zugewiesen sind, in der Reihenfolge von [rows] (nach Frist). Ohne [me]: abgemeldet. */
fun widgetSnapshot(
    rows: List<TaskRow>,
    assignees: List<CardAssigneeEntity>,
    me: String?,
    settings: SettingsState,
): WidgetSnapshot {
    val mine = assignees.filter { it.uid == me }.map { it.cardId }.toSet()
    val items = rows.filter { it.cardId in mine && !it.done && !isDoneStack(it.stackTitle) }.take(MAX_ITEMS).map {
        WidgetItem(it.title, it.boardTitle, hex(boardColor(it.boardColor, it.boardId.toInt())), it.dueEpochDay)
    }
    fun colors(dark: Boolean) = baseTokens(dark, settings.palette).let {
        WidgetColors(hex(it.bg), hex(it.surface), hex(it.ink), hex(it.ink2), hex(it.err))
    }
    // Feste Darstellung in der App gilt auch für das Widget; nur „System“ folgt dem Gerät.
    return WidgetSnapshot(
        signedIn = me != null,
        items = items,
        light = colors(dark = settings.themeMode == "Dark"),
        dark = colors(dark = settings.themeMode != "Light"),
    )
}

private fun hex(color: Color) = color.toArgb().and(0xFFFFFF).toString(16).padStart(6, '0')
