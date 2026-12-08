package dev.ricketymajor.bare.ui.tui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ricketymajor.bare.R
import java.util.Locale

/** UI dates and times are always Chilean Spanish, whatever the phone language. Top-level so JVM tests don't load fonts. */
val EsCl: Locale = Locale.forLanguageTag("es-CL")

/** Visual language shared with Spindle (SPEC 5.1): black, monospace text, amber only for alerts. */
object Tui {
    val Background = Color(0xFF000000)
    val Text = Color(0xFFFFFFFF)
    val Secondary = Color(0xFF8A8A8A)
    val Accent = Color(0xFFFFB000)

    private val Mono = FontFamily(
        Font(R.font.jetbrains_mono_regular),
        Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
    )
    val Clock = TextStyle(fontFamily = Mono, fontSize = 64.sp, color = Text)
    val Item = TextStyle(fontFamily = Mono, fontSize = 20.sp, color = Text)
    val Small = TextStyle(fontFamily = Mono, fontSize = 14.sp, color = Secondary)
    val Alert = TextStyle(fontFamily = Mono, fontSize = 22.sp, color = Accent)
    val Detail = TextStyle(fontFamily = Mono, fontSize = 16.sp, color = Text)

    val MinTouch = 48.dp
}

/** One text row, full width, at least 48 dp tall. Tap and long-press are optional. */
@Composable
fun TuiItem(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Tui.Item,
    maxLines: Int = 1,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val clickable = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(onLongClick = onLongClick) { onClick?.invoke() }
    } else {
        Modifier
    }
    Box(
        modifier.fillMaxWidth().heightIn(min = Tui.MinTouch).then(clickable),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(text, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}
