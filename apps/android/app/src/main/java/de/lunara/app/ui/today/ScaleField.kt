package de.lunara.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.FieldLabel
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.hasLargeText
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import de.lunara.app.ui.theme.LunaraType.tabular
import kotlin.math.roundToInt

private const val HIGHEST = 10

/**
 * A number from 0 to 10, or none at all. Nothing is preselected, because a slider
 * that starts in the middle would record an answer nobody gave.
 */
@Composable
internal fun ScaleField(
    label: String,
    value: Int?,
    onValueChange: (Int?) -> Unit,
    lowest: String,
    highest: String,
    modifier: Modifier = Modifier,
) {
    val colors = LunaraTheme.colors
    val state = if (value == null) stringResource(R.string.scale_empty) else stringResource(R.string.out_of_ten, value)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            FieldLabel(label, Modifier.weight(1f).alignByBaseline())
            if (value != null) {
                TextLink(stringResource(R.string.remove_value), { onValueChange(null) }, Modifier.alignByBaseline().tighten(12.dp))
            }
        }
        val rows = if (hasLargeText()) listOf(0..5, 6..HIGHEST) else listOf(0..HIGHEST)
        Column(
            Modifier
                .clearAndSetSemantics {
                    contentDescription = label
                    stateDescription = state
                    progressBarRangeInfo = ProgressBarRangeInfo((value ?: 0).toFloat(), 0f..HIGHEST.toFloat(), HIGHEST - 1)
                    setProgress { target ->
                        val chosen = target.roundToInt().coerceIn(0, HIGHEST)
                        (chosen != value).also { if (it) onValueChange(chosen) }
                    }
                }
                .clip(ControlShape)
                .border(1.dp, colors.edge, ControlShape),
        ) {
            rows.forEachIndexed { line, numbers ->
                if (line > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.edge))
                Row(Modifier.height(IntrinsicSize.Min)) {
                    numbers.forEach { number ->
                        if (number != numbers.first) Box(Modifier.width(1.dp).fillMaxHeight().background(colors.line))
                        val chosen = number == value
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .background(if (chosen) colors.ink else Color.Transparent)
                                .clickable { onValueChange(number) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                number.toString(),
                                color = if (chosen) colors.onInk else colors.ink,
                                style = (if (chosen) LunaraType.strong else LunaraType.body).tabular(),
                            )
                        }
                    }
                    // Keeps the numbers of the second line below those of the first.
                    repeat(rows.first().count() - numbers.count()) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Muted("0: $lowest", Modifier.weight(1f), style = LunaraType.small)
            Text(
                "$HIGHEST: $highest",
                Modifier.weight(1f),
                color = colors.inkSoft,
                textAlign = TextAlign.End,
                style = LunaraType.small,
            )
        }
    }
}
