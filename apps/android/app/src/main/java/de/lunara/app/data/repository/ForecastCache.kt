package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.core.security.SecretStore
import de.lunara.app.data.remote.dto.PredictionDto
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The last forecast, for times without a connection. It says something about the health of a person, so it
 * is stored as carefully as a password.
 */
@Singleton
class ForecastCache internal constructor(
    private val secrets: SecretStore,
    private val gson: Gson,
    private val clock: Clock,
) {
    @Inject constructor(secrets: SecretStore, gson: Gson) : this(secrets, gson, Clock.systemUTC())

    /** @param basis tells which entries the forecast knows, null if it lacks some of them. */
    @Synchronized
    fun save(owner: String, prediction: PredictionDto, basis: Int?) {
        secrets.putString(KEY, gson.toJson(Record(owner, clock.instant().toString(), prediction, basis)))
    }

    /** @param basis which entries there are now. */
    @Synchronized
    fun read(owner: String, basis: Int): CachedForecast? {
        val record = secrets.getString(KEY)?.let { runCatching { gson.fromJson(it, Record::class.java) }.getOrNull() }
        if (record == null || record.ownerUserId != owner) return null
        val fetchedAt = runCatching { Instant.parse(record.fetchedAt) }.getOrNull() ?: return null
        val age = Duration.between(fetchedAt, clock.instant())
        if (age.isNegative || age > LONGEST_AGE) return null
        return CachedForecast(record.prediction, outdated = record.basis != basis)
    }

    @Synchronized
    fun clear() = secrets.putString(KEY, null)

    private data class Record(
        val ownerUserId: String,
        val fetchedAt: String,
        val prediction: PredictionDto,
        val basis: Int?,
    )

    private companion object {
        const val KEY = "notifications.tracker-prediction.v1"
        val LONGEST_AGE: Duration = Duration.ofDays(14)
    }
}
