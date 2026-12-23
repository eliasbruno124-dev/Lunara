package de.lunara.app.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.ui.components.pageInsets
import de.lunara.app.ui.today.DayLog
import de.lunara.app.ui.today.DayLogPage
import de.lunara.app.ui.today.DayLogState
import de.lunara.app.ui.today.LogField
import de.lunara.app.ui.today.LogReaders
import java.time.LocalDate

/** What somebody noted about one day. It closes by itself once the entry is saved. */
@Composable
internal fun DayLogRoute(account: TrackerAccount, date: LocalDate, today: LocalDate, onClose: () -> Unit) {
    val logs by account.logs.logs.collectAsStateWithLifecycle()
    val progress by account.logs.progress.collectAsStateWithLifecycle()
    val saved = logs ?: return
    LaunchedEffect(progress.saved) { if (progress.saved) onClose() }
    DayLogPage(
        DayLogState(
            date = date,
            today = today,
            saved = saved[date] ?: DayLog(),
            // The other person only ever sees the entry of the current day.
            readers = if (date == today) account.logReaders() else null,
            saving = progress.saving,
            problem = progress.problem,
        ),
        onSave = { opened, log -> account.logs.save(date, opened, log) },
        onClose = onClose,
        modifier = Modifier.pageInsets(),
        onLeave = { leave -> BackHandler(onBack = leave) },
    )
}

/** Null while nobody is connected, or as long as nobody knows. */
@Composable
private fun TrackerAccount.logReaders(): LogReaders? {
    val person = relationship().value?.takeIf { it.connected } ?: return null
    val sharing = partnership?.sharing?.collectAsStateWithLifecycle()?.value?.value ?: return null
    return LogReaders(person.peerName ?: return null, sharing.sharedLogFields())
}

internal fun SharingSettingsDto.sharedLogFields(): Set<LogField> = if (sharingPaused) {
    emptySet()
} else {
    setOfNotNull(
        LogField.FLOW.takeIf { shareFlow },
        LogField.PAIN.takeIf { sharePain },
        LogField.MOOD.takeIf { shareMood },
        LogField.ENERGY.takeIf { shareEnergy },
        LogField.SLEEP.takeIf { shareSleep },
        LogField.SYMPTOMS.takeIf { shareSymptoms },
        LogField.NOTE.takeIf { shareNotes },
    )
}
