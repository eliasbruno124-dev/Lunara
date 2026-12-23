package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.remote.dto.CarePreferencesDto
import de.lunara.app.data.remote.dto.PersonalTipDto
import de.lunara.app.data.repository.SessionBinding
import de.lunara.app.data.repository.WishesRepository
import de.lunara.app.data.repository.with
import de.lunara.app.ui.settings.Care
import de.lunara.app.ui.settings.Remote
import de.lunara.app.ui.settings.Wish
import de.lunara.app.ui.settings.WishesActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The form for a wish. It stays open until the server has the wish. */
data class WishForm(val open: Boolean = false, val failed: Boolean = false)

/** What the tracking person would like to get from a tip. */
class WishList(
    private val owner: SessionBinding,
    private val repository: WishesRepository,
    private val scope: CoroutineScope,
    private val messages: Messages,
) : WishesActions {
    private val answers = ServerValue { repository.care(owner) }
    private val ownWishes = ServerValue { repository.wishes(owner).map { it.toWish() } }
    val care: StateFlow<Remote<CarePreferencesDto>> = answers.state
    val wishes: StateFlow<Remote<List<Wish>>> = ownWishes.state

    private val _form = MutableStateFlow(WishForm())
    val form: StateFlow<WishForm> = _form.asStateFlow()

    suspend fun refresh(): Unit = coroutineScope {
        launch { answers.refresh() }
        launch { ownWishes.refresh() }
    }

    override fun reload() {
        scope.launch { refresh() }
    }

    override fun change(care: Care, liked: Boolean) {
        val change = care.change(liked)
        scope.attempt({ messages.show(R.string.change_not_saved) }) {
            answers.change({ it.with(change) }) { _, _ -> repository.changeCare(owner, change) }
        }
    }

    override fun startWish() {
        _form.value = WishForm(open = true)
    }

    override fun closeWish() {
        if (!wishes.value.saving) _form.value = WishForm()
    }

    override fun saveWish(title: String, reason: String, action: String) {
        _form.value = WishForm(open = true)
        scope.attempt({ _form.value = WishForm(open = true, failed = true) }) {
            // It joins the list with the answer. Until then the form shows what is going on.
            ownWishes.change({ it }) { before, _ -> before + repository.addWish(owner, title, reason, action).toWish() }
            _form.value = WishForm()
            messages.show(R.string.wish_saved)
        }
    }

    override fun removeWish(id: String) {
        scope.attempt({ messages.show(R.string.change_not_saved) }) {
            ownWishes.change({ wishes -> wishes.filterNot { it.id == id } }) { _, after ->
                repository.removeWish(owner, id)
                after
            }
            messages.show(R.string.wish_removed)
        }
    }
}

/** The app sends the same words for both languages. */
private fun PersonalTipDto.toWish() = Wish(id, titleDe, bodyDe, callToActionDe)
