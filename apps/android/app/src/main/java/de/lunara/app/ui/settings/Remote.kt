package de.lunara.app.ui.settings

import androidx.compose.runtime.Immutable

/** Something the server decides. The last known value stays on screen while a new one is on its way. */
@Immutable
data class Remote<out T>(val value: T? = null, val status: Status = Status.LOADING) {
    enum class Status { LOADING, READY, SAVING, FAILED }

    val saving: Boolean get() = status == Status.SAVING
    val failed: Boolean get() = status == Status.FAILED

    companion object {
        fun <T> of(value: T) = Remote(value, Status.READY)
    }
}
