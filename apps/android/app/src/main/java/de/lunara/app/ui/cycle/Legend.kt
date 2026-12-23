package de.lunara.app.ui.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

/** Names the marks. Only what can appear in [days] is listed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(days: DayReader, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (days.hasRecorded) LegendEntry(DayMark.RECORDED, stringResource(R.string.legend_recorded))
        if (days.hasAssumed) LegendEntry(DayMark.ASSUMED, stringResource(R.string.legend_assumed))
        if (days.hasExpected) LegendEntry(DayMark.EXPECTED, stringResource(R.string.legend_expected))
        if (days.hasFertile) LegendEntry(DayMark.FERTILE, stringResource(R.string.legend_fertile))
    }
}

@Composable
private fun LegendEntry(mark: DayMark, text: String) {
    val colors = LunaraTheme.colors
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 20.dp, height = 14.dp)) { drawMark(mark, colors, Rect(Offset.Zero, size), 3.dp) }
        Muted(text, style = LunaraType.small)
    }
}
