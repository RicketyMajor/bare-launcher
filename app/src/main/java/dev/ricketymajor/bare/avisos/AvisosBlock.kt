package dev.ricketymajor.bare.avisos

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem

private val NormalHeader = Tui.Alert.copy(color = Tui.Text)

/** SPEC 5.3: header per app (amber = alta, white = normal), one tappable row per conversation or email. */
@Composable
fun AvisosBlock(
    groups: List<AppGroup>,
    onHeader: (AppGroup) -> Unit,
    onRow: (Aviso) -> Unit,
    onRowLong: (Aviso) -> Unit,
) {
    BasicText("AVISOS", style = Tui.Small)
    groups.forEach { g ->
        TuiItem("${g.label} · ${g.rows.size}", style = if (g.priority == Priority.HIGH) Tui.Alert else NormalHeader) { onHeader(g) }
        g.rows.forEach { a ->
            TuiItem("  ${rowText(a)}", style = Tui.Detail, onLongClick = { onRowLong(a) }) { onRow(a) }
        }
    }
}
