package de.lunara.app.data.sync

import com.google.gson.JsonParser
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.data.repository.ApiException

/** What the server says about a change that it does not take. */
internal data class Refusal(
    val reason: RefusalReason,
    /** The version of the entry on the server, if another device has changed it. */
    val currentVersion: Long? = null,
) {
    /** Stays with the change until somebody has decided. */
    val code: String get() = listOfNotNull(reason, currentVersion).joinToString(":")

    companion object {
        fun of(failure: Throwable): Refusal {
            if (failure is ApiException && failure.status == 404) return Refusal(RefusalReason.DELETED)
            val answer = runCatching { JsonParser.parseString(failure.message).asJsonObject }.getOrNull()
            return of(
                name = runCatching { answer?.get("reason")?.asString }.getOrNull(),
                currentVersion = runCatching { answer?.get("currentVersion")?.asLong }.getOrNull(),
            )
        }

        fun parse(code: String?): Refusal {
            val parts = code.orEmpty().split(":")
            return of(parts[0], parts.getOrNull(1)?.toLongOrNull())
        }

        /** Up to 1.6.1 a server that knew a newer version only named that. */
        private fun of(name: String?, currentVersion: Long?): Refusal {
            val reason = RefusalReason.entries.find { it.name == name }
            return when {
                currentVersion != null && (reason == null || reason == RefusalReason.CHANGED) -> Refusal(RefusalReason.CHANGED, currentVersion)
                reason == null || reason == RefusalReason.CHANGED -> Refusal(RefusalReason.UNKNOWN)
                else -> Refusal(reason)
            }
        }
    }
}
