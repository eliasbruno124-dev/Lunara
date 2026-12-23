package de.lunara.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.lunara.app.R
import de.lunara.app.ui.components.FactRows
import de.lunara.app.ui.components.Muted

/** Older servers do not say everything. What stays null is left out. */
@Immutable
data class SharedWithMeState(
    val name: String?,
    val paused: Boolean = false,
    val periods: Boolean? = null,
    val fertileWindow: Boolean? = null,
    val questions: Boolean? = null,
)

/** The partner's side: what the other person decided to share. */
@Composable
internal fun SharedWithMePage(state: SharedWithMeState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val name = state.name ?: stringResource(R.string.the_other_person)
    val shared = stringResource(R.string.is_shared)
    val notShared = stringResource(R.string.is_not_shared)
    SettingsPage(stringResource(R.string.settings_shared), onBack, modifier.testTag("shared-with-me")) {
        Muted(stringResource(if (state.paused) R.string.sharing_is_paused_help else R.string.shared_with_me_help, name))
        FactRows(
            listOfNotNull(
                state.periods?.let { stringResource(R.string.share_periods) to if (it) shared else notShared },
                state.fertileWindow?.let { stringResource(R.string.share_fertility) to if (it) shared else notShared },
                state.questions?.let {
                    stringResource(R.string.asking_questions) to stringResource(if (it) R.string.is_possible else R.string.is_switched_off)
                },
            ),
        )
    }
}
