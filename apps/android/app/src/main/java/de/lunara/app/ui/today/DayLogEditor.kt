package de.lunara.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Chips
import de.lunara.app.ui.components.FieldLabel
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate

/** The limits of the server. */
private const val LONGEST_MOOD = 64
private const val LONGEST_SYMPTOM = 80
private const val LONGEST_NOTE = 4_000

/** Who can read an entry of today, and which parts of it. */
@Immutable
data class LogReaders(val name: String, val fields: Set<LogField>)

/** The form for one day. Nothing is preselected and nothing is required. */
@Composable
internal fun DayLogEditor(
    date: LocalDate,
    log: DayLog,
    onChange: (DayLog) -> Unit,
    /** What stands in the field for other symptoms and has not been added yet. */
    symptom: String,
    onSymptom: (String) -> Unit,
    dates: DateText,
    modifier: Modifier = Modifier,
    /** Null when nobody is connected, or for a day that has passed: only today is ever shared. */
    readers: LogReaders? = null,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(stringResource(R.string.day_log), heading = false)
            Title(dates.day(date))
            Muted(readers?.let { sharedText(it) } ?: stringResource(R.string.day_log_help), Modifier.padding(top = 4.dp))
        }
        Column {
            FieldLabel(stringResource(LogField.FLOW.text), Modifier.padding(bottom = 6.dp))
            Chips(
                options = FlowLevel.entries.map { it to stringResource(it.text) },
                selected = listOfNotNull(log.flow),
                onToggle = { onChange(log.copy(flow = it.takeUnless { chosen -> chosen == log.flow })) },
                modifier = Modifier.testTag("log-flow"),
            )
        }
        ScaleField(
            label = stringResource(LogField.PAIN.text),
            value = log.pain,
            onValueChange = { onChange(log.copy(pain = it)) },
            lowest = stringResource(R.string.pain_lowest),
            highest = stringResource(R.string.pain_highest),
            modifier = Modifier.testTag("log-pain"),
        )
        Column {
            FieldLabel(stringResource(R.string.symptoms_title), Modifier.padding(bottom = 6.dp))
            Symptoms(log, onChange, symptom, onSymptom)
        }
        ScaleField(
            label = stringResource(LogField.ENERGY.text),
            value = log.energy,
            onValueChange = { onChange(log.copy(energy = it)) },
            lowest = stringResource(R.string.energy_lowest),
            highest = stringResource(R.string.energy_highest),
            modifier = Modifier.testTag("log-energy"),
        )
        ScaleField(
            label = stringResource(LogField.SLEEP.text),
            value = log.sleep,
            onValueChange = { onChange(log.copy(sleep = it)) },
            lowest = stringResource(R.string.sleep_lowest),
            highest = stringResource(R.string.sleep_highest),
            modifier = Modifier.testTag("log-sleep"),
        )
        LunaraTextField(
            label = stringResource(LogField.MOOD.text),
            value = log.mood.orEmpty(),
            onValueChange = { onChange(log.copy(mood = it.ifEmpty { null })) },
            modifier = Modifier.testTag("log-mood"),
            help = stringResource(R.string.mood_help),
            maxLength = LONGEST_MOOD,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        )
        LunaraTextField(
            label = stringResource(LogField.NOTE.text),
            value = log.note.orEmpty(),
            onValueChange = { onChange(log.copy(note = it.ifEmpty { null })) },
            modifier = Modifier.testTag("log-note"),
            maxLength = LONGEST_NOTE,
            minLines = 3,
            maxLines = 10,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
    }
}

@Composable
private fun sharedText(readers: LogReaders): String {
    if (readers.fields.isEmpty()) return stringResource(R.string.log_not_shared, readers.name)
    val fields = LogField.entries.filter { it in readers.fields }.map { stringResource(it.text) }
    return stringResource(R.string.log_shared, readers.name, fields.joinToString(", "))
}

@Composable
private fun Symptoms(log: DayLog, onChange: (DayLog) -> Unit, word: String, onWord: (String) -> Unit) {
    val german = appIsGerman()
    val known = log.symptoms.mapNotNull(Symptom::of)
    val own = log.symptoms.filter { Symptom.of(it) == null }
    val add = {
        onChange(log.withSymptom(word))
        onWord("")
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Chips(
            // Own words stay where they are and leave with a second tap, like the others.
            options = Symptom.entries.map { it.name to it.text(german) } + own.map { it to it },
            selected = known.map { it.name } + own,
            onToggle = { option ->
                val symptom = Symptom.entries.firstOrNull { it.name == option }
                onChange(
                    when (symptom) {
                        null -> log.copy(symptoms = log.symptoms - option)
                        in known -> log.copy(symptoms = log.symptoms.filter { Symptom.of(it) != symptom })
                        else -> log.withSymptom(symptom.text(german))
                    },
                )
            },
            modifier = Modifier.testTag("log-symptoms"),
        )
        LunaraTextField(
            label = stringResource(R.string.symptom_other),
            value = word,
            onValueChange = onWord,
            modifier = Modifier.testTag("log-symptom-other"),
            maxLength = LONGEST_SYMPTOM,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            trailing = if (word.isBlank()) null else ({
                TextLink(stringResource(R.string.add), add, Modifier.padding(horizontal = 12.dp))
            }),
        )
    }
}
