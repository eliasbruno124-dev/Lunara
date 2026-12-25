package de.lunara.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme

internal val Gutter = 20.dp

/** Wider lines are hard to read, so tablets keep the measure of a large phone. */
internal val PageWidth = 640.dp

/** From this text size on, what usually stands side by side is stacked. */
private const val LARGE_TEXT = 1.3f

@Composable
internal fun hasLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT

/** A scrolling screen with the margins of the app. */
@Composable
fun Page(
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            // The margins are part of what scrolls. Touch areas reach into them, and tests that
            // scroll to such a button would otherwise never arrive.
            Column(
                Modifier
                    .padding(start = Gutter, top = 24.dp, end = Gutter, bottom = 40.dp)
                    .widthIn(max = PageWidth)
                    .fillMaxWidth(),
                content = content,
            )
        }
    }
}

/** Ordinary sections are separated by a quiet line; a focal panel may be raised. */
@Composable
fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LunaraTheme.colors.line))
}

@Composable
fun Section(
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(top = 28.dp)) {
        Rule()
        Column(
            Modifier.fillMaxWidth().padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** A single quiet focal surface, with no elevation or decorative graphics. */
@Composable
internal fun QuietPanel(
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    topGap: Dp = 24.dp,
    inset: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LunaraTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().padding(top = topGap)
            .background(colors.raised, shape).border(1.dp, colors.line, shape).padding(inset),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** The name of a section with one action at the end of the line, or below where the line is too short for both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionHead(label: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Label(label, Modifier.padding(end = 16.dp).alignByBaseline())
        TextLink(action, onAction, Modifier.alignByBaseline().tighten(12.dp), enabled)
    }
}

/** A remark that belongs to the page, not a warning. */
@Composable
fun Notice(modifier: Modifier = Modifier, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(LunaraTheme.colors.well, ControlShape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/**
 * Lets the touch area reach past both sides without moving the text. Rows and links stay
 * aligned with the text above and below them.
 */
internal fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout((placeable.width - 2 * extra).coerceAtLeast(0), placeable.height) { placeable.place(-extra, 0) }
}

/** Lets the touch area reach above and below without spreading the lines around it. */
internal fun Modifier.tighten(vertical: Dp): Modifier = layout { measurable, constraints ->
    val extra = vertical.roundToPx()
    val placeable = measurable.measure(constraints.offset(vertical = 2 * extra))
    // An icon has no line of text that others could align with.
    val baselines = listOf(FirstBaseline, LastBaseline).filter { placeable[it] != AlignmentLine.Unspecified }
    layout(
        width = placeable.width,
        height = (placeable.height - 2 * extra).coerceAtLeast(0),
        alignmentLines = baselines.associateWith { placeable[it] - extra },
    ) { placeable.place(0, -extra) }
}
