package de.lunara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType

@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
    enabled: Boolean = true,
) {
    val colors = LunaraTheme.colors
    Row(
        modifier
            .bleed(8.dp)
            .fillMaxWidth()
            .clip(ControlShape)
            .toggleable(checked, enabled, Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.weight(1f).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = if (enabled) colors.ink else colors.inkFaint)
            help?.let { Muted(it, style = LunaraType.small) }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onInk,
                checkedTrackColor = colors.ink,
                checkedBorderColor = colors.ink,
                uncheckedThumbColor = colors.inkSoft,
                uncheckedTrackColor = colors.well,
                uncheckedBorderColor = colors.edge,
                disabledCheckedThumbColor = colors.paper,
                disabledCheckedTrackColor = colors.edge,
                disabledCheckedBorderColor = colors.edge,
                disabledUncheckedThumbColor = colors.edge,
                disabledUncheckedTrackColor = colors.well,
                disabledUncheckedBorderColor = colors.line,
            ),
        )
    }
}

/** Two or three choices next to each other. */
@Composable
fun <T> Choice(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LunaraTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        if (hasLargeText()) {
            RadioOptions(options, selected, onSelect, enabled = enabled)
        } else {
            Row(
                Modifier
                    .height(IntrinsicSize.Min)
                    .border(1.dp, if (enabled) colors.edge else colors.line, ControlShape)
                    .clip(ControlShape)
                    .selectableGroup(),
            ) {
                options.forEachIndexed { index, (option, text) ->
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(if (enabled) colors.edge else colors.line))
                    val chosen = option == selected
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .background(if (chosen && enabled) colors.ink else Color.Transparent)
                            .selectable(chosen, enabled, Role.RadioButton) { onSelect(option) }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text,
                            color = if (!enabled) colors.inkFaint else if (chosen) colors.onInk else colors.ink,
                            style = if (chosen) LunaraType.strong else LunaraType.body,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> RadioOptions(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LunaraTheme.colors
    Column(modifier.bleed(8.dp).selectableGroup()) {
        options.forEach { (option, text) ->
            val chosen = option == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(ControlShape)
                    .selectable(chosen, enabled, Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioMark(chosen, if (enabled) colors.ink else colors.inkFaint)
                Text(text, color = if (enabled) colors.ink else colors.inkFaint)
            }
        }
    }
}

@Composable
private fun RadioMark(chosen: Boolean, color: Color) {
    Box(
        Modifier.size(20.dp).border(if (chosen) 2.dp else 1.dp, if (chosen) color else LunaraTheme.colors.edge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) Box(Modifier.size(10.dp).background(color, CircleShape))
    }
}

/** For more than three choices. Opens the list in a dialog. */
@Composable
fun <T> SelectField(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
    enabled: Boolean = true,
) {
    val colors = LunaraTheme.colors
    var open by rememberSaveable { mutableStateOf(false) }
    val text = options.firstOrNull { it.first == selected }?.second.orEmpty()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, role = Role.DropdownList) { open = true }
                .semantics(mergeDescendants = true) { stateDescription = text },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FieldLabel(label)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(if (enabled) colors.raised else colors.well, ControlShape)
                    .border(1.dp, if (enabled) colors.edge else colors.line, ControlShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, Modifier.weight(1f), color = if (enabled) colors.ink else colors.inkFaint)
                LineIcon(LunaraIcons.Down, size = 20.dp, tint = colors.inkSoft)
            }
        }
        help?.let { Muted(it, style = LunaraType.small) }
    }
    if (open) {
        LunaraDialog(title = label, onDismiss = { open = false }) {
            RadioOptions(options, selected, onSelect = {
                open = false
                onSelect(it)
            })
        }
    }
}

/** A sentence that has to be confirmed before something goes on. */
@Composable
fun CheckRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = LunaraTheme.colors
    Row(
        modifier
            .bleed(8.dp)
            .fillMaxWidth()
            .clip(ControlShape)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(4.dp)
        Box(
            Modifier
                .size(22.dp)
                .background(if (checked) colors.ink else colors.raised, shape)
                .border(1.dp, if (checked) colors.ink else colors.edge, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) LineIcon(LunaraIcons.Check, size = 18.dp, tint = colors.onInk)
        }
        Text(text)
    }
}
