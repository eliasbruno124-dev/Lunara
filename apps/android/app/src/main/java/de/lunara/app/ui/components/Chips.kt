package de.lunara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

/** Words to tap, any number of them. A second tap takes one back. */
@Composable
fun <T> Chips(
    options: List<Pair<T, String>>,
    selected: Collection<T>,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    ChipFlow(modifier) {
        options.forEach { (option, text) ->
            val chosen = option in selected
            Chip(
                text,
                Modifier.toggleable(chosen, enabled, Role.Checkbox) { onToggle(option) },
                chosen = chosen,
                enabled = enabled,
            )
        }
    }
}

/** Texts that can be taken over with one tap and changed afterwards. */
@Composable
fun Suggestions(label: String, texts: List<String>, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    ChipFlow(modifier.semantics { contentDescription = label }) {
        texts.forEach { text -> Chip(text, Modifier.clickable(role = Role.Button) { onSelect(text) }, style = LunaraType.label) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(modifier: Modifier, content: @Composable () -> Unit) {
    // The touch area of a chip is taller than its frame, the rows only need the rest of the gap.
    FlowRow(modifier.tighten(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Chip(text: String, modifier: Modifier, chosen: Boolean = false, enabled: Boolean = true, style: TextStyle = LunaraType.body) {
    val colors = LunaraTheme.colors
    val frame = if (enabled) colors.ink else colors.edge
    Box(modifier.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .heightIn(min = 40.dp)
                .clip(ControlShape)
                .background(if (chosen) frame else colors.raised)
                .border(1.dp, if (chosen) frame else colors.edge, ControlShape)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, color = if (chosen) colors.onInk else if (enabled) colors.ink else colors.inkFaint, style = style)
        }
    }
}
