package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.remote.dto.SharingSettingsDto
import de.lunara.app.data.remote.dto.UpdateSharingRequest
import de.lunara.app.data.repository.Relationship
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.SharingRepository
import de.lunara.app.data.repository.with
import de.lunara.app.ui.settings.PartnerActions
import de.lunara.app.ui.settings.Remote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** The tracking person's side: who is connected, and what they get to see. */
class Partnership(
    private val owner: SessionBinding,
    private val repository: SharingRepository,
    private val relationship: ServerValue<Relationship>,
    override val invitations: Invitations,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : PartnerActions {
    private val settings = ServerValue { repository.load(owner) }
    val sharing: StateFlow<Remote<SharingSettingsDto>> = settings.state

    /** Runs while the page is open. */
    suspend fun keepCurrent() = coroutineScope {
        launch { refresh() }
        // Somebody may accept the invitation while its code is on the screen.
        combine(relationship.state, invitations.state) { relationship, invitation ->
            invitation.open != null && relationship.value?.connected == false
        }.distinctUntilChanged().collectLatest { waiting ->
            while (waiting) {
                delay(LOOK_AGAIN)
                relationship.refresh()
            }
        }
    }

    suspend fun refresh(): Unit = coroutineScope {
        launch { relationship.refresh() }
        launch { settings.refresh() }
        launch { invitations.refresh() }
    }

    override fun reload() {
        scope.launch { refresh() }
    }

    override fun changeSharing(change: UpdateSharingRequest) {
        scope.attempt({ messages.show(R.string.change_not_saved) }) {
            settings.change({ it.with(change) }) { _, _ -> repository.change(owner, change) }
        }
    }

    private companion object {
        val LOOK_AGAIN = 10.seconds
    }
}
