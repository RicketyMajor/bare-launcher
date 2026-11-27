package dev.ricketymajor.bare.notes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem
import kotlinx.coroutines.launch

/** `:notas` (SPEC M1): newest first; tap a note for copiar · compartir · hecha · borrar. */
class NotasActivity : ComponentActivity() {

    private val notes by lazy { (application as BareApp).container.notes }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            val all by notes.all.collectAsState(initial = emptyList())
            var open by remember { mutableStateOf<Long?>(null) }
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .background(Tui.Background)
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                item { BasicText("bare › notas", Modifier.padding(bottom = 16.dp), style = Tui.Item) }
                if (all.isEmpty()) item { BasicText("sin notas", style = Tui.Small) }
                items(all, key = { it.id }) { note ->
                    Column {
                        TuiItem(
                            "${noteStamp(note.created)}  ${if (note.done) "x " else ""}${note.text}",
                            style = if (note.done) Tui.Item.copy(color = Tui.Secondary) else Tui.Item,
                        ) { open = if (open == note.id) null else note.id }
                        if (open == note.id) Expanded(note)
                    }
                }
            }
        }
    }

    @Composable
    private fun Expanded(note: Note) {
        BasicText(note.text, Modifier.padding(vertical = 4.dp), style = Tui.Small.copy(color = Tui.Text))
        val action = Tui.Small.copy(color = Tui.Text)
        Row {
            TuiItem("[copiar]", Modifier.weight(1f), style = action) { copy(note.text) }
            TuiItem("[compartir]", Modifier.weight(1.3f), style = action) { share(note.text) }
            TuiItem(if (note.done) "[pendiente]" else "[hecha]", Modifier.weight(1.3f), style = action) {
                lifecycleScope.launch { notes.setDone(note.id, !note.done) }
            }
            TuiItem("[borrar]", Modifier.weight(1f), style = action) {
                lifecycleScope.launch { notes.delete(note.id) }
            }
        }
    }

    private fun copy(text: String) =
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("nota", text))

    private fun share(text: String) = startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
    )
}
