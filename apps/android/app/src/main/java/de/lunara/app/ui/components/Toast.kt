package de.lunara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

/** One line that says what just happened, with a way back where there is one. */
@Composable
fun Toasts(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier.padding(Gutter)) { data ->
        Toast(data.visuals.message, data.visuals.actionLabel, data::performAction)
    }
}

@Composable
internal fun Toast(message: String, action: String?, onAction: () -> Unit) {
    val box = Modifier
        .testTag("toast")
        .widthIn(max = 544.dp)
        .heightIn(min = 48.dp)
        .background(LunaraTheme.colors.ink, ControlShape)
        .padding(horizontal = 18.dp)
    if (hasLargeText()) {
        Column(box) {
            ToastText(message)
            action?.let { ToastAction(it, onAction, Modifier.padding(bottom = 6.dp)) }
        }
    } else {
        Row(box, Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            ToastText(message, Modifier.weight(1f, fill = false))
            action?.let { ToastAction(it, onAction) }
        }
    }
}

@Composable
private fun ToastText(message: String, modifier: Modifier = Modifier) {
    Text(message, modifier.padding(vertical = 12.dp), color = LunaraTheme.colors.onInk)
}

@Composable
private fun ToastAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = LunaraTheme.colors.onInk
    UnderlinedText(
        text,
        modifier.bleed(12.dp).clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        style = LunaraType.strong,
        color = color,
        lineColor = color.copy(alpha = 0.6f),
    )
}
