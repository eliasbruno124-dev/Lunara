package de.lunara.app.ui.components

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import de.lunara.app.ui.ScreenTest
import org.junit.Test

class PrivateKeyboardTest : ScreenTest() {
    @Test
    fun keyboardsAreAskedNotToLearnWhatIsTyped() {
        show { LunaraTextField("Notes", "", {}, minLines = 3) }
        compose.onNode(hasSetTextAction()).performClick()

        compose.waitUntil(5_000) { whatTheKeyboardIsTold().imeOptions and IME_FLAG_NO_PERSONALIZED_LEARNING != 0 }
    }

    private fun whatTheKeyboardIsTold() = EditorInfo().also { compose.runOnUiThread { compose.activity.currentFocus?.onCreateInputConnection(it) } }
}
