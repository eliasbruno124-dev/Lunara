@file:OptIn(ExperimentalComposeUiApi::class)

package de.lunara.app.ui.components

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Keyboards remember what somebody types and suggest it again in other apps. They are asked not to do that
 * with the fields in here, but it is up to them.
 */
@Composable
internal fun PrivateKeyboard(content: @Composable () -> Unit) = InterceptPlatformTextInput(withoutLearning, content)

private val withoutLearning = PlatformTextInputInterceptor { request, next -> next.startInputMethod(WithoutLearning(request)) }

private class WithoutLearning(private val request: PlatformTextInputMethodRequest) : PlatformTextInputMethodRequest {
    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
        val connection = request.createInputConnection(outAttributes)
        outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        return connection
    }
}
