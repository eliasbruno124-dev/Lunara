package de.lunara.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

enum class ButtonKind {
    /** The one thing to do here. At most one per section. */
    PRIMARY,
    SECONDARY,

    /** Reads like a link and needs no frame. */
    QUIET,
    DANGER,
    QUIET_DANGER,
}

@Composable
fun LunaraButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.SECONDARY,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    /** The server is still working on the last press. The button waits and shows it. */
    busy: Boolean = false,
) {
    val colors = LunaraTheme.colors
    if (kind == ButtonKind.QUIET || kind == ButtonKind.QUIET_DANGER) {
        QuietButton(text, onClick, modifier, enabled && !busy, if (kind == ButtonKind.QUIET) colors.ink else colors.alert)
        return
    }
    val waiting = stringResource(R.string.loading)
    val content = when {
        !enabled -> colors.inkFaint
        kind == ButtonKind.PRIMARY -> colors.onInk
        kind == ButtonKind.DANGER -> colors.alert
        else -> colors.ink
    }
    val fill = when {
        !enabled -> colors.well
        kind == ButtonKind.PRIMARY -> colors.ink
        else -> Color.Transparent
    }
    val edge = when {
        !enabled -> colors.line
        kind == ButtonKind.PRIMARY -> colors.ink
        kind == ButtonKind.DANGER -> colors.alert
        else -> colors.edge
    }
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(ControlShape)
            .background(fill)
            .border(BorderStroke(1.dp, edge), ControlShape)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .semantics { if (busy) stateDescription = waiting }
            .padding(horizontal = 20.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = content, strokeWidth = 2.dp)
            else icon?.let { LineIcon(it, size = 20.dp) }
            Text(text, style = LunaraType.strong, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, color: Color) {
    val colors = LunaraTheme.colors
    Row(
        modifier
            .bleed(8.dp)
            .heightIn(min = 48.dp)
            .clip(ControlShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnderlinedText(
            text,
            style = LunaraType.label,
            color = if (enabled) color else colors.inkFaint,
            lineColor = if (enabled) colors.inkFaint else Color.Transparent,
        )
    }
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = LunaraTheme.colors
    Row(
        modifier
            .size(48.dp)
            .clip(ControlShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(icon, tint = if (enabled) colors.ink else colors.edge)
    }
}

/** Buttons next to each other that wrap when the text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Actions(
    modifier: Modifier = Modifier,
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(20.dp),
    content: @Composable () -> Unit,
) {
    FlowRow(modifier, horizontalArrangement = arrangement, verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}
