package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.PeriodEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class PeriodDates(val start: LocalDate, val end: LocalDate?)

/** What somebody noted about a day. What is null was left empty. */
data class DayEntry(
    val flowLevel: String? = null,
    val painLevel: Int? = null,
    val mood: String? = null,
    val energy: Int? = null,
    val sleepQuality: Int? = null,
    val symptoms: List<String> = emptyList(),
    val note: String? = null,
)

/**
 * What somebody changed in an entry they had in front of them. The same entry may have changed on
 * another device in the meantime, so only the difference between the two is applied.
 */
data class Edit<T>(val from: T, val to: T) {
    fun reversed(): Edit<T> = Edit(from = to, to = from)

    /** The new value of one part of the entry. A part that was not touched stays as it is [now]. */
    fun <P> applyTo(now: P, part: (T) -> P): P = if (part(from) == part(to)) now else part(to)
}

/** Where the entries of a person are kept. A change is safe on this device once its call returns. */
interface EntryStore {
    fun observePeriods(userId: String): Flow<List<PeriodEntity>>

    fun observeDailyLogs(userId: String): Flow<List<DailyLogEntity>>

    /** Returns the id of the new entry, or of the one that says the same already. */
    suspend fun createPeriod(userId: String, startDate: LocalDate, endDate: LocalDate?, today: LocalDate): String

    /** Leaves an end that was recorded meanwhile as it is, for example by another device. */
    suspend fun endPeriod(userId: String, periodId: String, endDate: LocalDate, today: LocalDate): Boolean

    suspend fun updatePeriodDates(userId: String, periodId: String, edit: Edit<PeriodDates>, today: LocalDate)

    suspend fun deletePeriod(userId: String, periodId: String)

    suspend fun logDay(userId: String, date: LocalDate, edit: Edit<DayEntry>, today: LocalDate)
}

internal fun Edit<PeriodDates>.appliedTo(now: PeriodDates) =
    PeriodDates(applyTo(now.start) { it.start }, applyTo(now.end) { it.end })

internal fun Edit<DayEntry>.appliedTo(now: DayEntry) = DayEntry(
    flowLevel = applyTo(now.flowLevel) { it.flowLevel },
    painLevel = applyTo(now.painLevel) { it.painLevel },
    mood = applyTo(now.mood) { it.mood },
    energy = applyTo(now.energy) { it.energy },
    sleepQuality = applyTo(now.sleepQuality) { it.sleepQuality },
    symptoms = (now.symptoms - (from.symptoms - to.symptoms.toSet()).toSet() + (to.symptoms - from.symptoms.toSet())).distinct(),
    note = applyTo(now.note) { it.note },
)

/** What two devices noted about the same day without knowing of each other. The [other] one goes first where both have a value. */
internal fun DayEntry.joinedBy(other: DayEntry): DayEntry {
    val notes = listOfNotNull(note, other.note).distinct()
    return Edit(DayEntry(), other).appliedTo(this).copy(note = notes.joinToString("\n\n")).sanitized()
}

/** The limits of the server. */
internal fun DayEntry.sanitized() = copy(
    painLevel = painLevel?.coerceIn(0, 10),
    mood = ApiPayloadPolicy.sanitizeMood(mood),
    energy = energy?.coerceIn(0, 10),
    sleepQuality = sleepQuality?.coerceIn(0, 10),
    symptoms = ApiPayloadPolicy.sanitizeSymptoms(symptoms),
    note = ApiPayloadPolicy.sanitizeNote(note),
)

/** Symptoms that cannot be read do not take the rest of the day with them. */
internal fun DailyLogEntity.toEntry(gson: Gson) = DayEntry(
    flowLevel = flowLevel,
    painLevel = painLevel,
    mood = mood,
    energy = energy,
    sleepQuality = sleepQuality,
    symptoms = runCatching { gson.fromJson(symptomsJson, List::class.java)?.filterIsInstance<String>() }.getOrNull().orEmpty(),
    note = encryptedNote,
)

/** The temperature stays. Lunara has no field for it, but another client may have sent one. */
internal fun DailyLogEntity.with(entry: DayEntry, gson: Gson) = copy(
    flowLevel = entry.flowLevel,
    painLevel = entry.painLevel,
    mood = entry.mood,
    energy = entry.energy,
    sleepQuality = entry.sleepQuality,
    symptomsJson = gson.toJson(entry.symptoms),
    encryptedNote = entry.note,
)
