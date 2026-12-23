package de.lunara.app.ui.main

import androidx.compose.runtime.Immutable
import de.lunara.app.R
import de.lunara.app.data.remote.dto.CheckInDto
import de.lunara.app.data.repository.ApiException
import de.lunara.app.data.repository.CheckInRepository
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.ui.today.CheckIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

@Immutable
data class QuestionsState(val all: List<CheckIn> = emptyList(), val busy: Boolean = false) {
    /** Somebody waits for an answer to the first one, so it comes before any that is answered. */
    val received: CheckIn? get() = all.filter { it.received }.maxWithOrNull(compareBy({ it.response == null }, { it.createdAt }))
    val asked: CheckIn? get() = all.filterNot { it.received }.maxByOrNull { it.createdAt }
}

/** Short questions from one person to the other. They live on the server and expire there. */
class Questions(
    private val owner: SessionBinding,
    private val checkIns: CheckInRepository,
    private val scope: CoroutineScope,
    private val messages: Messages,
) {
    private val _state = MutableStateFlow(QuestionsState())
    val state: StateFlow<QuestionsState> = _state.asStateFlow()

    /** Without an answer the known ones stay, as long as they are still valid. */
    suspend fun refresh() {
        val loaded = quietly { checkIns.load(owner) }?.mapNotNull { it.toCheckIn() }
        val now = Instant.now()
        _state.update { known -> known.copy(all = (loaded ?: known.all).filter { it.expiresAt > now }) }
    }

    /** Without a [prompt] the server asks its own question. */
    fun ask(prompt: String?) = work({ if (it == 409) R.string.check_in_not_possible else R.string.message_not_sent }) {
        replace(checkIns.ask(owner, prompt))
    }

    fun answer(id: String, text: String) = work({ status ->
        if (status == 404) remove(id)
        if (status == 404) R.string.check_in_expired else R.string.message_not_sent
    }) { replace(checkIns.answer(owner, id, text)) }

    fun dismiss(id: String) = work({ R.string.message_not_sent }) {
        checkIns.dismiss(owner, id)
        remove(id)
    }

    private fun work(problem: (status: Int?) -> Int, send: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        scope.attempt({ messages.show(problem((it as? ApiException)?.status)) }) {
            try {
                send()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun replace(answer: CheckInDto) {
        val checkIn = answer.toCheckIn() ?: return
        _state.update { known -> known.copy(all = known.all.filterNot { it.id == checkIn.id } + checkIn) }
    }

    private fun remove(id: String) = _state.update { known -> known.copy(all = known.all.filterNot { it.id == id }) }
}

/** Null if a date is missing or unreadable. Nobody could say how long it is valid. */
private fun CheckInDto.toCheckIn(): CheckIn? = runCatching {
    CheckIn(
        id = id,
        received = direction == "RECEIVED",
        prompt = prompt,
        response = response,
        createdAt = Instant.parse(createdAt),
        expiresAt = Instant.parse(expiresAt),
        answeredAt = answeredAt?.let(Instant::parse),
    )
}.getOrNull()
