package de.lunara.app.data.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps everything that reads or changes the stored entries out of each other's way, across all
 * workers and screens of this process. A sync run spends most of its time waiting for the server.
 * Somebody who writes meanwhile must not wait with it, so a run only takes the entries while it
 * touches them.
 */
internal object ProcessSyncGate {
    private val run = Mutex()
    private val entries = Mutex()

    /** One sync run at a time. */
    suspend fun <T> syncing(work: suspend () -> T): T = run.withLock { work() }

    /** A short look at the entries, or a change to them. */
    suspend fun <T> withEntries(work: suspend () -> T): T = entries.withLock { work() }

    /** Neither a sync nor an entry meanwhile, for whatever replaces or deletes everything. */
    suspend fun <T> serialized(work: suspend () -> T): T = run.withLock { withEntries(work) }
}
