package de.lunara.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.lunara.app.R
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

private const val MARK_VIEWPORT = 340f
private val markArcs = PathParser()
    .parsePathString("M354 367A146 146 0 1 1 354 145M285 352A100 100 0 0 1 220 161")
    .toNodes()

/** The mark of the app, drawn heavier than the launcher icon so that it holds up at small sizes. */
@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val ink = LocalContentColor.current
    val dot = LunaraTheme.colors.period
    Canvas(modifier.size(size)) {
        val factor = this.size.minDimension / MARK_VIEWPORT
        scale(factor, pivot = Offset.Zero) {
            translate(left = -80f, top = -80f) {
                drawPath(PathParser().addPathNodes(markArcs).toPath(), ink, style = Stroke(width = 22f, cap = StrokeCap.Round))
                drawCircle(dot, radius = 24f, center = Offset(389f, 205f))
            }
        }
    }
}

@Composable
fun Brand(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandMark()
        Text(stringResource(R.string.app_name), style = LunaraType.strong.copy(fontSize = 17.sp))
    }
}
