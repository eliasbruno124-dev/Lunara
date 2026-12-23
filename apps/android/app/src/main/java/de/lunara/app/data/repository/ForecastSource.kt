package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.PredictionDto
import java.time.LocalDate

/** Where the forecast and the settings behind it come from. */
interface ForecastSource {
    /** The last forecast on this device, for times without a connection. */
    suspend fun cachedForecast(owner: SessionBinding): CachedForecast?

    suspend fun prediction(owner: SessionBinding, today: LocalDate): PredictionDto

    suspend fun settings(owner: SessionBinding): CycleSettings

    /** Sends only what differs from [before], so that a change made elsewhere survives. */
    suspend fun change(owner: SessionBinding, before: CycleSettings, after: CycleSettings): CycleSettings
}

/** @param outdated since then periods were added, changed or deleted. */
data class CachedForecast(val prediction: PredictionDto, val outdated: Boolean)
