package de.lunara.app.ui.main

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.lunara.app.data.repository.Relationship
import de.lunara.app.ui.settings.Remote

/** Whether something can be sent now. Without a server nothing ever has to wait for that. */
@Composable
internal fun Account.isOnline(): Boolean = server?.run { sync.state.collectAsStateWithLifecycle().value?.online } != false

/** Unlike [isOnline] this only says what happened last. The next try may work. */
@Composable
internal fun Account.isServerReachable(): Boolean = server?.run { sync.state.collectAsStateWithLifecycle().value?.serverReachable } != false

@Composable
internal fun Account.relationship(): Remote<Relationship> =
    server?.run { relationship.state.collectAsStateWithLifecycle().value } ?: Remote()

@Composable
internal fun Account.questions(): QuestionsState =
    server?.run { questions.state.collectAsStateWithLifecycle().value } ?: QuestionsState()
