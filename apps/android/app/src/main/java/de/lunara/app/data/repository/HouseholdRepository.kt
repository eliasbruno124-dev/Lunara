package de.lunara.app.data.repository

import com.google.gson.Gson
import de.lunara.app.data.remote.dto.CreateInvitationRequest
import de.lunara.app.data.remote.dto.InvitationDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Who is connected with this account, and the invitation while nobody is. */
@Singleton
class HouseholdRepository @Inject constructor(
    private val api: SessionApi,
    private val guard: SessionGuard,
    private val secrets: SessionSecrets,
    private val gson: Gson,
) {
    /** An answer from before an invitation existed would take the invitation and its code away again. */
    private val oneAtATime = Mutex()

    suspend fun cachedRelationship(owner: SessionBinding): Relationship? = whileSignedIn(owner) {
        secrets.relationshipJson
            ?.let { runCatching { gson.fromJson(it, RelationshipSnapshot::class.java) }.getOrNull() }
            ?.takeIf { it.belongsTo(owner) }
            ?.state
    }

    /** Both roles may read their relationship, only the tracking person invites. */
    suspend fun relationship(owner: SessionBinding): Relationship {
        val relationship = Relationship.of(api.call(owner, "api/v1/household") { relationship(it) }, owner.userId)
        whileSignedIn(owner) {
            secrets.relationshipJson = gson.toJson(RelationshipSnapshot(owner.baseUrl.orEmpty(), owner.userId, relationship))
        }
        return relationship
    }

    /** The server never repeats a code. Only the device that created the invitation still knows it. */
    suspend fun openInvitation(owner: SessionBinding): InvitationDto? = oneAtATime.withLock {
        val open = api.call(owner, INVITATIONS) { openInvitations(it) }.firstOrNull()
        whileSignedIn(owner) {
            val known = secrets.activeInvitationJson?.let {
                runCatching { gson.fromJson(it, InvitationDto::class.java) }.getOrNull()
            }
            InvitationCachePolicy.merge(open, known).also { merged ->
                secrets.activeInvitationJson = merged?.takeIf { it.code != null }?.let(gson::toJson)
            }
        }
    }

    suspend fun createInvitation(owner: SessionBinding): InvitationDto = oneAtATime.withLock {
        val invitation = api.call(owner, INVITATIONS) { createInvitation(it, CreateInvitationRequest()) }
        whileSignedIn(owner) { secrets.activeInvitationJson = gson.toJson(invitation) }
        invitation
    }

    suspend fun revokeInvitation(owner: SessionBinding, id: String) = oneAtATime.withLock {
        api.send(owner, "$INVITATIONS/${pathId(id)}") { revokeInvitation(it) }
        whileSignedIn(owner) { secrets.activeInvitationJson = null }
    }

    /** The key store is slow enough to be felt on the main thread. */
    private suspend fun <T> whileSignedIn(owner: SessionBinding, work: suspend () -> T): T =
        withContext(Dispatchers.IO) { guard.whileSignedIn(owner, work) }

    private companion object {
        const val INVITATIONS = "api/v1/household/invitations"
    }
}

internal object InvitationCachePolicy {
    fun merge(remote: InvitationDto?, cached: InvitationDto?): InvitationDto? = when {
        remote == null -> null
        cached?.id == remote.id && !cached.code.isNullOrBlank() -> remote.copy(code = cached.code)
        else -> remote
    }
}
