package de.lunara.app.ui.settings

import androidx.annotation.StringRes
import de.lunara.app.R
import de.lunara.app.core.model.UserRole

enum class SettingsSection(@param:StringRes val title: Int, @param:StringRes val summary: Int) {
    CYCLE(R.string.settings_cycle, R.string.settings_cycle_summary),
    PARTNER(R.string.settings_partner, R.string.settings_partner_summary),
    SHARED_WITH_ME(R.string.settings_shared, R.string.settings_shared_summary),
    WISHES(R.string.settings_wishes, R.string.settings_wishes_summary),
    REMINDERS(R.string.settings_reminders, R.string.settings_reminders_summary),
    DATA(R.string.settings_data, R.string.settings_data_transfer),
    DATA_ON_DEVICE(R.string.settings_data, R.string.settings_data_backup),
    DISPLAY(R.string.settings_display, R.string.settings_display_options),
    ACCOUNT(R.string.settings_account, R.string.settings_account_summary),
    ABOUT(R.string.settings_about, R.string.settings_about_contents);

    companion object {
        /** Only what this person can use. Without a server there is no partner and no account. */
        fun available(role: UserRole, withServer: Boolean): List<SettingsSection> = when {
            role == UserRole.PARTNER -> listOf(SHARED_WITH_ME, REMINDERS, DISPLAY, ACCOUNT, ABOUT)
            withServer -> listOf(CYCLE, PARTNER, WISHES, REMINDERS, DATA, DISPLAY, ACCOUNT, ABOUT)
            else -> listOf(CYCLE, REMINDERS, DATA_ON_DEVICE, DISPLAY, ABOUT)
        }
    }
}
