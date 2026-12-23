package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.core.model.UserRole
import de.lunara.app.data.preferences.AppMode
import de.lunara.app.data.remote.dto.RelationshipDto
import de.lunara.app.data.remote.dto.RelationshipMemberDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationshipTest {
    private val own = RelationshipMemberDto("PARTNER", userId = "own", displayName = "Me")
    private val peer = RelationshipMemberDto("TRACKER", userId = "peer", displayName = "Alex")

    @Test
    fun `the other member of the household is the connection`() {
        assertEquals(Relationship(connected = true, peerName = "Alex"), Relationship.of(RelationshipDto(listOf(own, peer)), "own"))
    }

    @Test
    fun `nobody is connected to themselves or to a disabled account`() {
        assertFalse(Relationship.of(RelationshipDto(listOf(own)), "own").connected)
        assertFalse(Relationship.of(RelationshipDto(listOf(own, peer.copy(disabled = true))), "own").connected)
    }

    @Test
    fun `the household of somebody else is refused`() {
        assertThrows(IllegalArgumentException::class.java) { Relationship.of(RelationshipDto(listOf(peer)), "own") }
    }

    @Test
    fun `a stored answer belongs to one account on one server`() {
        val owner = SessionBinding("own", UserRole.PARTNER, AppMode.SERVER, "https://a.example/")
        val snapshot = RelationshipSnapshot("https://a.example/", "own", Relationship(connected = true))
        assertTrue(snapshot.belongsTo(owner))
        assertFalse(snapshot.belongsTo(owner.copy(baseUrl = "https://b.example/")))
        assertFalse(snapshot.belongsTo(owner.copy(userId = "another")))
    }

    @Test
    fun `what version 1_6 stored is still understood`() {
        val stored = """
            {"baseUrl":"https://a.example/","userId":"own","state":{"known":true,"connected":true,"peerName":"Alex",
            "checkedAt":"2026-11-04T08:00:00Z","refreshing":false,"unavailable":false}}
        """
        assertEquals(
            Relationship(connected = true, peerName = "Alex"),
            Gson().fromJson(stored, RelationshipSnapshot::class.java).state,
        )
    }
}
