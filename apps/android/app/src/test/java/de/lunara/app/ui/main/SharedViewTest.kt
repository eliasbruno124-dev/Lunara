package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.remote.dto.PartnerDashboardDto
import de.lunara.app.data.remote.dto.PartnerTipDto
import de.lunara.app.data.repository.PartnerDashboardSnapshot
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SharedSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class SharedViewTest {
    private val source = Source()
    private val day = MutableStateFlow(TODAY)
    private val messages = Messages()

    private suspend fun TestScope.view() = SharedView(PARTNER, source, day, backgroundScope, messages).also {
        it.refresh()
        runCurrent()
    }

    private val SharedView.tip get() = state.value.tip

    @Test
    fun `shows a tip for today and then the next one`() = runTest {
        val view = view()
        assertEquals("tip-0", view.tip?.id)

        view.next()
        runCurrent()
        assertEquals("tip-1", view.tip?.id)

        view.refresh()
        runCurrent()
        assertEquals("tip-1", view.tip?.id)
    }

    @Test
    fun `after the last tip the first one comes again`() = runTest {
        val view = view()
        repeat(101) {
            view.next()
            runCurrent()
        }
        assertEquals("tip-0", view.tip?.id)
        assertEquals(100, source.variants.max())
    }

    @Test
    fun `the tip of yesterday is gone today`() = runTest {
        val view = view()
        view.next()
        runCurrent()

        day.value = TODAY.plusDays(1)
        runCurrent()
        assertNull(view.tip)

        view.refresh()
        runCurrent()
        assertEquals("tip-0", view.tip?.id)
    }

    @Test
    fun `without an answer the tip stays and a message says so`() = runTest {
        val reader = Reader(messages, this)
        val view = view()
        source.failure = IOException()

        view.next()
        view.refresh()

        assertEquals(listOf(R.string.tip_not_loaded), reader.texts)
        assertEquals("tip-0", view.tip?.id)
        assertFalse(view.state.value.busy)
    }

    @Test
    fun `praise shows at once and disappears if nobody heard it`() = runTest {
        val view = view()
        source.rating = CompletableDeferred()
        view.rate()
        runCurrent()
        assertTrue(view.tip!!.rated)

        source.rating!!.completeExceptionally(IOException())
        runCurrent()
        assertFalse(view.tip!!.rated)
    }

    @Test
    fun `praise belongs to one tip`() = runTest {
        val view = view()
        view.rate()
        view.next()
        runCurrent()
        assertFalse(view.tip!!.rated)
    }

    @Test
    fun `praise that was not heard does not touch the next tip`() = runTest {
        val view = view()
        source.rating = CompletableDeferred()
        view.rate()
        view.next()
        runCurrent()
        val first = source.rating!!
        source.rating = null
        view.rate()
        first.completeExceptionally(IOException())
        runCurrent()
        assertEquals("tip-1", view.tip?.id)
        assertTrue(view.tip!!.rated)
    }

    @Test
    fun `whoever changes their mind has the last word`() = runTest {
        val view = view()
        val praise = CompletableDeferred<Unit>()
        source.rating = praise
        view.rate()
        view.reject()
        runCurrent()
        assertTrue(source.ratings.isEmpty())

        praise.complete(Unit)
        runCurrent()
        assertEquals(listOf(Triple("tip-0", true, null), Triple("tip-0", false, true)), source.ratings)
        assertEquals("other-0", view.tip?.id)
    }

    @Test
    fun `an unwanted tip makes room for another`() = runTest {
        val view = view()
        view.reject()
        runCurrent()

        assertEquals(listOf(Triple("tip-0", false, true)), source.ratings)
        assertEquals("other-0", view.tip?.id)
    }

    @Test
    fun `a pause hides everything, the tip too`() = runTest {
        val view = view()
        source.stored.value = source.stored.value!!.copy(dashboard = PartnerDashboardDto(sharingPaused = true))
        runCurrent()

        assertNull(view.tip)
        assertTrue(view.state.value.cycle.sharingPaused)
    }

    @Test
    fun `a source outside the allowed sites is named without a link`() = runTest {
        source.tips = { PartnerTipDto("a", "Title", "Body", "Action", "REST", source = null) }
        assertNull(view().tip!!.source)
        assertNotNull(view().state.value.dashboard)
    }

    private class Source : SharedSource {
        val stored = MutableStateFlow<PartnerDashboardSnapshot?>(null)
        val variants = mutableListOf<Int>()
        val ratings = mutableListOf<Triple<String, Boolean, Boolean?>>()
        var failure: Exception? = null
        var rating: CompletableDeferred<Unit>? = null
        var tips: (Int) -> PartnerTipDto? = { variant ->
            val name = if (ratings.any { it.third == true }) "other" else "tip"
            PartnerTipDto("$name-$variant", "Title", "Body", "Action", "REST")
        }

        override fun observe() = stored
        override suspend fun refresh(owner: SessionBinding): PartnerDashboardDto {
            failure?.let { throw it }
            val dashboard = stored.value?.dashboard ?: PartnerDashboardDto()
            stored.value = PartnerDashboardSnapshot(dashboard, "${noon(TODAY)}")
            return dashboard
        }

        override suspend fun tip(owner: SessionBinding, variant: Int): PartnerTipDto? {
            failure?.let { throw it }
            variants += variant
            return tips(variant)
        }

        override suspend fun rateTip(owner: SessionBinding, id: String, helpful: Boolean, dismissed: Boolean?) {
            rating?.await()
            ratings += Triple(id, helpful, dismissed)
        }

        private fun noon(day: LocalDate) = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
    }
}
