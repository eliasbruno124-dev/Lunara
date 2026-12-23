package de.lunara.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The line icons of the web app, `apps/web/src/ui/icon.tsx`. */
object LunaraIcons {
    val Today by icon("M20.5 12a8.5 8.5 0 1 1-17 0 8.5 8.5 0 0 1 17 0ZM12 7.5V12l3 2")
    val Calendar by icon("M4 8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2ZM4 10.5h16M8.5 3.5V6M15.5 3.5V6")
    val History by icon("M4 6.5h11M4 12h16M4 17.5h8")
    val Settings by icon("M4 8h7M17 8h3M4 16h3M13 16h7M17 8a3 3 0 1 1-6 0 3 3 0 0 1 6 0ZM13 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z")
    val Back by icon("M14.5 5.5 8 12l6.5 6.5")
    val Forward by icon("M9.5 5.5 16 12l-6.5 6.5")
    val Down by icon("M5.5 9.5 12 16l6.5-6.5")
    val Close by icon("M6 6l12 12M18 6 6 18")
    val Check by icon("M5 12.5l4.5 4.5L19 7.5")
    val Sync by icon("M19.5 12a7.5 7.5 0 0 1-13.4 4.6M4.5 12a7.5 7.5 0 0 1 13.4-4.6M18 3.5v4h-4M6 20.5v-4h4")
    val Waiting by icon("M12 4v11M7.5 8.5 12 4l4.5 4.5M5 19.5h14")
    val Warning by icon("M12 4.5 3.5 19h17ZM12 10v4M12 16.5h.01")
    val Offline by icon("m4 4 16 16M8.5 11.3a6.9 6.9 0 0 1 2.4-1M5 8a11.8 11.8 0 0 1 3-2M12.8 6.1A11.6 11.6 0 0 1 19 8M9.8 15a3.5 3.5 0 0 1 4.3-.1M12 18.5h.01")
    val Device by icon("M8 3.5h8a1.5 1.5 0 0 1 1.5 1.5v14a1.5 1.5 0 0 1-1.5 1.5H8A1.5 1.5 0 0 1 6.5 19V5A1.5 1.5 0 0 1 8 3.5ZM11 17.5h2")
    val Scan by icon("M4 8.5V5.5A1.5 1.5 0 0 1 5.5 4h3M15.5 4h3A1.5 1.5 0 0 1 20 5.5v3M20 15.5v3a1.5 1.5 0 0 1-1.5 1.5h-3M8.5 20h-3A1.5 1.5 0 0 1 4 18.5v-3M4 12h16")

    private fun icon(path: String) = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
    }
}

/** Decoration only. The control around it always carries the words. */
@Composable
fun LineIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) {
    Icon(icon, contentDescription = null, modifier.size(size), tint = tint)
}
