package de.lunara.app.data.sync

import com.google.gson.Gson
import com.google.gson.JsonParser
import de.lunara.app.core.model.RefusalReason
import de.lunara.app.data.local.DailyLogEntity
import de.lunara.app.data.local.DatabaseTest
import de.lunara.app.data.local.MutationEntity
import de.lunara.app.data.remote.dto.SyncChangeDto
import de.lunara.app.data.remote.dto.SyncResponseDto
import de.lunara.app.data.remote.dto.SyncResultDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RoomSyncStoreTest : DatabaseTest() {
    private val periods = database.periodDao()
    private val queue = database.mutationDao()
    private val store = RoomSyncStore(database, Gson(), USER)

    private fun confirmation(change: MutationEntity, version: Long, news: List<SyncChangeDto> = emptyList()) = SyncResponseDto(
        cursor = "7",
        results = listOf(SyncResultDto(change.clientMutationId, entity = mapOf("version" to version.toDouble()))),
        changes = news,
    )

    /** Numbers arrive as floating point, because JSON knows no others. */
    private fun news(id: String, version: Long, start: String = "2026-11-07", end: String? = null) = SyncChangeDto(
        entityType = "PERIOD",
        entityId = id,
        operation = "UPSERT",
        entityVersion = version,
        occurredAt = "2026-12-22T09:00:00Z",
        entity = mapOf("id" to id, "startDate" to start, "endDate" to end, "version" to version.toDouble(), "source" to "MANUAL"),
    )

    private suspend fun accept(answer: SyncResponseDto, sent: MutationEntity? = null) = store.accept(answer, sent, Instant.now())

    @Test
    fun aConfirmedChangeIsDone() = runTest {
        periods.insert(period(version = 0, state = "PENDING"))
        queue.enqueue(change("create"))
        val change = store.claimNext()!!
        assertNull(store.claimNext())

        accept(confirmation(change, version = 1), change)

        assertEquals("SYNCED" to 1L, periods.findById("period")!!.let { it.syncState to it.version })
        assertEquals(0, queue.observeCount().first())
        assertEquals("7", store.cursor())
        assertNotNull(database.syncMetadataDao().current()!!.lastSuccessAt)
    }

    @Test
    fun anEntryThatWasEditedMeanwhileStillWaits() = runTest {
        periods.insert(period(version = 0, state = "PENDING"))
        queue.enqueue(change("create"))
        val change = store.claimNext()!!
        queue.enqueue(change("edit", at = "2026-12-22T10:00:01.000000000Z"))

        accept(confirmation(change, version = 1), change)

        assertEquals("PENDING", periods.findById("period")!!.syncState)
        assertEquals("edit", store.claimNext()!!.id)
    }

    /** The first answer was lost, and another device changed the entry before the change was sent again. */
    @Test
    fun aLateConfirmationDoesNotHideWhatAnotherDeviceWrote() = runTest {
        periods.insert(period(version = 1, state = "PENDING"))
        queue.enqueue(change("edit", baseVersion = 1))
        val change = store.claimNext()!!

        accept(confirmation(change, version = 5, news = listOf(news("period", version = 5, start = "2026-12-05"))), change)

        assertEquals("2026-12-05" to 5L, periods.findById("period")!!.let { it.startDate to it.version })
        assertEquals("SYNCED", periods.findById("period")!!.syncState)
    }

    @Test
    fun aDeletionIsConfirmedWithoutAnEntry() = runTest {
        periods.insert(period(version = 3, state = "PENDING").copy(deletedAt = "2026-12-22T10:00:00Z"))
        queue.enqueue(change("delete", operation = "DELETE", baseVersion = 3))
        val change = store.claimNext()!!

        accept(SyncResponseDto(cursor = "7", results = listOf(SyncResultDto(change.clientMutationId, deleted = true))), change)

        assertEquals("SYNCED" to 4L, periods.findById("period")!!.let { it.syncState to it.version })
        assertEquals(emptyList<Any>(), periods.activeForUser(USER))
    }

    @Test
    fun whatHappenedElsewhereArrives() = runTest {
        periods.insert(period("known", version = 2))
        periods.insert(period("newer", start = "2026-10-09", version = 5))
        periods.insert(period("removed", start = "2026-09-12", version = 1))
        val removal = SyncChangeDto(entityType = "PERIOD", entityId = "removed", operation = "DELETE", entityVersion = 2, occurredAt = "2026-12-22T09:00:00Z")
        val unknown = SyncChangeDto(entityType = "MEDICATION", entityId = "x", operation = "UPSERT", entity = mapOf("id" to "x"))

        accept(SyncResponseDto("8", changes = listOf(news("known", 3), news("newer", 4), news("added", 1, "2026-08-14"), removal, unknown)))

        assertEquals("2026-11-07", periods.findById("known")!!.startDate)
        assertEquals("2026-10-09", periods.findById("newer")!!.startDate)
        assertEquals("2026-08-14", periods.findById("added")!!.startDate)
        assertNotNull(periods.findById("removed")!!.deletedAt)
        assertEquals(3, periods.activeForUser(USER).size)
    }

    @Test
    fun aDailyEntryArrivesWithEverythingInIt() = runTest {
        val entity = mapOf(
            "id" to "log", "localDate" to "2026-12-22", "flowLevel" to "LIGHT", "painLevel" to 0.0, "energy" to 6.0, "mood" to "Calm",
            "customSymptoms" to listOf("CRAMPS", "Cold feet"), "note" to "Went for a walk.", "version" to 2.0,
        )
        accept(SyncResponseDto("8", changes = listOf(SyncChangeDto(entityType = "DAILY_LOG", entityId = "log", operation = "UPSERT", entity = entity))))

        val log = database.dailyLogDao().findByDate(USER, "2026-12-22")!!
        assertEquals(listOf("LIGHT", 0, 6, "Calm", null), listOf(log.flowLevel, log.painLevel, log.energy, log.mood, log.sleepQuality))
        assertEquals("""["CRAMPS","Cold feet"]""", log.symptomsJson)
        assertEquals("Went for a walk." to 2L, log.encryptedNote to log.version)
    }

    @Test
    fun whatWaitsHereIsNotOverwritten() = runTest {
        periods.insert(period("waiting", version = 1, state = "PENDING"))
        periods.insert(period("refused", start = "2026-10-09", version = 1, state = "CONFLICT"))
        accept(SyncResponseDto("8", changes = listOf(news("waiting", 9), news("refused", 9))))
        assertEquals("2026-12-07", periods.findById("waiting")!!.startDate)
        assertEquals("2026-10-09", periods.findById("refused")!!.startDate)
    }

    private val logs = database.dailyLogDao()

    private fun ownLog(state: String = "PENDING") = DailyLogEntity(
        id = "own", userId = USER, localDate = "2026-12-22", painLevel = 4, encryptedNote = "Written here", symptomsJson = "[]",
        createdAt = "2026-12-22T08:00:00Z", updatedAt = "2026-12-22T08:00:00Z", syncState = state,
    )

    private fun theirLog(vararg values: Pair<String, Any>) = SyncChangeDto(
        entityType = "DAILY_LOG", entityId = "theirs", operation = "UPSERT",
        entity = mapOf("id" to "theirs", "localDate" to "2026-12-22", "version" to 3.0, *values),
    )

    /** Two devices wrote something for the same day without knowing of each other. Nothing of it gets lost. */
    @Test
    fun theSameDayOnTwoDevicesBecomesOneEntry() = runTest {
        logs.upsertAll(listOf(ownLog()))
        queue.enqueue(change("create", "own", "DAILY_LOG"))
        val sent = store.claimNext()!!

        accept(SyncResponseDto("8", changes = listOf(theirLog("note" to "Written there", "flowLevel" to "LIGHT", "bodyTemperature" to 36.6))))
        // The server refused the own entry before, because there was one already. That is settled now.
        store.refuse(sent, Refusal(RefusalReason.SAME_DATE))

        assertNull(logs.findById("own"))
        val joined = logs.findByDate(USER, "2026-12-22")!!
        assertEquals("Written there\n\nWritten here", joined.encryptedNote)
        assertEquals(listOf("theirs", "LIGHT", 4, 36.6, "PENDING"), listOf(joined.id, joined.flowLevel, joined.painLevel, joined.bodyTemperature, joined.syncState))
        val change = queue.observeAll().first().single()
        assertEquals("theirs" to 3L, change.entityId to change.baseVersion)
        val content = JsonParser.parseString(change.payloadJson).asJsonObject
        assertEquals("Written there\n\nWritten here" to 3L, content["note"].asString to content["version"].asLong)
        assertEquals(36.6, content["bodyTemperature"].asDouble, 0.0)
    }

    @Test
    fun nothingIsSentIfTheOtherDeviceWroteTheSame() = runTest {
        logs.upsertAll(listOf(ownLog("CONFLICT")))
        queue.enqueue(change("create", "own", "DAILY_LOG", state = "CONFLICT"))

        accept(SyncResponseDto("8", changes = listOf(theirLog("note" to "Written here", "painLevel" to 4.0, "mood" to "Calm"))))

        assertEquals("theirs" to "SYNCED", logs.findByDate(USER, "2026-12-22")!!.let { it.id to it.syncState })
        assertEquals("Calm", logs.findById("theirs")!!.mood)
        assertEquals(0, queue.observeCount().first())
    }

    @Test
    fun thePeriodThatBothDevicesRecordedIsThereOnce() = runTest {
        periods.insert(period("own", version = 0, state = "CONFLICT"))
        queue.enqueue(change("create", "own", state = "CONFLICT"))

        accept(SyncResponseDto("8", changes = listOf(news("theirs", 1, start = "2026-12-07", end = "2026-12-11"))))

        assertEquals(listOf("theirs" to "2026-12-11"), periods.activeForUser(USER).map { it.id to it.endDate })
        assertEquals(0, queue.observeCount().first())
    }

    @Test
    fun anEndThatOnlyThisDeviceKnowsIsAdded() = runTest {
        periods.insert(period("own", version = 0, state = "PENDING").copy(endDate = "2026-12-11"))
        queue.enqueue(change("create", "own"))

        accept(SyncResponseDto("8", changes = listOf(news("theirs", 1, start = "2026-12-07"))))

        val period = periods.activeForUser(USER).single()
        assertEquals(listOf("theirs", "2026-12-11", "PENDING"), listOf(period.id, period.endDate, period.syncState))
        val change = queue.observeAll().first().single()
        assertEquals("""{"id":"theirs","startDate":"2026-12-07","endDate":"2026-12-11","version":1}""", change.payloadJson)
    }

    @Test
    fun twoDifferentEndsNeedADecision() = runTest {
        periods.insert(period("own", version = 0, state = "PENDING").copy(endDate = "2026-12-11"))
        queue.enqueue(change("create", "own"))
        val sent = store.claimNext()!!

        accept(SyncResponseDto("8", changes = listOf(news("theirs", 1, start = "2026-12-07", end = "2026-12-12"))))
        store.refuse(sent, Refusal(RefusalReason.SAME_DATE))

        assertEquals(setOf("own" to "CONFLICT", "theirs" to "SYNCED"), periods.activeForUser(USER).map { it.id to it.syncState }.toSet())
        assertEquals("SAME_DATE", queue.observeAll().first().single().lastErrorCode)
    }

    @Test
    fun aRefusedChangeAndItsEntryWaitForADecision() = runTest {
        periods.insert(period(state = "PENDING"))
        queue.enqueue(change("edit", baseVersion = 1))
        store.refuse(store.claimNext()!!, Refusal(RefusalReason.CHANGED, 4))
        assertEquals("CONFLICT", periods.findById("period")!!.syncState)
        assertEquals("CONFLICT" to "CHANGED:4", queue.observeAll().first().single().let { it.state to it.lastErrorCode })
        assertNull(store.claimNext())
        assertFalse(store.hasPostponed())
    }

    /** It is neither here nor there any more, so there is nothing to decide. */
    @Test
    fun whatWasDeletedHereAndIsNotOnTheServerIsSettled() = runTest {
        val deletedAt = "2026-12-22T10:00:00Z"
        val cases = listOf(
            Triple("never stored", 0L, Refusal(RefusalReason.OVERLAP)),
            Triple("deleted elsewhere", 2L, Refusal(RefusalReason.DELETED)),
        )
        for ((id, version, refusal) in cases) {
            periods.insert(period(id, version = version, state = "PENDING").copy(deletedAt = deletedAt))
            queue.enqueue(change("edit $id", id, baseVersion = version))
            queue.enqueue(change("delete $id", id, operation = "DELETE", baseVersion = version + 1, at = "2026-12-22T10:00:01.000000000Z"))
            store.refuse(store.claimNext()!!, refusal)
            assertEquals(id, emptyList<MutationEntity>(), queue.forEntity("PERIOD", id))
            assertEquals(id, "SYNCED" to deletedAt, periods.findById(id)!!.let { it.syncState to it.deletedAt })
        }

        periods.insert(period("changed", version = 2, state = "PENDING").copy(deletedAt = deletedAt))
        queue.enqueue(change("delete changed", "changed", operation = "DELETE", baseVersion = 2))
        store.refuse(store.claimNext()!!, Refusal(RefusalReason.CHANGED, 3))
        assertEquals("CONFLICT", periods.findById("changed")!!.syncState)
    }

    /** The clock of the phone was a year ahead, and somebody has corrected it. */
    @Test
    fun aCorrectedClockDoesNotStopTheQueue() = runTest {
        queue.enqueue(change("edit", at = MutationTimestampPolicy.format(Instant.now().plusSeconds(31_536_000))))
        assertNull(store.claimNext())
        store.releaseInterrupted()
        assertEquals("edit", store.claimNext()!!.id)
    }

    @Test
    fun aPostponedChangeIsNotTakenAgainRightAway() = runTest {
        queue.enqueue(change("edit", attempts = 2))
        store.postpone(store.claimNext()!!, "HttpException")
        assertNull(store.claimNext())
        assertTrue(store.hasPostponed())
        val change = queue.forEntity("PERIOD", "period").single()
        assertEquals("PENDING" to 3, change.state to change.attemptCount)
        assertTrue(change.nextAttemptAt > MutationTimestampPolicy.format(Instant.now()))
    }

    @Test
    fun afterAnInterruptionTheSameChangeGoesAgain() = runTest {
        queue.enqueue(change("edit"))
        val first = store.claimNext()!!
        assertNull(store.claimNext())
        store.releaseInterrupted()
        assertEquals(first.copy(attemptCount = 1), store.claimNext()!!.copy(state = first.state))
    }

    /** Somebody preferred the version of the server. If it has none, the entry goes, but only after the last page. */
    @Test
    fun theVersionOfTheServerReplacesTheOwn() = runTest {
        periods.insert(period("kept", version = -1, state = "RESOLVING"))
        periods.insert(period("gone", start = "2026-10-09", version = -1, state = "RESOLVING"))

        accept(SyncResponseDto("8", hasMore = true))
        assertNotNull(periods.findById("gone"))
        accept(SyncResponseDto("9", changes = listOf(news("kept", 2))))

        assertEquals("2026-11-07" to "SYNCED", periods.findById("kept")!!.let { it.startDate to it.syncState })
        assertNull(periods.findById("gone"))
    }

    @Test
    fun anAnswerIsTakenOverCompletelyOrNotAtAll() = runTest {
        // A server cannot confirm that something is gone that it has never had.
        queue.enqueue(change("delete", operation = "DELETE", baseVersion = 0))
        val change = store.claimNext()!!

        assertTrue(runCatching { accept(confirmation(change, version = 1, news = listOf(news("added", 1))), change) }.isFailure)

        assertEquals(1, queue.observeCount().first())
        assertNull(periods.findById("added"))
        assertEquals("0", store.cursor())
    }
}
