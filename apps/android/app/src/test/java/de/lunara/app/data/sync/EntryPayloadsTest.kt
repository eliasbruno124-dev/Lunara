package de.lunara.app.data.sync

import com.google.gson.Gson
import com.google.gson.JsonParser
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.PeriodEntity
import de.lunara.app.data.remote.dto.SyncMutationDto
import de.lunara.app.data.remote.dto.SyncRequest
import org.junit.Assert.assertEquals
import org.junit.Test

class EntryPayloadsTest {
    private val payloads = EntryPayloads(Gson())
    private val period = PeriodEntity("period", "user", "2026-12-07", source = "IMPORT", createdAt = "", updatedAt = "")
    private val log = DailyLogEntity("log", "user", "2026-12-22", createdAt = "", updatedAt = "")

    @Test
    fun `a new period says where it comes from, a changed one which version it replaces`() {
        assertEquals("""{"id":"period","startDate":"2026-12-07","endDate":null,"source":"IMPORT"}""", payloads.of(period, 0))
        assertEquals(
            """{"id":"period","startDate":"2026-12-07","endDate":"2026-12-11","version":4}""",
            payloads.of(period.copy(endDate = "2026-12-11"), 4),
        )
    }

    /** What is left out stays as it is on the server, so an emptied field has to be sent. */
    @Test
    fun `an entry is always sent as a whole`() {
        assertEquals(
            """{"id":"log","localDate":"2026-12-22","flowLevel":null,"painLevel":null,"mood":null,"energy":null,"sleepQuality":null,""" +
                """"bodyTemperature":null,"customSymptoms":[],"note":null}""",
            payloads.of(log, 0),
        )
        val full = log.copy(
            flowLevel = "LIGHT", painLevel = 0, mood = "Calm", energy = 6, sleepQuality = 7, bodyTemperature = 36.6,
            symptomsJson = """["CRAMPS","Cold feet"]""", encryptedNote = "Went for a walk.",
        )
        assertEquals(
            """{"id":"log","localDate":"2026-12-22","flowLevel":"LIGHT","painLevel":0,"mood":"Calm","energy":6,"sleepQuality":7,""" +
                """"bodyTemperature":36.6,"customSymptoms":["CRAMPS","Cold feet"],"note":"Went for a walk.","version":2}""",
            payloads.of(full, 2),
        )
    }

    @Test
    fun `an empty field survives the way to the server`() {
        val stored = JsonParser.parseString(payloads.of(log, 2)).asJsonObject
        val request = SyncRequest("5", listOf(SyncMutationDto("mutation", "DAILY_LOG", "UPSERT", stored)))
        val sent = JsonParser.parseString(Gson().toJson(request)).asJsonObject["mutations"].asJsonArray.single().asJsonObject["payload"].asJsonObject
        assertEquals(true, sent["flowLevel"].isJsonNull)
        assertEquals(stored, sent)
    }
}
