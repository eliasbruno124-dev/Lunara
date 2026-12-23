package de.lunara.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.repository.CycleSettings
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.FieldLabel
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.SelectField
import de.lunara.app.ui.cycle.LifePhase
import de.lunara.app.ui.theme.LunaraType

@Immutable
data class CycleSettingsState(
    val settings: Remote<CycleSettings>,
    /** False while the server that keeps these settings cannot be reached. */
    val reachable: Boolean = true,
)

@Composable
internal fun CycleSettingsPage(
    state: CycleSettingsState,
    onChange: (change: (CycleSettings) -> CycleSettings) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(stringResource(R.string.settings_cycle), onBack, modifier.testTag("cycle-settings")) {
        val settings = state.settings.value
        if (settings == null) {
            NotLoaded(state.settings.failed, onReload)
            return@SettingsPage
        }
        val enabled = state.reachable
        Muted(stringResource(R.string.cycle_settings_help))
        SelectField(
            label = stringResource(R.string.life_phase),
            options = LifePhase.entries.map { it to stringResource(it.text) },
            selected = LifePhase.of(settings.specialMode),
            onSelect = { phase -> phase?.let { onChange { settings -> settings.copy(specialMode = it.name) } } },
            modifier = Modifier.testTag("life-phase"),
            help = stringResource(if (settings.specialMode == CycleSettings.NO_SPECIAL_MODE) R.string.life_phase_help else R.string.life_phase_active),
            enabled = enabled,
        )
        LengthSetting(
            label = stringResource(R.string.typical_cycle),
            help = stringResource(R.string.typical_cycle_help),
            range = CycleSettings.CYCLE_LENGTHS,
            stored = settings.typicalCycleLength,
            enabled = enabled,
            onSave = { days -> onChange { it.copy(typicalCycleLength = days) } },
            modifier = Modifier.testTag("typical-cycle"),
        )
        LengthSetting(
            label = stringResource(R.string.typical_bleeding),
            help = stringResource(R.string.typical_bleeding_help),
            range = CycleSettings.PERIOD_LENGTHS,
            stored = settings.typicalPeriodLength,
            enabled = enabled,
            onSave = { days -> onChange { it.copy(typicalPeriodLength = days) } },
            modifier = Modifier.testTag("typical-period"),
        )
        Switches(
            listOf(
                SwitchItem(
                    label = stringResource(R.string.show_forecast),
                    checked = !settings.predictionPaused,
                    help = stringResource(R.string.show_forecast_help),
                    enabled = enabled,
                    tag = "forecast-enabled",
                ) { shown -> onChange { it.copy(predictionPaused = !shown) } },
                SwitchItem(
                    label = stringResource(R.string.show_fertility),
                    checked = settings.fertilityEstimated,
                    help = stringResource(R.string.show_fertility_help),
                    enabled = enabled,
                    tag = "fertility-enabled",
                ) { estimated -> onChange { it.copy(fertilityEstimated = estimated) } },
            ),
        )
        if (!state.reachable) Muted(stringResource(R.string.settings_need_connection))
    }
}

/** A number of days that may stay empty. Saved on its own, so a slip never affects other settings. */
@Composable
private fun LengthSetting(
    label: String,
    help: String,
    range: IntRange,
    stored: Int?,
    enabled: Boolean,
    onSave: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val known = stored?.toString().orEmpty()
    var text by rememberSaveable(known) { mutableStateOf(known) }
    val days = text.toIntOrNull()
    val valid = text.isEmpty() || days in range
    val save = { if (valid && text != known) onSave(days) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LunaraTextField(
                label = label,
                value = text,
                onValueChange = { entered -> text = entered.filter(Char::isDigit).take(2) },
                modifier = Modifier.width(132.dp),
                showLabel = false,
                enabled = enabled,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            if (text != known) LunaraButton(stringResource(R.string.save), save, enabled = enabled && valid)
        }
        if (valid) Muted(help, style = LunaraType.small) else ErrorText(stringResource(R.string.days_between, range.first, range.last))
    }
}
