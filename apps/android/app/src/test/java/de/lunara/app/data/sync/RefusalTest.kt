package de.lunara.app.data.sync

import de.lunara.app.core.model.RefusalReason
import de.lunara.app.data.repository.ApiException
import org.junit.Assert.assertEquals
import org.junit.Test

class RefusalTest {
    private fun refusal(answer: String, status: Int = 409) = Refusal.of(ApiException(status, answer))

    @Test
    fun `the server names the reason and the version it has`() {
        assertEquals(
            Refusal(RefusalReason.CHANGED, currentVersion = 5),
            refusal("""{"statusCode":409,"error":"Conflict","reason":"CHANGED","message":"Changed on another device","currentVersion":5}"""),
        )
        assertEquals(Refusal(RefusalReason.OVERLAP), refusal("""{"statusCode":409,"reason":"OVERLAP","message":"Periods overlap"}"""))
        assertEquals(Refusal(RefusalReason.FUTURE_DATE), refusal("""{"statusCode":400,"reason":"FUTURE_DATE"}""", 400))
    }

    @Test
    fun `an older server only names the version`() {
        val answer = """{"message":"Period entry was changed on another device","expectedVersion":3,"currentVersion":4}"""
        assertEquals(Refusal(RefusalReason.CHANGED, currentVersion = 4), refusal(answer))
        assertEquals(Refusal(RefusalReason.DELETED), refusal("""{"statusCode":404,"message":"Period entry not found"}""", 404))
    }

    @Test
    fun `without a reason nothing is made up`() {
        for (answer in listOf("", "<html>Conflict</html>", "[]", "null", """{"reason":null}""", """{"reason":"NEW_REASON"}""", """{"reason":{}}""")) {
            assertEquals(answer, Refusal(RefusalReason.UNKNOWN), refusal(answer))
        }
        // Nothing could follow a version that is not known.
        assertEquals(Refusal(RefusalReason.UNKNOWN), refusal("""{"reason":"CHANGED"}"""))
        assertEquals(Refusal(RefusalReason.UNKNOWN), Refusal.of(IllegalStateException("The answer does not confirm the change")))
    }

    @Test
    fun `it is kept with the change`() {
        for (refusal in listOf(Refusal(RefusalReason.CHANGED, 12), Refusal(RefusalReason.SAME_DATE), Refusal(RefusalReason.UNKNOWN))) {
            assertEquals(refusal, Refusal.parse(refusal.code))
        }
        // What versions up to 1.6.1 have written there.
        for (code in listOf(null, "", "VERSION_CONFLICT", "ApiException")) assertEquals(Refusal(RefusalReason.UNKNOWN), Refusal.parse(code))
    }
}
