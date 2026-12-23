package de.theo687.deck.ui.boards

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import de.theo687.deck.ui.theme.DeckTheme

/** Rückfrage vor dem Löschen einer Karte. */
@Composable
internal fun DeleteCardDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Karte löschen?") },
        text = { Text("„$title“ wird auch in Nextcloud gelöscht.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Löschen", color = DeckTheme.colors.err) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
