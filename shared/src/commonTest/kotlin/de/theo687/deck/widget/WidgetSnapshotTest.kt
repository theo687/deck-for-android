package de.theo687.deck.widget

import de.theo687.deck.data.local.CardAssigneeEntity
import de.theo687.deck.data.local.TaskRow
import de.theo687.deck.data.sync.SettingsState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class WidgetSnapshotTest {
    private fun row(id: Long, stack: String = "Offen", done: Boolean = false) =
        TaskRow(id, "Karte $id", null, 1, "Board", "000000", stack, done)

    @Test fun onlyOpenCardsAssignedToMe() {
        val snapshot = widgetSnapshot(
            rows = listOf(row(1), row(2, done = true), row(3, stack = "Erledigt"), row(4)),
            assignees = listOf(1L, 2L, 3L).map { CardAssigneeEntity(it, "ich", "Ich") } + CardAssigneeEntity(4, "du", "Du"),
            me = "ich",
            settings = SettingsState(),
        )
        assertEquals(listOf("Karte 1"), snapshot.items.map { it.title })
        // Schwarze Boardfarbe wird wie in der App aufgehellt.
        assertEquals("636363", snapshot.items.single().color)
        assertEquals(snapshot.dark, snapshot.light)
    }

    @Test fun signedOutWithoutAccount() {
        assertFalse(widgetSnapshot(emptyList(), emptyList(), null, SettingsState()).signedIn)
    }
}
