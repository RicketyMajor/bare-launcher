package dev.ricketymajor.bare.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.ricketymajor.bare.config.Shortcut
import dev.ricketymajor.bare.ui.tui.TuiItem

/** SPEC 5.2 (v0.3): `[teléfono] [cámara] [qr]`, widths by label length so all fit at 20 sp (~28 columns). */
@Composable
fun ShortcutRow(shortcuts: List<Shortcut>, onClick: (Shortcut) -> Unit) {
    if (shortcuts.isEmpty()) return
    Row(Modifier.fillMaxWidth()) {
        shortcuts.forEach { s ->
            val text = "[${s.label}]"
            TuiItem(text, Modifier.weight(text.length.toFloat())) { onClick(s) }
        }
    }
}
