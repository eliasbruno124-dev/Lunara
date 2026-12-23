package de.lunara.app.ui.main

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lunara.app.R
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.repository.ChosenFiles
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.notifications.NotificationPreferences
import de.lunara.app.ui.settings.ColorScheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.time.LocalDate
import javax.inject.Inject

/** Keeps what belongs to the signed-in person while screens come and go, and lets go of it when they sign out. */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val preferences: AppPreferences,
    accounts: AccountFactory,
    private val files: ChosenFiles,
) : ViewModel() {
    val messages = Messages()
    val visits = Visits(onLateFile = ::giveUp)
    val day: StateFlow<LocalDate> =
        currentDay().stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), LocalDate.now())

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.state.map(SessionBinding::of).distinctUntilChanged().collectLatest { owner ->
                _account.value = null
                if (owner == null) return@collectLatest
                supervisorScope {
                    _account.value = accounts.open(owner, this, messages, visits, day)
                    awaitCancellation()
                }
            }
        }
    }

    fun leaveEndOpen(periodId: String) = withOwner { preferences.leaveEndOpen(it.userId, periodId) }

    fun changeReminders(change: (NotificationPreferences) -> NotificationPreferences) =
        withOwner { preferences.changeReminders(it.userId, change) }

    fun useColors(colors: ColorScheme) {
        viewModelScope.launch { preferences.setTheme(useSystem = colors == ColorScheme.SYSTEM, dark = colors == ColorScheme.DARK) }
    }

    fun blockScreenshots(blocked: Boolean) {
        viewModelScope.launch { preferences.setPrivacyMode(blocked) }
    }

    /** Lunara was ended while somebody chose where a file goes. It exists, but what belongs in it is gone. */
    private fun giveUp(file: Uri) {
        viewModelScope.launch {
            files.deleteIfEmpty(file)
            messages.show(R.string.file_interrupted)
        }
    }

    private fun withOwner(work: suspend (SessionBinding) -> Unit) {
        val owner = _account.value?.owner ?: return
        viewModelScope.launch { work(owner) }
    }
}
