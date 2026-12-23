package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PartnerTipDto
import de.lunara.app.data.remote.dto.TipFeedbackRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What the other person shares, as the partner's screens need it. */
interface SharedSource {
    /** The last answer of the server. It stays on this device for times without a connection. */
    fun observe(): Flow<PartnerDashboardSnapshot?>

    suspend fun refresh(owner: SessionBinding): PartnerDashboardDto

    /** Null if there is none today. Several tips fit a day, [variant] picks one of them. */
    suspend fun tip(owner: SessionBinding, variant: Int = 0): PartnerTipDto?

    suspend fun rateTip(owner: SessionBinding, id: String, helpful: Boolean, dismissed: Boolean? = null)
}

@Singleton
class PartnerRepository @Inject constructor(
    private val api: SessionApi,
    private val guard: SessionGuard,
    private val database: LunaraDatabase,
    private val gson: Gson,
) : SharedSource {
    override fun observe(): Flow<PartnerDashboardSnapshot?> = database.partnerDashboardDao().observeCurrent().map { stored ->
        stored?.let {
            runCatching {
                val dashboard = gson.fromJson(it.payloadJson, PartnerDashboardDto::class.java)
                PartnerDashboardSnapshot(PartnerRefreshPolicy.permitted(dashboard), it.updatedAt)
            }.getOrNull()
        }
    }

    override suspend fun refresh(owner: SessionBinding): PartnerDashboardDto {
        val askedAt = Instant.now()
        val dashboard = PartnerRefreshPolicy.permitted(api.call(owner, "api/v1/partner/dashboard") { partnerDashboard(it) })
        guard.whileSignedIn(owner) { database.keepNewestDashboard(dashboard, askedAt, gson) }
        return dashboard
    }

    override suspend fun tip(owner: SessionBinding, variant: Int): PartnerTipDto? {
        val tip = api.call(owner, "api/v1/tips/today?variant=$variant") { todayTip(it) }.tip
        guard.whileSignedIn(owner) { database.keepTip(tip, gson) }
        return tip
    }

    override suspend fun rateTip(owner: SessionBinding, id: String, helpful: Boolean, dismissed: Boolean?) =
        api.send(owner, "api/v1/tips/${pathId(id)}/feedback") { rateTip(it, TipFeedbackRequest(helpful, dismissed)) }
}
