package de.lunara.app.ui

import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import de.lunara.app.ui.components.pageInsets
import de.lunara.app.ui.theme.LunaraTheme
import org.junit.Before
import org.junit.Rule

/** One screen on a device, without the rest of the app behind it. */
abstract class ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** The same window as in the app: below the system bars, and smaller while the keyboard is open. */
    @Before
    fun window() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.enableEdgeToEdge()
            activity.window.setSoftInputMode(SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    /** Clear of the system bars and the keyboard, like every page of the app. */
    protected fun show(dark: Boolean = false, textSize: Float = 1f, content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, textSize)) {
            LunaraTheme(dark) { Box(Modifier.fillMaxSize().background(LunaraTheme.colors.paper).pageInsets()) { content() } }
        }
    }

    protected fun text(@StringRes id: Int, vararg values: Any): String = compose.activity.getString(id, *values)

    protected fun counted(@PluralsRes id: Int, count: Int): String = compose.activity.resources.getQuantityString(id, count, count)
}
