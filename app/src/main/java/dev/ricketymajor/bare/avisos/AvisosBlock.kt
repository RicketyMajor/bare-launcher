package dev.ricketymajor.bare.avisos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

/** SPEC M2 group summary: grey, never amber, never re-alerts. Each group is a 48 dp target that opens its chat. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupsLine(summary: List<Aviso>, onClick: (Aviso) -> Unit) {
    if (summary.isEmpty()) return
    FlowRow {
        Box(Modifier.heightIn(min = Tui.MinTouch).padding(end = 12.dp), contentAlignment = Alignment.CenterStart) {
            BasicText("grupos", style = Tui.Small)
        }
        summary.forEachIndexed { i, a ->
            Box(
                Modifier.heightIn(min = Tui.MinTouch).clickable { onClick(a) }.padding(end = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) { BasicText(groupText(a) + if (i < summary.lastIndex) " ·" else "", style = Tui.Small) }
        }
    }
}
