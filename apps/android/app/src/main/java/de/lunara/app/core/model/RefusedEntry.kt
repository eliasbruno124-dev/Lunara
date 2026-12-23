package de.lunara.app.core.model

import java.time.LocalDate

/** The names are the ones of the queue and of the server. */
enum class EntryKind { PERIOD, DAILY_LOG }

/** Why the server does not take a change. */
enum class RefusalReason {
    /** Another device has changed the entry first. */
    CHANGED,
    DELETED,

    /** Another period starts on the same day. */
    SAME_DATE,
    OVERLAP,
    FUTURE_DATE,

    /** Servers before 1.7 do not say, and neither do errors that have nothing to do with the entry. */
    UNKNOWN,
}

/** An entry with changes that the server does not take. Somebody has to decide what happens to them. */
data class RefusedEntry(
    val kind: EntryKind,
    val id: String,
    val start: LocalDate,
    val end: LocalDate?,
    /** The change was to delete it. */
    val deletes: Boolean,
    val reason: RefusalReason,
)

/** What is only on this device. */
data class Unsent(
    /** Changes that go to the server by themselves. */
    val waiting: Int = 0,
    val refused: List<RefusedEntry> = emptyList(),
)
