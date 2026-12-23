package de.lunara.app.ui.main

import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.data.repository.CycleSettings
import de.lunara.app.data.repository.ForecastSource
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.ui.cycle.withoutFertility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

@Immutable
data class ForecastState(
    val prediction: PredictionDto? = null,
    /** Some periods have not reached the server yet, so it does not know everything this forecast needs. */
    val outdated: Boolean = false,
)

/** What to expect next, and the settings it depends on. */
class Forecasts(
    private val owner: SessionBinding,
    private val source: ForecastSource,
    /** Emits whenever the entries behind the forecast may have changed. True while some of them are missing there. */
    private val entries: Flow<Boolean>,
    private val day: Flow<LocalDate>,
    private val scope: CoroutineScope,
    private val messages: Messages,
) {
    val settings = ServerValue { source.settings(owner) }

    private val _state = MutableStateFlow(ForecastState())
    val state: StateFlow<ForecastState> = _state.asStateFlow()

    private val requests = MutableStateFlow(0)

    /** Runs while somebody is looking. */
    suspend fun keepCurrent() = coroutineScope {
        if (_state.value.prediction == null) showCached()
        launch { settings.refresh() }
        combine(entries, day, requests) { incomplete, today, _ -> incomplete to today }.collectLatest { (incomplete, today) ->
            if (incomplete) _state.update { it.copy(outdated = true) }
            val prediction = quietly { source.prediction(owner, today) }
            if (prediction != null) _state.value = ForecastState(prediction, incomplete) else showCached()
        }
    }

    /** The last forecast there was, and whether it still fits the entries. */
    private suspend fun showCached() {
        val cached = quietly { source.cachedForecast(owner) } ?: return
        _state.value = ForecastState(cached.prediction, cached.outdated)
    }

    fun change(change: (CycleSettings) -> CycleSettings) {
        scope.attempt({ messages.show(R.string.change_not_saved) }) {
            settings.change(change) { before, after -> source.change(owner, before, after).also(::withdraw) }
            requests.update { it + 1 }
            messages.show(R.string.change_saved)
        }
    }

    /** After changes from elsewhere, for example from a backup. */
    suspend fun reload() {
        settings.refresh()
        requests.update { it + 1 }
    }

    /** What was switched off disappears at once, even if the next forecast is a long time coming. */
    private fun withdraw(settings: CycleSettings) = _state.update { state ->
        when {
            settings.switchesPredictionsOff() -> state.copy(prediction = switchedOff(settings))
            settings.fertilityEstimated -> state
            else -> state.copy(prediction = state.prediction?.withoutFertility())
        }
    }

    private fun switchedOff(settings: CycleSettings) = PredictionDto(
        available = false,
        confidence = "NONE",
        reason = if (settings.predictionPaused) "PREDICTION_PAUSED" else "SPECIAL_MODE",
    )
}
