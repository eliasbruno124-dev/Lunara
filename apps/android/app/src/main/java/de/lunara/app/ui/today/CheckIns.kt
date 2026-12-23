package de.lunara.app.ui.today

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
import de.lunara.app.ui.components.Actions
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.Label
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraTextField
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Notice
import de.lunara.app.ui.components.Suggestions
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraType
import java.time.Duration
import java.time.Instant

private const val LONGEST_QUESTION = 240
private const val LONGEST_REPLY = 500

/** The server accepts a new question six hours after an unanswered one. */
private val AskAgainAfter: Duration = Duration.ofHours(6)

/** A short question from one person to the other, later with the answer. It disappears on its own. */
@Immutable
data class CheckIn(
    val id: String,
    val received: Boolean,
    val prompt: String,
    /** Null while nobody has answered. */
    val response: String?,
    val createdAt: Instant,
    val expiresAt: Instant,
    val answeredAt: Instant?,
)

/** A question from the partner. It waits on the today screen and expires on its own. */
@Composable
internal fun ReceivedQuestion(
    checkIn: CheckIn,
    name: String?,
    dates: DateText,
    online: Boolean,
    busy: Boolean,
    onAnswer: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (checkIn.response != null) {
        Notice(modifier.testTag("check-in-answered"), spacing = 4.dp) {
            Label(if (name == null) stringResource(R.string.your_answer) else stringResource(R.string.your_answer_to, name))
            Text(checkIn.response)
            Muted(stringResource(R.string.answer_visible_until, dates.moment(checkIn.expiresAt)), style = LunaraType.small)
        }
        return
    }
    val sender = name ?: stringResource(R.string.your_partner)
    var reply by rememberSaveable(checkIn.id) { mutableStateOf("") }
    Notice(modifier.testTag("check-in-question"), spacing = 16.dp) {
        Column {
            Label(stringResource(R.string.check_in_asks, sender))
            Text(checkIn.prompt, style = LunaraType.valueSmall)
        }
        LunaraTextField(
            label = stringResource(R.string.your_answer),
            value = reply,
            onValueChange = { reply = it },
            help = stringResource(R.string.answer_help, dates.moment(checkIn.expiresAt), sender),
            maxLength = LONGEST_REPLY,
            minLines = 2,
            maxLines = 5,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Suggestions(
            label = stringResource(R.string.quick_replies),
            texts = listOf(R.string.reply_fine, R.string.reply_rest, R.string.reply_closeness, R.string.reply_call).map { stringResource(it) },
            onSelect = { reply = it },
        )
        Actions {
            LunaraButton(
                stringResource(R.string.send_answer),
                { onAnswer(reply.trim()) },
                Modifier.testTag("check-in-send"),
                ButtonKind.PRIMARY,
                enabled = online && !busy && reply.isNotBlank(),
            )
            LunaraButton(
                stringResource(R.string.dismiss_question),
                onDismiss,
                Modifier.testTag("check-in-dismiss"),
                ButtonKind.QUIET,
                enabled = online && !busy,
            )
        }
    }
}

/** One short question at a time. The answer is only visible for a day. */
@Composable
internal fun AskQuestion(
    latest: CheckIn?,
    name: String?,
    dates: DateText,
    online: Boolean,
    busy: Boolean,
    onAsk: (String?) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
) {
    val askAgainAt = latest?.takeIf { it.response == null }?.createdAt?.plus(AskAgainAfter)?.takeIf { it > now }
    // A question that was sent is kept by the server, so the field starts empty again.
    var question by rememberSaveable(latest?.id) { mutableStateOf("") }
    val title = if (name == null) stringResource(R.string.ask_title_unnamed) else stringResource(R.string.ask_title, name)
    Column(modifier.fillMaxWidth()) {
        Label(title)
        if (latest?.response != null) {
            Column(Modifier.padding(top = 4.dp, bottom = 16.dp).testTag("check-in-answer")) {
                Text(latest.response, style = LunaraType.valueSmall)
                Muted(
                    stringResource(R.string.answered_at, latest.prompt, dates.moment(latest.answeredAt ?: latest.createdAt)),
                    style = LunaraType.small,
                )
            }
        }
        if (askAgainAt != null) {
            Muted(stringResource(R.string.ask_waiting, latest.prompt, dates.moment(askAgainAt)), Modifier.testTag("check-in-waiting"))
        } else {
            LunaraTextField(
                label = title,
                value = question,
                onValueChange = { question = it },
                showLabel = false,
                placeholder = stringResource(R.string.ask_default),
                help = stringResource(R.string.ask_help, name ?: stringResource(R.string.the_other_person)),
                maxLength = LONGEST_QUESTION,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            LunaraButton(
                stringResource(R.string.send_question),
                { onAsk(question.trim().ifEmpty { null }) },
                Modifier.padding(top = 16.dp).testTag("check-in-ask"),
                enabled = online && !busy,
            )
        }
    }
}
