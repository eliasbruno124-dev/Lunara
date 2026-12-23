package de.lunara.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lunara.app.data.preferences.AppPreferences
import de.lunara.app.data.preferences.AppPreferencesState
import de.lunara.app.data.repository.AccountRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class Erasure { NONE, RUNNING, FAILED }

/** What the app has to know before it can show anything, and how everything on this device gets erased. */
@HiltViewModel
class RootViewModel @Inject constructor(
    preferences: AppPreferences,
    private val account: AccountRepository,
) : ViewModel() {
    /** Null until they are read. */
    val preferences: StateFlow<AppPreferencesState?> =
        preferences.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _erasure = MutableStateFlow(Erasure.NONE)
    val erasure: StateFlow<Erasure> = _erasure.asStateFlow()

    /** Signs out as well. Without an account it takes everything back to the first start. */
    fun eraseDevice() {
        if (_erasure.value == Erasure.RUNNING) return
        _erasure.value = Erasure.RUNNING
        viewModelScope.launch {
            _erasure.value = runCatching { account.eraseLocalAccount() }.fold({ Erasure.NONE }, { Erasure.FAILED })
        }
    }

    fun acceptFailure() {
        _erasure.value = Erasure.NONE
    }
}
