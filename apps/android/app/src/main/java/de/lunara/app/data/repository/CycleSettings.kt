package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.CycleProfileDto

/** What the tracking person told Lunara about their cycle. Without a length Lunara goes by the entries. */
data class CycleSettings(
    val specialMode: String = NO_SPECIAL_MODE,
    val typicalCycleLength: Int? = null,
    val typicalPeriodLength: Int? = null,
    val predictionPaused: Boolean = false,
    val fertilityEstimated: Boolean = false,
) {
    /** Pregnancy, the pill, a pause: earlier cycles say nothing about the next period. */
    fun switchesPredictionsOff(): Boolean = predictionPaused || specialMode != NO_SPECIAL_MODE

    /** The fields of the API that differ from [before]. A null in the result clears a length. */
    fun changesSince(before: CycleSettings): Map<String, Any?> = buildMap {
        if (specialMode != before.specialMode) put("specialMode", specialMode)
        if (typicalCycleLength != before.typicalCycleLength) put("typicalCycleLengthOptional", typicalCycleLength)
        if (typicalPeriodLength != before.typicalPeriodLength) put("typicalPeriodLengthOptional", typicalPeriodLength)
        if (predictionPaused != before.predictionPaused) put("predictionPaused", predictionPaused)
        if (fertilityEstimated != before.fertilityEstimated) put("fertilityPredictionEnabled", fertilityEstimated)
    }

    companion object {
        const val NO_SPECIAL_MODE = "NONE"
        val CYCLE_LENGTHS = 15..90
        val PERIOD_LENGTHS = 1..14

        fun of(profile: CycleProfileDto) = CycleSettings(
            specialMode = profile.specialMode,
            typicalCycleLength = profile.typicalCycleLengthOptional,
            typicalPeriodLength = profile.typicalPeriodLengthOptional,
            predictionPaused = profile.predictionPaused,
            fertilityEstimated = profile.fertilityPredictionEnabled,
        )
    }
}
