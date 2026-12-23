package de.lunara.app.ui.today

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.ui.components.FactRows

enum class FlowLevel(@param:StringRes val text: Int) {
    SPOTTING(R.string.flow_spotting),
    LIGHT(R.string.flow_light),
    MEDIUM(R.string.flow_medium),
    HEAVY(R.string.flow_heavy);

    companion object {
        fun of(value: String?): FlowLevel? = entries.firstOrNull { it.name == value }
    }
}

/** What somebody noted about a day. Everything is optional. */
@Immutable
data class DayLog(
    val flow: FlowLevel? = null,
    val pain: Int? = null,
    val mood: String? = null,
    val energy: Int? = null,
    val sleep: Int? = null,
    val symptoms: List<String> = emptyList(),
    val note: String? = null,
) {
    val isEmpty: Boolean get() = this == DayLog()

    /** Nothing happens if it is there already, in whichever language, or if the entry is full. */
    fun withSymptom(text: String): DayLog {
        val added = text.trim()
        val known = Symptom.of(added)
        val present = symptoms.any { it.equals(added, ignoreCase = true) || known != null && Symptom.of(it) == known }
        return if (added.isEmpty() || present || symptoms.size >= MOST_SYMPTOMS) this else copy(symptoms = symptoms + added)
    }
}

/** The limit of the server. */
private const val MOST_SYMPTOMS = 30

/** The parts of a [DayLog] in the order they are shown. Each can be shared on its own. */
enum class LogField(@param:StringRes val text: Int) {
    FLOW(R.string.log_flow),
    PAIN(R.string.log_pain),
    MOOD(R.string.log_mood),
    ENERGY(R.string.log_energy),
    SLEEP(R.string.log_sleep),
    SYMPTOMS(R.string.log_symptoms),
    NOTE(R.string.log_note),
}

/** The symptoms every Lunara app offers to choose from, see `apps/web/src/i18n/symptoms.ts`. */
enum class Symptom(private val german: String, private val english: String) {
    CRAMPS("Krämpfe", "Cramps"),
    HEADACHE("Kopfschmerzen", "Headache"),
    BACK_PAIN("Rückenschmerzen", "Back pain"),
    FATIGUE("Müdigkeit", "Fatigue"),
    CRAVINGS("Heißhunger", "Cravings"),
    NAUSEA("Übelkeit", "Nausea"),
    BREAST_TENDERNESS("Empfindliche Brust", "Breast tenderness"),
    SKIN_CHANGES("Unreine Haut", "Skin changes"),
    IRRITABILITY("Reizbarkeit", "Irritability"),
    STRESS("Stress", "Stress"),
    GOOD_MOOD("Gute Stimmung", "Good mood"),
    HIGH_ENERGY("Hohe Energie", "High energy");

    fun text(inGerman: Boolean): String = if (inGerman) german else english

    companion object {
        /** Entries keep the language they were made in, so both are recognized. */
        fun of(entry: String): Symptom? = entry.trim().let { text ->
            entries.firstOrNull { symptom -> listOf(symptom.name, symptom.german, symptom.english).any { it.equals(text, ignoreCase = true) } }
        }

        /** Common symptoms in the language of the reader, everything else as it was written. */
        fun label(entry: String, inGerman: Boolean): String = of(entry)?.text(inGerman) ?: entry
    }
}

@Composable
internal fun appIsGerman(): Boolean = stringResource(R.string.language_tag).startsWith("de")

@Composable
private fun DayLog.valueOf(field: LogField): String? = when (field) {
    LogField.FLOW -> flow?.let { stringResource(it.text) }
    LogField.PAIN -> pain?.let { stringResource(R.string.out_of_ten, it) }
    LogField.MOOD -> mood
    LogField.ENERGY -> energy?.let { stringResource(R.string.out_of_ten, it) }
    LogField.SLEEP -> sleep?.let { stringResource(R.string.out_of_ten, it) }
    LogField.SYMPTOMS -> appIsGerman().let { german -> symptoms.joinToString(", ") { Symptom.label(it, german) } }
    LogField.NOTE -> note
}?.ifBlank { null }

/** Only what was filled in, each on its own line. */
@Composable
internal fun DayLogRows(log: DayLog, modifier: Modifier = Modifier) {
    FactRows(LogField.entries.mapNotNull { field -> log.valueOf(field)?.let { stringResource(field.text) to it } }, modifier)
}
