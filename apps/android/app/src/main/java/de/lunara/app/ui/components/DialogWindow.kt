package de.lunara.app.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import de.lunara.app.ui.theme.LunaraTheme

private val WideScreen = 600.dp

/**
 * The window of a dialog. It covers the screen, so that a sheet can sit at the
 * bottom edge and move up with the keyboard.
 */
@Composable
internal fun DialogWindow(
    onDismiss: () -> Unit,
    /** Whether a tap beside the content closes it. If not, the tap only puts the keyboard away. */
    closesOutside: Boolean,
    /** Learns whether it is a sheet, and what keeps its content clear of the system bar. */
    content: @Composable (sheet: Boolean, safeArea: Modifier) -> Unit,
) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val focus = LocalFocusManager.current
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(onDismiss, closesOutside) { detectTapGestures { if (closesOutside) onDismiss() else focus.clearFocus() } }
                .statusBarsPadding()
                .imePadding(),
        ) {
            val sheet = maxWidth < WideScreen
            NavigationButtons(dark = sheet && LunaraTheme.colors.raised.luminance() > 0.5f)
            Box(
                Modifier
                    .align(if (sheet) Alignment.BottomCenter else Alignment.Center)
                    .then(if (sheet) Modifier.padding(top = 24.dp) else Modifier.navigationBarsPadding().padding(24.dp)),
            ) { content(sheet, if (sheet) Modifier.navigationBarsPadding() else Modifier) }
        }
    }
}

/** The buttons of the system lie on the sheet. In the window of a dialog they are white unless told otherwise. */
@Composable
private fun NavigationButtons(dark: Boolean) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = dark }
}
