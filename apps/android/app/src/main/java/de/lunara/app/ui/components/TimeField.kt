package de.lunara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import de.lunara.app.ui.theme.LunaraType.tabular
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val ClockTime = DateTimeFormatter.ofPattern("HH:mm")

/** A time of day. Opens a dialog to change it. */
@Composable
internal fun TimeField(
    label: String,
    time: LocalTime,
    onChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
) {
    val colors = LunaraTheme.colors
    val text = time.format(ClockTime)
    var open by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            modifier.clickable(role = Role.Button) { open = true }.semantics(mergeDescendants = true) { stateDescription = text },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FieldLabel(label)
            Box(
                Modifier
                    .clip(ControlShape)
                    .background(colors.raised)
                    .border(1.dp, colors.edge, ControlShape)
                    .widthIn(min = 96.dp)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) { Text(text, style = LunaraType.body.tabular()) }
        }
        help?.let { Muted(it, style = LunaraType.small) }
    }
    if (open) {
        LunaraDialog(label, onDismiss = { open = false }) {
            TimeForm(time, onSave = { open = false; onChange(it) }, onDismiss = { open = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeForm(time: LocalTime, onSave: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val colors = LunaraTheme.colors
    val picker = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    TimeInput(
        picker,
        colors = TimePickerDefaults.colors(
            timeSelectorSelectedContainerColor = colors.paper,
            timeSelectorUnselectedContainerColor = colors.well,
            timeSelectorSelectedContentColor = colors.ink,
            timeSelectorUnselectedContentColor = colors.ink,
        ),
    )
    Actions {
        LunaraButton(stringResource(R.string.time_apply), { onSave(LocalTime.of(picker.hour, picker.minute)) }, kind = ButtonKind.PRIMARY)
        LunaraButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.QUIET)
    }
}
