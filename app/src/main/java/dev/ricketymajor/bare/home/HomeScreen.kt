package dev.ricketymajor.bare.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem

/** A row above the input. `dim` = small grey informational text that may wrap. */
data class Line(
    val text: String,
    val dim: Boolean = false,
    val onLongClick: (() -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
)

/** Design F2 (2026-11-08): `AVISOS  [ver apps]` / `3 avisos  [ver avisos]`; the whole 48 dp row switches screens. */
@Composable
fun SwitchRow(text: String, style: TextStyle, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Tui.MinTouch).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text, Modifier.weight(1f), style = style)
        BasicText(action, style = Tui.Item)
    }
}

/** SPEC 5.2–5.4: [top] block, free space (or scrolling [middle]), result lines, [bottom], then the input above the keyboard. */
@Composable
fun HomeScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onEnter: () -> Unit,
    lines: List<Line>,
    footer: String?,
    focus: FocusRequester,
    middle: (@Composable ColumnScope.() -> Unit)? = null,
    bottom: @Composable () -> Unit = {},
    top: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Tui.Background)
            .safeDrawingPadding() // system bars + cutout + IME: edge-to-edge is mandatory at targetSdk 37
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        if (middle != null) {
            top()
            // Alerts take the free space and scroll; the shortcut row and the input stay put.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { middle() }
        } else {
            // Scrolls only when it doesn't fit (7 pinned + grupos + music ≈ 898 of 876 dp, or the keyboard): the input never gets squeezed.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { top() }
        }
        lines.forEach { line ->
            TuiItem(
                line.text,
                style = if (line.dim) Tui.Small else Tui.Item,
                maxLines = if (line.dim) Int.MAX_VALUE else 1,
                onLongClick = line.onLongClick,
                onClick = line.onClick,
            )
        }
        footer?.let { BasicText(it, Modifier.padding(vertical = 8.dp), style = Tui.Small) }
        bottom()
        Row(Modifier.heightIn(min = Tui.MinTouch), verticalAlignment = Alignment.CenterVertically) {
            BasicText("> ", style = Tui.Item)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = Tui.Item,
                singleLine = true,
                cursorBrush = SolidColor(Tui.Text),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onEnter() }),
            )
        }
    }
}
