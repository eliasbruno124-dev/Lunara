package de.lunara.app.data.repository

import de.lunara.app.data.remote.dto.RelationshipDto

/** Whether somebody is connected with this account. It says nothing about what they share. */
data class Relationship(val connected: Boolean, val peerName: String? = null) {
    companion object {
        fun of(household: RelationshipDto, ownUserId: String): Relationship {
            require(household.members.any { it.userId == ownUserId && !it.disabled }) { "Somebody else's household" }
            val peer = household.members.find { it.userId.isNotBlank() && it.userId != ownUserId && !it.disabled }
            return Relationship(connected = peer != null, peerName = peer?.displayName?.takeIf(String::isNotBlank))
        }
    }
}

/** The last answer of the server, for times without a connection. It only counts for the account it was given to. */
internal data class RelationshipSnapshot(val baseUrl: String, val userId: String, val state: Relationship) {
    fun belongsTo(owner: SessionBinding): Boolean = baseUrl == owner.baseUrl && userId == owner.userId
}
