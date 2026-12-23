package de.lunara.app.ui.main

import de.lunara.app.data.repository.SessionChangedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Does what somebody asked for. [onFailure] tells them if it did not work, everything else goes on. */
internal fun CoroutineScope.attempt(onFailure: (Exception) -> Unit, work: suspend () -> Unit): Job = launch {
    try {
        work()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: SessionChangedException) {
        // Somebody signed out meanwhile. No screen is left that could say so.
    } catch (failure: Exception) {
        onFailure(failure)
    }
}

/** Nobody asked for this and nobody misses it. What does not work now is tried again next time. */
internal suspend fun <T : Any> quietly(work: suspend () -> T?): T? = try {
    work()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
