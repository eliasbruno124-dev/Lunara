package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.remote.dto.CheckInDto
import de.lunara.app.data.repository.Call
import de.lunara.app.data.repository.CheckInRepository
import de.lunara.app.data.repository.fakeSessionApi
import de.lunara.app.data.repository.refusal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.time.Duration
import java.time.Instant

class QuestionsTest {
    private val messages = Messages()
    private var answer: (Call) -> Response<*> = { throw IOException() }

    private fun TestScope.questions() =
        Questions(PARTNER, CheckInRepository(fakeSessionApi(PARTNER) { answer(it) }), backgroundScope, messages)

    private fun question(id: String, direction: String, hoursAgo: Long, response: String? = null, hoursLeft: Long = 1) = CheckInDto(
        id = id,
        direction = direction,
        prompt = "How are you?",
        status = if (response == null) "PENDING" else "ANSWERED",
        response = response,
        createdAt = "${Instant.now() - Duration.ofHours(hoursAgo)}",
        expiresAt = "${Instant.now() + Duration.ofHours(hoursLeft)}",
    )

    private suspend fun Questions.settle() = state.first { !it.busy }

    @Test
    fun `the question somebody waits for comes first`() = runTest {
        answer = {
            Response.success(
                listOf(
                    question("answered", "RECEIVED", hoursAgo = 1, response = "Fine"),
                    question("open", "RECEIVED", hoursAgo = 5),
                    question("older", "SENT", hoursAgo = 3),
                    question("newer", "SENT", hoursAgo = 2),
                    question("over", "SENT", hoursAgo = 1, hoursLeft = -1),
                    question("broken", "SENT", hoursAgo = 0).copy(createdAt = "yesterday"),
                ),
            )
        }
        val questions = questions()
        questions.refresh()

        assertEquals("open", questions.state.value.received?.id)
        assertEquals("newer", questions.state.value.asked?.id)
    }

    @Test
    fun `an outage keeps what is still valid`() = runTest {
        val questions = questions()
        answer = { Response.success(listOf(question("open", "RECEIVED", hoursAgo = 5))) }
        questions.refresh()

        answer = { throw IOException() }
        questions.refresh()

        assertEquals("open", questions.state.value.received?.id)
    }

    @Test
    fun `an answer replaces its question`() = runTest {
        val questions = questions()
        answer = { Response.success(listOf(question(ID, "RECEIVED", hoursAgo = 5))) }
        questions.refresh()

        answer = { Response.success(question(ID, "RECEIVED", hoursAgo = 5, response = "Fine")) }
        questions.answer(ID, "Fine")
        questions.settle()

        assertEquals("Fine", questions.state.value.all.single().response)
    }

    @Test
    fun `a question that ran out disappears and says so`() = runTest {
        val reader = Reader(messages, this)
        val questions = questions()
        answer = { Response.success(listOf(question(ID, "RECEIVED", hoursAgo = 5))) }
        questions.refresh()

        answer = { refusal(404) }
        questions.answer(ID, "Fine")
        questions.settle()

        assertNull(questions.state.value.received)
        assertEquals(listOf(R.string.check_in_expired), reader.texts)
    }

    @Test
    fun `asking says why it did not work`() = runTest {
        val reader = Reader(messages, this)
        val questions = questions()

        answer = { refusal(409) }
        questions.ask(null)
        questions.settle()
        answer = { throw IOException() }
        questions.ask(null)
        questions.settle()

        assertEquals(listOf(R.string.check_in_not_possible, R.string.message_not_sent), reader.texts)
        assertTrue(questions.state.value.all.isEmpty())
    }

    private companion object {
        const val ID = "0b7c5a52-6b0f-4f0e-9d8a-2f3a54c1d101"
    }
}
