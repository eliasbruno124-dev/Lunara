package de.lunara.app.ui.main

import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PartnerTipDto
import de.lunara.app.data.repository.PartnerDashboardSnapshot
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SharedSource
import de.lunara.app.ui.partner.SharedCycle
import de.lunara.app.ui.today.Tip
import de.lunara.app.ui.today.TipActions
import de.lunara.app.ui.today.tipSourceLink
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class SharedState(
    /** Null until the server or this device has an answer. */
    val dashboard: PartnerDashboardDto? = null,
    val cycle: SharedCycle = SharedCycle(),
    val tip: Tip? = null,
    val busy: Boolean = false,
)

/** The partner's side: what the other person shares, and a tip for today. */
class SharedView(
    private val owner: SessionBinding,
    private val source: SharedSource,
    private val day: StateFlow<LocalDate>,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : TipActions {
    /** One of the tips of a day. The next one is one [variant] further. */
    private data class Tips(
        val day: LocalDate? = null,
        val variant: Int = 0,
        val shown: PartnerTipDto? = null,
        /** The id of the tip that somebody liked. */
        val rated: String? = null,
        val busy: Boolean = false,
    )

    private val tips = MutableStateFlow(Tips())

    /** What somebody thinks of a tip goes out in the order they said it. The server keeps the last word. */
    private val ratings = Mutex()

    val state: StateFlow<SharedState> = combine(source.observe(), day, tips, ::stateOf)
        .stateIn(scope, SharingStarted.Eagerly, SharedState())

    /** Asks for the tip last. A missing one must not hold up the rest. */
    suspend fun refresh() {
        quietly { source.refresh(owner) } ?: return
        quietly { loadTip(if (tips.value.day == day.value) tips.value.variant else 0) }
    }

    override fun next() = work(R.string.tip_not_loaded) { loadTip((tips.value.variant + 1) % VARIANTS) }

    override fun rate() {
        val tip = state.value.tip ?: return
        tips.update { it.copy(rated = tip.id) }
        scope.attempt({
            tips.update { if (it.rated == tip.id) it.copy(rated = null) else it }
            messages.show(R.string.change_not_saved)
        }) { ratings.withLock { source.rateTip(owner, tip.id, helpful = true) } }
    }

    /** The server never picks this one again, so the same place now holds another. */
    override fun reject() {
        val tip = state.value.tip ?: return
        work(R.string.change_not_saved) {
            ratings.withLock { source.rateTip(owner, tip.id, helpful = false, dismissed = true) }
            loadTip(tips.value.variant)
        }
    }

    private suspend fun loadTip(variant: Int) {
        val asked = day.value
        val tip = source.tip(owner, variant)
        tips.update { it.copy(day = asked, variant = variant, shown = tip) }
    }

    private fun work(problem: Int, block: suspend () -> Unit) {
        if (tips.value.busy) return
        tips.update { it.copy(busy = true) }
        scope.attempt({ messages.show(problem) }) {
            try {
                block()
            } finally {
                tips.update { it.copy(busy = false) }
            }
        }
    }

    private fun stateOf(stored: PartnerDashboardSnapshot?, today: LocalDate, tips: Tips): SharedState {
        val dashboard = stored?.dashboard ?: return SharedState(cycle = SharedCycle.of(null, loadedToday = false))
        val loadedToday = stored.day() == today
        val tip = if (tips.day == null) dashboard.tip.takeIf { loadedToday } else tips.shown.takeIf { tips.day == today }
        return SharedState(
            dashboard = dashboard,
            cycle = SharedCycle.of(dashboard, loadedToday),
            tip = tip?.takeUnless { dashboard.sharingPaused }?.toTip(tips.rated),
            busy = tips.busy,
        )
    }

    private companion object {
        /** The server accepts 0 to 100. */
        const val VARIANTS = 101
    }
}

private fun PartnerDashboardSnapshot.day(): LocalDate? =
    runCatching { Instant.parse(updatedAt).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()

private fun PartnerTipDto.toTip(rated: String?) = Tip(
    id = id,
    title = title,
    body = body,
    action = callToAction,
    personal = selectionReason == "PERSONAL_REQUEST",
    source = source?.let { Tip.Source(it.title, tipSourceLink(it.url)) },
    rated = id == rated,
)
