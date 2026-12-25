package de.lunara.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.LinkRow
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.components.Rule
import de.lunara.app.ui.components.SubHeading
import de.lunara.app.ui.components.SubPage
import de.lunara.app.ui.components.SwitchRow
import de.lunara.app.ui.components.Title

@Composable
internal fun SettingsList(sections: List<SettingsSection>, onOpen: (SettingsSection) -> Unit, modifier: Modifier = Modifier) {
    Page(modifier.testTag("settings-screen")) {
        Title(stringResource(R.string.settings))
        QuietPanel(topGap = 20.dp, spacing = 0.dp) {
            sections.forEachIndexed { index, section ->
                if (index > 0) Rule()
                LinkRow(
                    title = stringResource(section.title),
                    summary = stringResource(section.summary),
                    onClick = { onOpen(section) },
                    modifier = Modifier.testTag("settings-section-${section.name.lowercase()}"),
                )
            }
        }
    }
}

/** One page of settings. Every one of them leads back to the list. */
@Composable
internal fun SettingsPage(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    SubPage(title, stringResource(R.string.settings), onBack, modifier, content = content)
}

internal class SwitchItem(
    val label: String,
    val checked: Boolean,
    val help: String? = null,
    val enabled: Boolean = true,
    val tag: String = "",
    val onChange: (Boolean) -> Unit,
)

/** Switches that belong together, with a line between them. */
@Composable
internal fun Switches(items: List<SwitchItem>, modifier: Modifier = Modifier, title: String? = null, text: String? = null) {
    Column(modifier.fillMaxWidth()) {
        title?.let { SubHeading(it, Modifier.padding(top = 16.dp, bottom = 6.dp)) }
        text?.let { Muted(it, Modifier.padding(bottom = 6.dp)) }
        items.forEachIndexed { index, item ->
            if (index > 0) Rule()
            SwitchRow(item.label, item.checked, item.onChange, Modifier.testTag(item.tag), item.help, item.enabled)
        }
    }
}

/** Stands in for settings that are not there yet, or could not be loaded. */
@Composable
internal fun NotLoaded(failed: Boolean, onRetry: () -> Unit) {
    if (failed) {
        ErrorText(stringResource(R.string.settings_not_loaded))
        LunaraButton(stringResource(R.string.try_again), onRetry)
    } else {
        Muted(stringResource(R.string.loading))
    }
}
