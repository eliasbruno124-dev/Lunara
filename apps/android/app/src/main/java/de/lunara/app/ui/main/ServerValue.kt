package de.lunara.app.ui.main

import de.lunara.app.ui.settings.Remote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Something the server keeps, as the screens see it. A change shows at once and is sent after the ones
 * before it, because an older "share" must never win over a newer "stop sharing". If the server does
 * not take a change, only this one disappears again.
 *
 * Belongs to the main thread.
 */
class ServerValue<T : Any>(private val load: suspend () -> T) {
    private val _state = MutableStateFlow(Remote<T>())
    val state: StateFlow<Remote<T>> = _state.asStateFlow()

    private var confirmed: T? = null
    private val unconfirmed = mutableListOf<(T) -> T>()
    private val oneByOne = Mutex()

    /** Questions to the server in their order. An answer to an older one comes too late. */
    private var asked = 0
    private var answered = 0

    /** What was known when the app was used last. Any answer of the server replaces it. */
    fun remember(value: T) {
        if (confirmed != null) return
        confirmed = value
        show()
    }

    /** Without an answer the last known value stays. */
    suspend fun refresh() {
        if (confirmed == null) _state.value = Remote()
        val question = ++asked
        val answer = try {
            load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (confirmed == null) _state.value = Remote(status = Remote.Status.FAILED)
            return
        }
        if (question > answered) accept(answer, question)
    }

    /** @param save gets the value before and after the change and returns what the server made of it. */
    suspend fun change(change: (T) -> T, save: suspend (before: T, after: T) -> T) {
        checkNotNull(confirmed) { "Nobody can change what is not loaded" }
        unconfirmed += change
        show()
        try {
            oneByOne.withLock {
                val before = checkNotNull(confirmed)
                accept(save(before, change(before)), ++asked)
            }
        } finally {
            unconfirmed -= change
            show()
        }
    }

    private fun accept(answer: T, question: Int) {
        answered = question
        confirmed = answer
        show()
    }

    private fun show() {
        val value = unconfirmed.fold(checkNotNull(confirmed)) { shown, change -> change(shown) }
        _state.value = Remote(value, if (unconfirmed.isEmpty()) Remote.Status.READY else Remote.Status.SAVING)
    }
}
