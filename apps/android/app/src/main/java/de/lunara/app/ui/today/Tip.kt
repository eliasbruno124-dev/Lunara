package de.lunara.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.LineIcon
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.components.SectionHead
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.announced
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

@Immutable
data class Tip(
    val id: String,
    val title: String,
    val body: String,
    val action: String,
    /** Written by the other person, not taken from the catalog. */
    val personal: Boolean,
    val source: Source?,
    val rated: Boolean = false,
) {
    /** [link] is null for addresses this app does not open, see [tipSourceLink]. */
    @Immutable
    data class Source(val title: String, val link: String?)
}

interface TipActions {
    fun next()
    fun rate()
    fun reject()
}

@Composable
internal fun TipSection(
    tip: Tip,
    name: String,
    online: Boolean,
    busy: Boolean,
    actions: TipActions,
    /** Gets the address of the source, see [tipSourceLink]. */
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val possible = online && !busy
    QuietPanel(modifier.testTag("partner-action-card"), inset = 16.dp) {
        SectionHead(
            label = if (tip.personal) stringResource(R.string.tip_personal, name) else stringResource(R.string.tip_today),
            action = stringResource(R.string.tip_next),
            onAction = actions::next,
            enabled = possible,
        )
        Text(tip.title, style = LunaraType.valueSmall)
        Text(tip.body)
        Text(tip.action, style = LunaraType.strong)
        tip.source?.let { TipSource(it, onOpen) }
        Actions(Modifier.padding(top = 8.dp)) {
            if (tip.rated) {
                Row(
                    Modifier.heightIn(min = 48.dp).announced(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LineIcon(LunaraIcons.Check, size = 20.dp, tint = LunaraTheme.colors.inkSoft)
                    Muted(stringResource(R.string.tip_rated))
                }
            } else {
                LunaraButton(stringResource(R.string.tip_helpful), actions::rate, enabled = possible)
            }
            LunaraButton(stringResource(R.string.tip_reject), actions::reject, kind = ButtonKind.QUIET, enabled = possible)
        }
    }
}

@Composable
private fun TipSource(source: Tip.Source, onOpen: (String) -> Unit) {
    if (source.link == null) {
        Muted("${stringResource(R.string.tip_source)} ${source.title}", style = LunaraType.small)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Muted(stringResource(R.string.tip_source), Modifier.alignByBaseline(), LunaraType.small)
        TextLink(
            source.title,
            { onOpen(source.link) },
            Modifier.weight(1f, fill = false).alignByBaseline().tighten(12.dp).testTag("tip-source"),
            style = LunaraType.small,
        )
    }
}
