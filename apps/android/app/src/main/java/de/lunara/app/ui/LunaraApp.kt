package de.lunara.app.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.lunara.app.R
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.Gutter
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.announced
import de.lunara.app.ui.components.pageInsets
import de.lunara.app.ui.main.MainRoute
import de.lunara.app.ui.onboarding.OnboardingRoute
import de.lunara.app.ui.theme.LunaraTheme

@Composable
fun LunaraApp(root: RootViewModel) {
    val stored by root.preferences.collectAsStateWithLifecycle()
    val erasure by root.erasure.collectAsStateWithLifecycle()
    // The splash screen stays until the preferences are read.
    val preferences = stored ?: return
    val dark = if (preferences.useSystemTheme) isSystemInDarkTheme() else preferences.darkMode

    SystemBars(dark)
    LunaraTheme(dark) {
        Surface(Modifier.fillMaxSize()) {
            when {
                erasure == Erasure.RUNNING -> Erasing()
                preferences.session == null -> OnboardingRoute()
                else -> MainRoute(preferences, root::eraseDevice)
            }
        }
        if (erasure == Erasure.FAILED) {
            ConfirmDialog(
                title = stringResource(R.string.erase_device_title),
                text = stringResource(R.string.erase_failed),
                confirm = stringResource(R.string.try_again),
                onConfirm = root::eraseDevice,
                onDismiss = root::acceptFailure,
            )
        }
    }
}

/** Signing out also tells the server, which can take a few seconds. */
@Composable
private fun Erasing() = Box(Modifier.pageInsets().padding(Gutter), contentAlignment = Alignment.Center) {
    Muted(stringResource(R.string.erasing), Modifier.announced())
}

/** The app draws behind the system bars, so their icons have to stand out from its own colors. */
@Composable
private fun SystemBars(dark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(activity, dark) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
        )
    }
}

/** Behind the three buttons, where a phone still has them. The values are those of the platform. */
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
