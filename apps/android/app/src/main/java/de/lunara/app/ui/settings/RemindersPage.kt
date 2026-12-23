package de.lunara.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.core.model.UserRole
import de.lunara.app.notifications.NotificationPreferences
import de.lunara.app.ui.components.Choice
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.Notice
import de.lunara.app.ui.components.SubHeading
import de.lunara.app.ui.components.TimeField
import de.lunara.app.ui.theme.LunaraType
import java.time.LocalTime

@Immutable
data class RemindersState(
    val role: UserRole,
    val reminders: NotificationPreferences,
    /** Android asks once. After a no, only the system settings can change it. */
    val blocked: Boolean = false,
    /** For the tracking person: without an estimate there is nothing to announce. */
    val fertilityEstimated: Boolean = false,
)

interface RemindersActions {
    fun switchOn(on: Boolean)
    fun change(change: (NotificationPreferences) -> NotificationPreferences)
    fun openSystemSettings()
}

@Composable
internal fun RemindersPage(state: RemindersState, actions: RemindersActions, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val reminders = state.reminders
    SettingsPage(stringResource(R.string.settings_reminders), onBack, modifier.testTag("reminders")) {
        Switches(
            listOf(
                SwitchItem(
                    label = stringResource(R.string.reminders_on),
                    checked = reminders.master && !state.blocked,
                    help = stringResource(R.string.reminders_on_help),
                    tag = "notifications-master",
                    onChange = actions::switchOn,
                ),
            ),
        )
        if (state.blocked) {
            Notice {
                Text(stringResource(R.string.reminders_blocked))
                LunaraButton(stringResource(R.string.open_system_settings), actions::openSystemSettings)
            }
        }
        if (!reminders.master || state.blocked) return@SettingsPage
        Occasions(state, actions::change)
        Times(reminders, actions::change)
        Switches(
            listOf(
                SwitchItem(
                    label = stringResource(R.string.hide_reminders),
                    checked = reminders.hideSensitiveContent,
                    help = stringResource(R.string.hide_reminders_help),
                    tag = "notification-hide",
                ) { hide -> actions.change { it.copy(hideSensitiveContent = hide) } },
            ),
        )
    }
}

@Composable
private fun Occasions(state: RemindersState, onChange: ((NotificationPreferences) -> NotificationPreferences) -> Unit) {
    val reminders = state.reminders
    val fertilityKnown = state.role == UserRole.PARTNER || state.fertilityEstimated
    Switches(
        title = stringResource(R.string.reminder_occasions),
        items = listOf(
            SwitchItem(
                label = stringResource(R.string.remind_period),
                checked = reminders.periodTomorrow,
                help = stringResource(R.string.remind_period_help),
                tag = "notification-period-tomorrow",
            ) { on -> onChange { it.copy(periodTomorrow = on) } },
            SwitchItem(
                label = stringResource(R.string.remind_fertility),
                checked = reminders.fertileTomorrow,
                help = stringResource(if (fertilityKnown) R.string.remind_fertility_help else R.string.share_fertility_help),
                enabled = fertilityKnown || reminders.fertileTomorrow,
                tag = "notification-fertile-tomorrow",
            ) { on -> onChange { it.copy(fertileTomorrow = on) } },
            if (state.role == UserRole.TRACKER) {
                SwitchItem(
                    label = stringResource(R.string.remind_log),
                    checked = reminders.dailyLogReminder,
                    help = stringResource(R.string.remind_log_help),
                    tag = "notification-daily-log",
                ) { on -> onChange { it.copy(dailyLogReminder = on) } }
            } else {
                SwitchItem(
                    label = stringResource(R.string.remind_tip),
                    checked = reminders.partnerTip,
                    help = stringResource(R.string.remind_tip_help),
                    tag = "notification-partner-tip",
                ) { on -> onChange { it.copy(partnerTip = on) } }
            },
        ),
    )
}

@Composable
private fun Times(reminders: NotificationPreferences, onChange: ((NotificationPreferences) -> NotificationPreferences) -> Unit) {
    TimeField(
        label = stringResource(R.string.reminder_time),
        time = LocalTime.of(reminders.reminderHour, reminders.reminderMinute),
        onChange = { time -> onChange { it.copy(reminderHour = time.hour, reminderMinute = time.minute) } },
        modifier = Modifier.testTag("notification-time"),
        help = stringResource(R.string.reminder_time_help),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SubHeading(stringResource(R.string.quiet_hours))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeField(
                label = stringResource(R.string.quiet_from),
                time = LocalTime.of(reminders.quietStartHour, reminders.quietStartMinute),
                onChange = { time -> onChange { it.copy(quietStartHour = time.hour, quietStartMinute = time.minute) } },
                modifier = Modifier.testTag("notification-quiet-start"),
            )
            TimeField(
                label = stringResource(R.string.quiet_to),
                time = LocalTime.of(reminders.quietEndHour, reminders.quietEndMinute),
                onChange = { time -> onChange { it.copy(quietEndHour = time.hour, quietEndMinute = time.minute) } },
                modifier = Modifier.testTag("notification-quiet-end"),
            )
        }
        Muted(stringResource(R.string.quiet_hours_help), style = LunaraType.small)
    }
    Choice(
        label = stringResource(R.string.reminders_per_day),
        options = (1..3).map { it to it.toString() },
        selected = reminders.maxPerDay,
        onSelect = { count -> onChange { it.copy(maxPerDay = count) } },
        modifier = Modifier.testTag("notification-max-per-day"),
    )
}
