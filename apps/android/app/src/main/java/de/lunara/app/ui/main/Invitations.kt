package de.lunara.app.ui.main

import androidx.annotation.StringRes
import de.lunara.app.R
import de.lunara.app.core.network.InvitationLink
import de.lunara.app.data.remote.dto.InvitationDto
import de.lunara.app.data.repository.ApiException
import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.HouseholdRepository
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.sync.SessionRecoverySyncPolicy
import de.lunara.app.ui.settings.Invitation
import de.lunara.app.ui.settings.InvitationActions
import de.lunara.app.ui.settings.InvitationState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

/** The way to a partner: an invitation of one's own, or the code of somebody else. */
class Invitations(
    private val owner: SessionBinding,
    private val household: HouseholdRepository,
    private val connection: ConnectionRepository,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : InvitationActions {
    private val _state = MutableStateFlow(InvitationState())
    val state: StateFlow<InvitationState> = _state.asStateFlow()

    suspend fun refresh() {
        quietly { show(household.openInvitation(owner)) }
    }

    override fun createInvitation() = work({ R.string.invite_failed }) { show(household.createInvitation(owner)) }

    override fun revokeInvitation(id: String) = work({ R.string.change_not_saved }) {
        household.revokeInvitation(owner, id)
        show(null)
        messages.show(R.string.invite_revoked)
    }

    override fun enterCode(text: String) {
        val code = InvitationLink.codeFor(owner.baseUrl, text)
        _state.update { it.copy(entered = code, entryInvalid = code == null, problem = null) }
    }

    override fun discardCode() = _state.update { if (it.busy) it else it.copy(entered = null, problem = null) }

    /** Makes this a partner account. The screens of the tracking person end with it, and this object too. */
    override fun acceptInvitation() {
        val code = _state.value.entered ?: return
        work(::acceptanceProblem) { connection.acceptInvitation(code) }
    }

    private fun show(invitation: InvitationDto?) = _state.update { it.copy(open = invitation?.toInvitation()) }

    private fun work(problem: (Exception) -> Int, send: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        scope.attempt({ failure -> _state.update { it.copy(problem = problem(failure)) } }) {
            try {
                send()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun InvitationDto.toInvitation() = Invitation(
        id = id,
        code = code,
        link = code?.let { InvitationLink.of(owner.baseUrl, it) }?.toString(),
        createdAt = createdAt.toInstant(),
        expiresAt = expiresAt.toInstant(),
    )
}

private fun String?.toInstant(): Instant? = this?.let { runCatching { Instant.parse(it) }.getOrNull() }

@StringRes
internal fun acceptanceProblem(failure: Exception): Int = when {
    SessionRecoverySyncPolicy.isOutage(failure) -> R.string.server_not_reachable
    // The server does not say more on purpose: it would tell something about the other person.
    failure is ApiException && failure.status in setOf(403, 409) -> R.string.invitation_conflict
    else -> R.string.invitation_failed
}
