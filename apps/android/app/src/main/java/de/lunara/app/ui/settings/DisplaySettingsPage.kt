package de.lunara.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.ui.components.Choice

enum class ColorScheme { SYSTEM, LIGHT, DARK }

@Immutable
data class DisplaySettingsState(val german: Boolean, val colors: ColorScheme, val screenshotsBlocked: Boolean)

interface DisplaySettingsActions {
    fun useGerman(german: Boolean)
    fun useColors(colors: ColorScheme)
    fun blockScreenshots(blocked: Boolean)
}

@Composable
internal fun DisplaySettingsPage(state: DisplaySettingsState, actions: DisplaySettingsActions, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsPage(stringResource(R.string.settings_display), onBack, modifier.testTag("display-settings")) {
        // Languages are named in themselves, so that somebody who reads only one of them finds it.
        Choice(
            label = stringResource(R.string.language),
            options = listOf(true to "Deutsch", false to "English"),
            selected = state.german,
            onSelect = actions::useGerman,
        )
        Choice(
            label = stringResource(R.string.theme),
            options = listOf(
                ColorScheme.SYSTEM to stringResource(R.string.theme_system),
                ColorScheme.LIGHT to stringResource(R.string.theme_light),
                ColorScheme.DARK to stringResource(R.string.theme_dark),
            ),
            selected = state.colors,
            onSelect = actions::useColors,
        )
        Switches(
            listOf(
                SwitchItem(
                    label = stringResource(R.string.block_screenshots),
                    checked = state.screenshotsBlocked,
                    help = stringResource(R.string.block_screenshots_help),
                    tag = "block-screenshots",
                    onChange = actions::blockScreenshots,
                ),
            ),
        )
    }
}
