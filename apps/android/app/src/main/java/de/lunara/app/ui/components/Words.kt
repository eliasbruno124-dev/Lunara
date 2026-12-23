package de.lunara.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

/** Where people enlarge text this much, a headline of the usual size would fill the screen. */
private const val TITLE_LIMIT = 1.5f

/** The one headline of a screen. */
@Composable
fun Title(text: String, modifier: Modifier = Modifier) {
    val style = if (LocalDensity.current.fontScale < TITLE_LIMIT) LunaraType.title else LunaraType.value
    BoxWithConstraints(modifier) {
        Text(text, Modifier.semantics { heading() }, style = fitting(text.split(' '), style, maxWidth))
    }
}

/** The style in the size the device asks for, or smaller if the longest of the words would not fit. */
@Composable
internal fun fitting(words: List<String>, style: TextStyle, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val widest = words.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
    val factor = with(LocalDensity.current) { room.toPx() } / widest
    return if (factor >= 1f) style else style.copy(fontSize = style.fontSize * factor, lineHeight = style.lineHeight * factor)
}

/** Names the section below it. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, heading: Boolean = true) {
    Text(
        text,
        if (heading) modifier.semantics { heading() } else modifier,
        color = LunaraTheme.colors.inkSoft,
        style = LunaraType.label,
    )
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, style: TextStyle = LunaraType.body) {
    Text(text, modifier, color = LunaraTheme.colors.inkSoft, style = style)
}

/** Underlined like a link on the web: a thin line that keeps clear of the letters. */
@Composable
internal fun UnderlinedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LunaraType.body,
    color: Color = LunaraTheme.colors.ink,
    lineColor: Color = LunaraTheme.colors.inkFaint,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        modifier.drawBehind {
            val lines = layout ?: return@drawBehind
            repeat(lines.lineCount) { line ->
                val y = lines.firstBaseline + lines.getLineTop(line) - lines.getLineTop(0) + 3.5.sp.toPx()
                drawLine(lineColor, Offset(lines.getLineLeft(line), y), Offset(lines.getLineRight(line), y), 1.dp.toPx())
            }
        },
        color = color,
        style = style,
        onTextLayout = { layout = it },
    )
}

/** Read out as soon as it appears, for news that nobody is looking for. */
internal fun Modifier.announced(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/** A link inside running text or next to a heading. */
@Composable
fun TextLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: TextStyle = LunaraType.body,
) {
    val colors = LunaraTheme.colors
    UnderlinedText(
        text,
        modifier
            .bleed(8.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        style = style,
        color = if (enabled) colors.ink else colors.inkFaint,
        lineColor = if (enabled) colors.inkFaint else Color.Transparent,
    )
}
