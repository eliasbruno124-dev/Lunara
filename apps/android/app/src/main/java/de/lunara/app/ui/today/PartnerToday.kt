package de.lunara.app.ui.today

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.remote.dto.PredictionDto
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Page
import de.lunara.app.ui.components.Section
import de.lunara.app.ui.components.Title
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.QuietPanel
import de.lunara.app.ui.cycle.Forecast
import de.lunara.app.ui.cycle.RecordedPeriod
import de.lunara.app.ui.cycle.currentFertileWindow
import de.lunara.app.ui.cycle.forecastOf
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.format.rememberDateText
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalDate

/** Roughly where the cycle is. The server estimates it, the partner only gets this name. */
enum class CyclePhase(@param:StringRes val text: Int) {
    MENSTRUATION(R.string.phase_menstruation),
    FOLLICULAR_ESTIMATE(R.string.phase_follicular),
    OVULATION_ESTIMATE(R.string.phase_ovulation),
    LUTEAL_ESTIMATE(R.string.phase_luteal),
    PREMENSTRUAL_ESTIMATE(R.string.phase_premenstrual);

    companion object {
        fun of(value: String?): CyclePhase? = entries.firstOrNull { it.name == value }
    }
}

/** What the other person shares. Nothing here says what is missing or why. */
@Immutable
data class PartnerTodayState(
    val today: LocalDate,
    val name: String?,
    /** False until the server or the cache has answered once. */
    val loaded: Boolean,
    val sharingPaused: Boolean = false,
    val periods: List<RecordedPeriod> = emptyList(),
    val prediction: PredictionDto? = null,
    val phase: CyclePhase? = null,
    val log: DayLog = DayLog(),
    val tip: Tip? = null,
    val canAsk: Boolean = false,
    val lastQuestion: CheckIn? = null,
    val online: Boolean = true,
    /** False while the server does not answer. */
    val reachable: Boolean = true,
    val busy: Boolean = false,
)

@Composable
internal fun PartnerToday(
    state: PartnerTodayState,
    tips: TipActions,
    onOpenSource: (String) -> Unit,
    onAsk: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCalendar: () -> Unit = {},
) {
    val dates = rememberDateText(state.today)
    val name = state.name ?: stringResource(R.string.the_other_person)
    val forecast = forecastOf(state.prediction, state.periods, state.today)
    Page(modifier.testTag("partner-dashboard")) {
        if (state.periods.any { it.start <= state.today }) {
            CycleReadout(
                state.today,
                state.periods,
                dates,
                onOpenCalendar,
                more = state.phase?.let { stringResource(it.text) },
            )
        } else {
            QuietPanel(topGap = 0.dp, spacing = 0.dp) {
                WithoutPeriods(state, forecast, name, dates)
                if (!state.sharingPaused && forecast is Forecast.Range) {
                    TextLink(stringResource(R.string.open_calendar), onOpenCalendar, Modifier.padding(top = 8.dp).testTag("today-open-calendar"))
                }
            }
        }
        if (!state.log.isEmpty) {
            Section(spacing = 4.dp) {
                Label(stringResource(R.string.shared_today, name))
                DayLogRows(state.log, Modifier.fillMaxWidth())
            }
        }
        val fertile = currentFertileWindow(state.prediction, state.today, pendingChanges = false)
        if (forecast != Forecast.None || fertile != null) {
            QuietPanel(spacing = 20.dp) {
                ForecastFact(forecast, state.today, dates, onSettings = null)
                fertile?.let { FertilityFact(it, dates) }
            }
        }
        state.tip?.let { TipSection(it, name, state.online, state.busy, tips, onOpenSource) }
        if (state.canAsk) {
            Section { AskQuestion(state.lastQuestion, state.name, dates, state.online, state.busy, onAsk) }
        }
        if (forecast is Forecast.Range) {
            Muted(stringResource(R.string.forecast_limits), Modifier.padding(top = 28.dp), LunaraType.small)
        }
    }
}

@Composable
private fun WithoutPeriods(state: PartnerTodayState, forecast: Forecast, name: String, dates: DateText) {
    val nothingShared = forecast == Forecast.None && state.phase == null && state.log.isEmpty
    Label(dates.weekday(state.today), heading = false)
    Title(
        stringResource(
            when {
                state.sharingPaused -> R.string.sharing_is_paused
                nothingShared && state.loaded -> R.string.nothing_shared
                else -> R.string.today
            },
        ),
        Modifier.padding(top = 2.dp, bottom = 6.dp),
    )
    when {
        !state.loaded -> Muted(stringResource(if (state.online && state.reachable) R.string.loading else R.string.not_loaded_yet))
        state.sharingPaused -> Muted(stringResource(R.string.sharing_is_paused_help, name))
        nothingShared -> Muted(stringResource(R.string.nothing_shared_help, name))
    }
    state.phase?.let { Muted(stringResource(it.text)) }
}
