package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.data.local.LunaraDatabase
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.preferences.AppPreferencesState
import de.lunara.app.data.prediction.LocalPredictionEngine
import de.lunara.app.data.remote.dto.CycleProfileDto
import de.lunara.app.data.remote.dto.PredictionDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** The forecast and the settings it is based on, from the server or from this device alone. */
@Singleton
class CycleRepository @Inject constructor(
    private val api: SessionApi,
    private val guard: SessionGuard,
    private val preferences: AppPreferences,
    private val database: LunaraDatabase,
    private val cache: ForecastCache,
    private val gson: Gson,
) : ForecastSource {
    /** Goes up with every change of the settings. A forecast requested before is outdated. */
    private val settingsGeneration = AtomicLong()

    override suspend fun cachedForecast(owner: SessionBinding): CachedForecast? =
        withContext(Dispatchers.IO) { cache.read(owner.userId, periods(owner).basis()) }

    override suspend fun prediction(owner: SessionBinding, today: LocalDate): PredictionDto =
        fetchWithStableGeneration(settingsGeneration::get) { generation ->
            // Asked first: what arrives during the request may be missing in the answer.
            val basis = if (owner.withServer && database.hasUnsentPeriods()) null else periods(owner).basis()
            val prediction = if (owner.withServer) {
                api.call(owner, "api/v1/predictions") { prediction(it) }
            } else {
                calculate(owner, today)
            }
            withContext(Dispatchers.IO) {
                guard.whileSignedIn(owner) {
                    if (generation == settingsGeneration.get()) cache.save(owner.userId, prediction, basis)
                }
            }
            prediction
        }

    override suspend fun settings(owner: SessionBinding): CycleSettings =
        if (owner.withServer) CycleSettings.of(profile(owner)) else preferences.state.first().cycleSettings()

    override suspend fun change(owner: SessionBinding, before: CycleSettings, after: CycleSettings): CycleSettings {
        settingsGeneration.incrementAndGet()
        val saved = if (owner.withServer) {
            CycleSettings.of(update(owner, after.changesSince(before)))
        } else {
            guard.whileSignedIn(owner) { preferences.setLocalCycleSettings(owner.userId, after) }
            after
        }
        // Once more for the forecasts that were requested while the change was on its way.
        settingsGeneration.incrementAndGet()
        // The last forecast was made with other settings. No reminder may go out for what was just switched off.
        guard.whileSignedIn(owner) { cache.clear() }
        return saved
    }

    /** The server counts days in the zone of the profile. A move or a trip would shift its "today". True if it did. */
    suspend fun matchTimeZone(owner: SessionBinding, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!owner.withServer || profile(owner).timezone == zone.id) return false
        update(owner, mapOf("timezone" to zone.id))
        return true
    }

    private suspend fun calculate(owner: SessionBinding, today: LocalDate): PredictionDto {
        val state = preferences.state.first()
        if (SessionBinding.of(state) != owner) throw SessionChangedException()
        return LocalPredictionEngine.calculate(periods(owner), state, today)
    }

    private suspend fun periods(owner: SessionBinding) = database.periodDao().activeForUser(owner.userId)
    private suspend fun profile(owner: SessionBinding): CycleProfileDto = api.call(owner, PROFILE) { cycleProfile(it) }

    private suspend fun update(owner: SessionBinding, changes: Map<String, Any?>): CycleProfileDto {
        val json = gson.newBuilder().serializeNulls().create().toJson(changes)
        return api.call(owner, PROFILE) { updateCycleProfile(it, json.toRequestBody(JSON)) }
    }

    private companion object {
        const val PROFILE = "api/v1/cycle/profile"
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

/** While this is true, the server knows other periods than this device. */
internal suspend fun LunaraDatabase.hasUnsentPeriods(): Boolean =
    mutationDao().observePeriodCount().first() + periodDao().observeResolvingCount().first() > 0

/** The same number for the same periods, so that a forecast can be told from one that lacks an entry. */
internal fun List<PeriodEntity>.basis(): Int = map { it.startDate to it.endDate }.hashCode()

/** Without a server the settings are in the preferences of this device. */
private fun AppPreferencesState.cycleSettings() = CycleSettings(
    specialMode = localSpecialMode,
    typicalCycleLength = localTypicalCycleLength,
    typicalPeriodLength = localTypicalPeriodLength,
    predictionPaused = localPredictionPaused,
    fertilityEstimated = localFertilityPredictionEnabled,
)
