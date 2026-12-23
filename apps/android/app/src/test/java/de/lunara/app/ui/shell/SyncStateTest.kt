package de.lunara.app.ui.shell

import de.lunara.app.core.model.EntryKind
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.core.model.RefusedEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SyncStateTest {
    private val refused = RefusedEntry(EntryKind.PERIOD, "period", LocalDate.of(2026, 12, 7), null, false, RefusalReason.CHANGED)

    @Test
    fun `says the most important thing first`() {
        val everything = SyncState(online = false, serverReachable = false, waiting = 2, refused = listOf(refused), running = true)
        assertEquals(SyncSituation.REFUSED, everything.situation)
        assertEquals(SyncSituation.OFFLINE, everything.copy(refused = emptyList()).situation)
        assertEquals(SyncSituation.UNREACHABLE, everything.copy(refused = emptyList(), online = true).situation)
    }

    @Test
    fun `an entry on its way shows, looking for news does not`() {
        assertEquals(SyncSituation.SYNCING, SyncState(waiting = 1, running = true).situation)
        assertEquals(SyncSituation.WAITING, SyncState(waiting = 1).situation)
        assertEquals(SyncSituation.DONE, SyncState(running = true).situation)
    }
}
