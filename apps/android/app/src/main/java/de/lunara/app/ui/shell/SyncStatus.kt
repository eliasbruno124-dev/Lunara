package de.lunara.app.ui.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.core.model.EntryKind
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.core.model.RefusedEntry
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.LineIcon
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.bleed
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import java.time.Instant

enum class SyncSituation(val icon: ImageVector) {
    REFUSED(LunaraIcons.Warning),
    OFFLINE(LunaraIcons.Offline),
    UNREACHABLE(LunaraIcons.Offline),
    SYNCING(LunaraIcons.Sync),
    WAITING(LunaraIcons.Waiting),
    DONE(LunaraIcons.Check),
}

@Immutable
data class SyncState(
    val online: Boolean = true,
    /** False after the server did not answer, until it does again. */
    val serverReachable: Boolean = true,
    /** Changes that are only on this device. */
    val waiting: Int = 0,
    /** Entries the server does not accept. They need a decision. */
    val refused: List<RefusedEntry> = emptyList(),
    val running: Boolean = false,
    val lastSuccess: Instant? = null,
) {
    /** The most important thing first: a refused change needs a decision, the rest solves itself. */
    val situation: SyncSituation
        get() = when {
            refused.isNotEmpty() -> SyncSituation.REFUSED
            !online -> SyncSituation.OFFLINE
            !serverReachable -> SyncSituation.UNREACHABLE
            waiting == 0 -> SyncSituation.DONE
            running -> SyncSituation.SYNCING
            else -> SyncSituation.WAITING
        }
}

interface SyncActions {
    fun syncNow()
    fun sendAgain(entry: RefusedEntry)
    fun discard(entry: RefusedEntry)
}

/** One line at the top of every screen that says where the entries are. */
@Composable
internal fun StatusAction(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, alert: Boolean = false) {
    val color = if (alert) LunaraTheme.colors.alert else LunaraTheme.colors.inkSoft
    Row(
        modifier
            .testTag("sync-status")
            .bleed(8.dp)
            .clip(ControlShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(icon, size = 20.dp, tint = color)
        Text(text, color = color, style = LunaraType.small)
    }
}

@Composable
internal fun SyncStatus(state: SyncState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val situation = state.situation
    StatusAction(
        icon = situation.icon,
        text = when (situation) {
            SyncSituation.REFUSED -> stringResource(R.string.sync_refused)
            SyncSituation.OFFLINE -> stringResource(R.string.sync_offline)
            SyncSituation.UNREACHABLE -> stringResource(R.string.sync_unreachable)
            SyncSituation.SYNCING -> stringResource(R.string.sync_running)
            SyncSituation.WAITING -> pluralStringResource(R.plurals.sync_waiting, state.waiting, state.waiting)
            SyncSituation.DONE -> stringResource(R.string.sync_done)
        },
        onClick = onOpen,
        modifier = modifier,
        alert = situation == SyncSituation.REFUSED,
    )
}

@Composable
internal fun SyncDialog(state: SyncState, actions: SyncActions, dates: DateText, onDismiss: () -> Unit) {
    val situation = state.situation
    val enabled = state.online && !state.running
    var discarding by rememberSaveable { mutableStateOf<String?>(null) }
    state.refused.find { it.id == discarding }?.let { entry ->
        ConfirmDialog(
            stringResource(R.string.discard_title),
            stringResource(R.string.discard_help, entry.title(dates)),
            stringResource(R.string.discard_changes),
            onConfirm = { discarding = null; actions.discard(entry) },
            onDismiss = { discarding = null },
            Modifier.testTag("sync-discard-dialog"),
            enabled = enabled,
        )
        return
    }
    LunaraDialog(stringResource(R.string.sync_title), onDismiss, Modifier.testTag("sync-dialog")) {
        Text(
            when (situation) {
                SyncSituation.REFUSED -> pluralStringResource(R.plurals.sync_help_refused, state.refused.size, state.refused.size)
                SyncSituation.OFFLINE -> stringResource(R.string.sync_help_offline)
                SyncSituation.UNREACHABLE -> stringResource(R.string.sync_help_unreachable)
                SyncSituation.SYNCING -> stringResource(R.string.sync_help_syncing)
                SyncSituation.WAITING -> pluralStringResource(R.plurals.sync_help_waiting, state.waiting, state.waiting)
                SyncSituation.DONE -> stringResource(R.string.sync_help_done)
            },
        )
        Muted(state.lastSuccess?.let { stringResource(R.string.last_sync, dates.moment(it)) } ?: stringResource(R.string.last_sync_unknown))
        if (situation == SyncSituation.REFUSED) {
            state.refused.forEach { entry -> Refused(entry, dates, enabled, { actions.sendAgain(entry) }, { discarding = entry.id }) }
        } else {
            LunaraButton(
                stringResource(R.string.sync_now),
                actions::syncNow,
                Modifier.testTag("sync-now"),
                if (situation == SyncSituation.DONE) ButtonKind.SECONDARY else ButtonKind.PRIMARY,
                enabled,
            )
        }
    }
}

/** One entry the server did not take, why, and what can be done about it. */
@Composable
private fun Refused(entry: RefusedEntry, dates: DateText, enabled: Boolean, onSend: () -> Unit, onDiscard: () -> Unit) {
    Block(entry.title(dates), stringResource(entry.reason.text), Modifier.testTag("refused-${entry.id}")) {
        Actions {
            // An entry that is gone has no version that this one could follow.
            if (entry.reason != RefusalReason.DELETED) {
                val send = if (entry.reason == RefusalReason.CHANGED) R.string.send_anyway else R.string.send_again
                LunaraButton(stringResource(send), onSend, Modifier.testTag("sync-again"), enabled = enabled)
            }
            LunaraButton(stringResource(R.string.discard_changes), onDiscard, Modifier.testTag("sync-discard"), ButtonKind.DANGER, enabled)
        }
    }
}

@Composable
private fun RefusedEntry.title(dates: DateText): String {
    val range = dates.range(start, end ?: start)
    val entry = when (kind) {
        EntryKind.PERIOD -> stringResource(R.string.period_range, range)
        EntryKind.DAILY_LOG -> stringResource(R.string.refused_log, range)
    }
    return if (deletes) stringResource(R.string.refused_deletion, entry) else entry
}

private val RefusalReason.text: Int
    get() = when (this) {
        RefusalReason.CHANGED -> R.string.refused_changed
        RefusalReason.DELETED -> R.string.refused_deleted
        RefusalReason.SAME_DATE -> R.string.refused_same_date
        RefusalReason.OVERLAP -> R.string.refused_overlap
        RefusalReason.FUTURE_DATE -> R.string.refused_future_date
        RefusalReason.UNKNOWN -> R.string.refused_unknown
    }
