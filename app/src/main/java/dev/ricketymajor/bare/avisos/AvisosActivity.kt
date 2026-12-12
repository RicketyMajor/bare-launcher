package dev.ricketymajor.bare.avisos

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem
import java.time.ZoneId

/** `:avisos` (design F2): last 7 days, newest first; pending in amber (alta) or white, resolved in grey. */
class AvisosActivity : ComponentActivity() {

    private val container by lazy { (application as BareApp).container }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val since = System.currentTimeMillis() - WEEK_MS
        setContent {
            val all by container.avisos.history(since).collectAsState(initial = emptyList())
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .background(Tui.Background)
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                item { BasicText("bare › avisos", Modifier.padding(bottom = 16.dp), style = Tui.Item) }
                if (all.isEmpty()) item { BasicText("sin avisos en 7 días", style = Tui.Small) }
                items(all, key = { it.id }) { a ->
                    val color = when {
                        a.resolvedAt != null -> Tui.Secondary
                        a.priority == Priority.HIGH -> Tui.Accent
                        else -> Tui.Text
                    }
                    TuiItem(historyLine(a, now, zone, container::appLabel), style = Tui.Detail.copy(color = color)) {
                        openAviso(a, container.avisos)
                    }
                }
            }
        }
    }
}
