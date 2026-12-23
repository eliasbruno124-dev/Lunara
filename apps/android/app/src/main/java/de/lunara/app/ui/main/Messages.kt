package de.lunara.app.ui.main

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * One line about what just happened, with a way back where there is one.
 *
 * @param count makes [text] a plural.
 */
class Message(val text: Int, val count: Int? = null, val undo: (() -> Unit)? = null) {
    fun inWords(resources: Resources): String =
        if (count == null) resources.getString(text) else resources.getQuantityString(text, count, count)
}

/** They wait until a screen can show them, also while Android restarts the activity. */
class Messages {
    private val waiting = Channel<Message>(Channel.UNLIMITED)
    val all: Flow<Message> = waiting.receiveAsFlow()

    fun show(@StringRes text: Int, undo: (() -> Unit)? = null) {
        waiting.trySend(Message(text, undo = undo))
    }

    fun showCount(@PluralsRes text: Int, count: Int) {
        waiting.trySend(Message(text, count))
    }
}
