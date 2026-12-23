package de.lunara.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.FactRows
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.theme.LunaraType

internal const val SOURCE_URL = "https://github.com/eliasbruno124-dev/Lunara"

/** @param onOpen gets the address of a page that opens in the browser. */
@Composable
internal fun AboutPage(
    appVersion: String,
    /** Null without a server. */
    serverVersion: String?,
    donationUrl: String?,
    onOpen: (String) -> Unit,
    onLicenses: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var supporting by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_about), onBack, modifier.testTag("about")) {
        Text(stringResource(R.string.about_lunara))
        Muted(stringResource(R.string.medical_limits))
        FactRows(
            listOfNotNull(
                stringResource(R.string.version_android) to appVersion,
                serverVersion?.let { stringResource(R.string.version_server) to it },
            ),
        )
        Block(title = null, text = null) {
            Column {
                TextLink(stringResource(R.string.source_code), { onOpen(SOURCE_URL) })
                TextLink(stringResource(R.string.licenses), onLicenses)
                if (donationUrl != null) TextLink(stringResource(R.string.support_link), { supporting = true })
            }
        }
    }
    if (supporting && donationUrl != null) {
        SupportDialog(donationUrl, onOpen = { supporting = false; onOpen(donationUrl) }, onDismiss = { supporting = false })
    }
}

/** Says where the link leads before anything leaves Lunara. */
@Composable
private fun SupportDialog(url: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    LunaraDialog(stringResource(R.string.support_title), onDismiss) {
        Text(stringResource(R.string.support_in_browser))
        Muted(url, style = LunaraType.small)
        Actions {
            LunaraButton(stringResource(R.string.support_open), onOpen, kind = ButtonKind.PRIMARY)
            LunaraButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.QUIET)
        }
    }
}
