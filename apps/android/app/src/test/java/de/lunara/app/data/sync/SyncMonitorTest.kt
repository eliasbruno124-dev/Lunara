package de.lunara.app.data.sync

import de.lunara.app.data.repository.ApiException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SyncMonitorTest {
    private val monitor = SyncMonitor()
    private val reachable get() = monitor.activity.value.serverReachable

    @Test
    fun `shows a run until it ends, however it ends`() = runTest {
        monitor.running { assertTrue(monitor.activity.value.running) }
        assertFalse(monitor.activity.value.running)

        runCatching { monitor.running { throw IOException() } }
        assertEquals(SyncActivity(), monitor.activity.value)
    }

    @Test
    fun `a server that refuses something is still there`() {
        monitor.failed(IOException())
        assertFalse(reachable)
        monitor.failed(ApiException(409))
        assertTrue(reachable)

        monitor.failed(ApiException(503))
        assertFalse(reachable)
        monitor.answered()
        assertTrue(reachable)
    }
}
