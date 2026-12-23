package de.lunara.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

private val BlockSpacing = 20.dp

/** A page that was opened from another one, with the way back above its name. */
@Composable
internal fun SubPage(
    title: String,
    back: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Page(modifier) {
        BackLink(back, onBack)
        Text(title, Modifier.padding(top = 12.dp).semantics { heading() }, style = LunaraType.value)
        subtitle?.let { Muted(it, Modifier.padding(top = 2.dp)) }
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(BlockSpacing), content = content)
    }
}

/** Reads like a link and says where it leads. */
@Composable
internal fun BackLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .offset(x = (-6).dp)
            .tighten(12.dp)
            .clip(ControlShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("back")
            .heightIn(min = 48.dp)
            .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(LunaraIcons.Back, size = 20.dp)
        UnderlinedText(text, style = LunaraType.label)
    }
}

/** A part of a page below a line, with its name and what it does. */
@Composable
internal fun Block(title: String?, text: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 8.dp)) {
        Rule()
        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(BlockSpacing)) {
            if (title != null || text != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    title?.let { SubHeading(it) }
                    text?.let { Muted(it) }
                }
            }
            content()
        }
    }
}

@Composable
internal fun SubHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = LunaraType.valueSmall)
}

/** Two ways to the same goal, for example signing in with the provider or with a password. */
@Composable
internal fun Alternative(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Rule(Modifier.weight(1f))
        Muted(text, style = LunaraType.small)
        Rule(Modifier.weight(1f))
    }
}

/** One entry of a list that leads to another page. */
@Composable
internal fun LinkRow(title: String, summary: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .bleed(8.dp)
            .fillMaxWidth()
            .clip(ControlShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = LunaraType.strong)
            Muted(summary, style = LunaraType.small)
        }
        LineIcon(LunaraIcons.Forward, size = 20.dp, tint = LunaraTheme.colors.inkFaint)
    }
}
