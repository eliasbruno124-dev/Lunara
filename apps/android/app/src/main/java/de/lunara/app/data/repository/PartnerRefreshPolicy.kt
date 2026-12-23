package de.lunara.app.data.repository

import androidx.room.withTransaction
import com.google.gson.Gson
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.local.PartnerDashboardEntity
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PartnerTipDto
import java.time.Instant

data class PartnerDashboardSnapshot(val dashboard: PartnerDashboardDto, val updatedAt: String)

/** Only what the server allows for the partner is kept, never supplemented from anywhere else. */
internal object PartnerRefreshPolicy {
    fun permitted(dashboard: PartnerDashboardDto): PartnerDashboardDto =
        if (dashboard.sharingPaused) PartnerDashboardDto(sharingPaused = true) else dashboard

    /**
     * An answer replaces the stored one only if it was requested later, or if both are the same request.
     * A request from the future was made before somebody set the clock right. Waiting until then would
     * keep what is no longer shared.
     */
    fun supersedes(askedAt: Instant, storedAskedAt: String?, now: Instant): Boolean {
        val stored = storedAskedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return true
        return !stored.isAfter(askedAt) || stored.isAfter(now)
    }
}

/**
 * Replaces the stored answer as a whole. What is missing in the new one is no longer shared and must
 * not survive on this device. An answer that was asked for earlier comes too late.
 */
internal suspend fun LunaraDatabase.keepNewestDashboard(dashboard: PartnerDashboardDto, askedAt: Instant, gson: Gson) =
    withTransaction {
        if (PartnerRefreshPolicy.supersedes(askedAt, partnerDashboardDao().current()?.updatedAt, now = Instant.now())) {
            val json = gson.toJson(PartnerRefreshPolicy.permitted(dashboard))
            partnerDashboardDao().save(PartnerDashboardEntity(payloadJson = json, updatedAt = askedAt.toString()))
        }
    }

/** Joins the answer it belongs to, so that it is there for a day without a connection. */
internal suspend fun LunaraDatabase.keepTip(tip: PartnerTipDto?, gson: Gson) = withTransaction {
    val stored = partnerDashboardDao().current() ?: return@withTransaction
    val dashboard = runCatching { gson.fromJson(stored.payloadJson, PartnerDashboardDto::class.java) }.getOrNull()
    if (dashboard == null || dashboard.sharingPaused) return@withTransaction
    partnerDashboardDao().save(stored.copy(payloadJson = gson.toJson(dashboard.copy(tip = tip))))
}
