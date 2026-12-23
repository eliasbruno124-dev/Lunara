package de.lunara.app.ui.cycle

import androidx.annotation.StringRes
import de.lunara.app.R

/** A time in which earlier cycles say nothing about the next one. The server calls it `specialMode`. */
enum class LifePhase(@param:StringRes val text: Int) {
    NONE(R.string.mode_none),
    HORMONAL_CONTRACEPTION(R.string.mode_hormonal_contraception),
    PREGNANCY(R.string.mode_pregnancy),
    POSTPARTUM(R.string.mode_postpartum),
    MENOPAUSE_TRANSITION(R.string.mode_menopause_transition),
    PAUSED(R.string.mode_paused);

    companion object {
        /** A newer server may know more of them. They still switch the estimate off, just without a name. */
        fun of(value: String?): LifePhase? = entries.firstOrNull { it.name == value }
    }
}
