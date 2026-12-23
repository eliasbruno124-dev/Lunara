package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.data.remote.dto.CarePreferencesDto
import de.lunara.app.data.remote.dto.UpdateCarePreferencesRequest
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.Block
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.Chips
import de.lunara.app.ui.components.ConfirmDialog
import de.lunara.app.ui.components.ErrorText
import de.lunara.app.ui.components.FieldLabel
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraDialog
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Rule
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.components.tighten
import de.lunara.app.ui.theme.LunaraType

/** Kinds of help that tips can offer. One that is not chosen counts as unknown, not as unwanted. */
enum class Care(
    @param:StringRes val text: Int,
    val isLiked: (CarePreferencesDto) -> Boolean,
    val change: (Boolean) -> UpdateCarePreferencesRequest,
) {
    WARMTH(R.string.care_warmth, { it.likesWarmth }, { UpdateCarePreferencesRequest(likesWarmth = it) }),
    CUDDLING(R.string.care_cuddling, { it.likesCuddling }, { UpdateCarePreferencesRequest(likesCuddling = it) }),
    SPACE(R.string.care_space, { it.likesSpace }, { UpdateCarePreferencesRequest(likesSpace = it) }),
    CONVERSATION(R.string.care_conversation, { it.likesConversation }, { UpdateCarePreferencesRequest(likesConversation = it) }),
    SNACKS(R.string.care_snacks, { it.likesSnacks }, { UpdateCarePreferencesRequest(likesSnacks = it) }),
    HOUSEHOLD(R.string.care_household, { it.likesHouseholdHelp }, { UpdateCarePreferencesRequest(likesHouseholdHelp = it) }),
    REMINDERS(R.string.care_reminders, { it.likesReminders }, { UpdateCarePreferencesRequest(likesReminders = it) }),
}

/** A tip in the words of the person who tracks. */
@Immutable
data class Wish(val id: String, val title: String, val reason: String, val action: String) {
    /** The server refuses empty and overlong parts. */
    val isComplete: Boolean
        get() = listOf(title to LONGEST_TITLE, reason to LONGEST_REASON, action to LONGEST_ACTION).all { (text, longest) ->
            text.trim().length in 1..longest
        }

    companion object {
        const val LONGEST_TITLE = 160
        const val LONGEST_REASON = 600
        const val LONGEST_ACTION = 240
    }
}

@Immutable
data class WishesState(
    val partnerName: String?,
    val care: Remote<CarePreferencesDto>,
    val wishes: Remote<List<Wish>>,
    /** Open while somebody writes a wish. */
    val writing: Boolean = false,
    val problem: Boolean = false,
    val online: Boolean = true,
)

interface WishesActions {
    fun reload()
    fun change(care: Care, liked: Boolean)
    fun startWish()
    fun saveWish(title: String, reason: String, action: String)
    fun closeWish()
    fun removeWish(id: String)
}

@Composable
internal fun WishesPage(state: WishesState, actions: WishesActions, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val name = state.partnerName ?: stringResource(R.string.your_partner)
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsPage(stringResource(R.string.settings_wishes), onBack, modifier.testTag("wishes")) {
        val care = state.care.value
        val wishes = state.wishes.value
        if (care == null || wishes == null) {
            NotLoaded(state.care.failed || state.wishes.failed, actions::reload)
            return@SettingsPage
        }
        val enabled = state.online
        Muted(stringResource(R.string.wishes_help, name))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel(stringResource(R.string.wishes_label))
            Chips(
                options = Care.entries.map { it to stringResource(it.text) },
                selected = Care.entries.filter { it.isLiked(care) },
                onToggle = { actions.change(it, !it.isLiked(care)) },
                enabled = enabled,
            )
        }
        Block(stringResource(R.string.own_wishes), stringResource(R.string.own_wishes_help, name)) {
            if (wishes.isNotEmpty()) {
                Column {
                    wishes.forEachIndexed { index, wish ->
                        if (index > 0) Rule()
                        WishRow(wish, enabled, onRemove = { removing = wish.id })
                    }
                }
            }
            LunaraButton(stringResource(R.string.wish_add), actions::startWish, Modifier.testTag("wish-add"), enabled = enabled)
        }
        if (!state.online) Muted(stringResource(R.string.settings_need_connection))
    }
    if (state.writing) WishEditor(state.problem, enabled = state.online && !state.wishes.saving, actions)
    removing?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.wish_remove_title),
            text = stringResource(R.string.wish_remove_help, name),
            confirm = stringResource(R.string.remove_value),
            onConfirm = { removing = null; actions.removeWish(id) },
            onDismiss = { removing = null },
            dismiss = stringResource(R.string.keep),
        )
    }
}

@Composable
private fun WishRow(wish: Wish, enabled: Boolean, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(wish.title, style = LunaraType.strong)
        Muted(wish.reason)
        Text(wish.action)
        TextLink(stringResource(R.string.remove_value), onRemove, Modifier.tighten(6.dp), enabled, LunaraType.small)
    }
}

@Composable
private fun WishEditor(problem: Boolean, enabled: Boolean, actions: WishesActions) {
    LunaraDialog(stringResource(R.string.wish_add), actions::closeWish, Modifier.testTag("wish-editor"), hasInput = true) {
        WishForm(problem, enabled, actions)
    }
}

@Composable
internal fun WishForm(problem: Boolean, enabled: Boolean, actions: WishesActions) {
    var title by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    var action by rememberSaveable { mutableStateOf("") }
    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    LunaraTextField(
        label = stringResource(R.string.wish_title),
        value = title,
        onValueChange = { title = it },
        modifier = Modifier.testTag("wish-title"),
        placeholder = stringResource(R.string.wish_title_example),
        maxLength = Wish.LONGEST_TITLE,
        keyboardOptions = sentences,
    )
    LunaraTextField(
        label = stringResource(R.string.wish_reason),
        value = reason,
        onValueChange = { reason = it },
        modifier = Modifier.testTag("wish-reason"),
        placeholder = stringResource(R.string.wish_reason_example),
        maxLength = Wish.LONGEST_REASON,
        minLines = 2,
        maxLines = 5,
        keyboardOptions = sentences,
    )
    LunaraTextField(
        label = stringResource(R.string.wish_action),
        value = action,
        onValueChange = { action = it },
        modifier = Modifier.testTag("wish-action"),
        placeholder = stringResource(R.string.wish_action_example),
        maxLength = Wish.LONGEST_ACTION,
        minLines = 2,
        maxLines = 3,
        keyboardOptions = sentences,
    )
    if (problem) ErrorText(stringResource(R.string.change_not_saved))
    Actions {
        LunaraButton(
            stringResource(R.string.save),
            { actions.saveWish(title.trim(), reason.trim(), action.trim()) },
            Modifier.testTag("wish-save"),
            ButtonKind.PRIMARY,
            enabled = enabled && Wish("", title, reason, action).isComplete,
        )
        LunaraButton(stringResource(R.string.cancel), actions::closeWish, kind = ButtonKind.QUIET)
    }
}
