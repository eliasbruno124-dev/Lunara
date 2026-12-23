package de.lunara.app.ui.main

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.lunara.app.R
import de.lunara.app.ui.scanner.rememberQrScanner
import de.lunara.app.ui.settings.InvitationPlatform
import kotlinx.coroutines.flow.collectLatest

/** Runs [work] as long as somebody can see this screen, and again when they come back to it. */
@Composable
internal fun WhileVisible(vararg keys: Any?, work: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, *keys) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { work() } }
}

/** A new message replaces the one before it. What can be taken back stays a little longer. */
@Composable
internal fun rememberToasts(messages: Messages): SnackbarHostState {
    val toasts = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val undo = stringResource(R.string.undo)
    LaunchedEffect(messages, resources) {
        messages.all.collectLatest { message ->
            val text = message.inWords(resources)
            if (message.undo == null) {
                toasts.showSnackbar(text, duration = SnackbarDuration.Short)
            } else if (toasts.showSnackbar(text, undo, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                message.undo.invoke()
            }
        }
    }
    return toasts
}

/** Hands an address to the browser. */
@Composable
internal fun rememberLinks(messages: Messages): (String) -> Unit {
    val context = LocalContext.current
    return remember(context, messages) { { address -> context.open(Intent(Intent.ACTION_VIEW, address.toUri()), messages) } }
}

internal fun Context.open(intent: Intent, messages: Messages) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        messages.show(R.string.link_not_opened)
    }
}

@Composable
internal fun rememberInvitationPlatform(invitations: Invitations, messages: Messages): InvitationPlatform {
    val context = LocalContext.current
    val title = stringResource(R.string.invite_share_text)
    val scan = rememberQrScanner(invitations::enterCode, onCameraBlocked = { messages.show(R.string.camera_blocked) })
    return remember(context, title, scan, messages) {
        InvitationPlatform(
            share = { link -> context.open(Intent.createChooser(link.asText(title), null), messages) },
            copy = { code -> context.copy(code, messages) },
            scan = scan,
        )
    }
}

private fun String.asText(title: String): Intent =
    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TITLE, title).putExtra(Intent.EXTRA_TEXT, this)

/** Whoever has the code can take the place of the partner, so the clipboard must not show it around. */
private fun Context.copy(code: String, messages: Messages) {
    val clip = ClipData.newPlainText(getString(R.string.invitation_code), code)
    clip.description.extras = PersistableBundle().apply { putBoolean(SENSITIVE, true) }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    // Newer versions of Android say so themselves.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) messages.show(R.string.copied)
}

/** The same as [ClipDescription.EXTRA_IS_SENSITIVE], which has a name only since Android 13. */
private const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
