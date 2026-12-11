package dev.ricketymajor.bare.avisos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.ui.tui.Tui

private val NormalTitle = Tui.Alert.copy(color = Tui.Text)

/**
 * SPEC 5.3 / design F2 (2026-11-08): one block per conversation or email, title (amber = alta) and latest
 * message. The whole block is one target that opens it; long-press for the menu. Same-app items stay together.
 */
@Composable
fun AvisosBlock(groups: List<AppGroup>, onOpen: (Aviso) -> Unit, onLong: (Aviso) -> Unit) {
    BasicText("AVISOS", style = Tui.Small)
    groups.forEach { g ->
        g.rows.forEach { a ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Tui.MinTouch)
                    .combinedClickable(onLongClick = { onLong(a) }) { onOpen(a) }
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                val title = if (a.priority == Priority.HIGH) Tui.Alert else NormalTitle
                BasicText(itemTitle(g.label, a), style = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                itemText(a)?.let { BasicText("  $it", style = Tui.Detail, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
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
