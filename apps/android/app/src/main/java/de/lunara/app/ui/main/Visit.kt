package de.lunara.app.ui.main

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel

/**
 * Something that happens in another app, such as choosing a file or signing in. Whoever needs it just
 * waits for the answer. If Android ends Lunara meanwhile, nobody waits any more when the answer comes.
 *
 * @param onLate gets an answer that nobody waits for.
 */
class Visit<I, O>(private val onLate: (O) -> Unit = {}) {
    private val requests = Channel<I>(Channel.CONFLATED)
    private var answer: CompletableDeferred<O>? = null

    /** Throws if no app on this device can do it. */
    suspend fun go(request: I): O {
        val expected = CompletableDeferred<O>()
        answer?.cancel()
        answer = expected
        try {
            requests.send(request)
            return expected.await()
        } finally {
            if (answer === expected) answer = null
        }
    }

    internal suspend fun serve(open: (I) -> Unit) {
        for (request in requests) {
            try {
                open(request)
            } catch (missing: ActivityNotFoundException) {
                answer?.completeExceptionally(missing)
            }
        }
    }

    internal fun back(result: O) {
        if (answer?.complete(result) != true) onLate(result)
    }
}

class NewFile(val name: String, val mimeType: String)

/** Android often does not know the type of a file that came from somewhere else. What it is shows when it is read. */
internal val ANY_FILE = arrayOf("*/*")

/**
 * The other apps a signed-in person may need.
 *
 * @param onLateFile gets a new file that nobody is going to write any more.
 */
class Visits(onLateFile: (Uri) -> Unit) {
    val browser = Visit<Intent, ActivityResult>()

    /** Null if somebody changed their mind. */
    val newFile = Visit<NewFile, Uri?>(onLate = { file -> file?.let(onLateFile) })
    val existingFile = Visit<Array<String>, Uri?>()
}

/** Has to stay on screen while the other app is open. */
@Composable
internal fun OpenVisits(visits: Visits) {
    Open(visits.browser, remember { StartActivityForResult() })
    Open(visits.newFile, remember { CreateFile() })
    Open(visits.existingFile, remember { OpenDocument() })
}

@Composable
private fun <I, O> Open(visit: Visit<I, O>, contract: ActivityResultContract<I, O>) {
    val launcher = rememberLauncherForActivityResult(contract, visit::back)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(visit, launcher, owner) {
        // Android does not let an app open another one from the background.
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { visit.serve { launcher.launch(it) } }
    }
}

/** [CreateDocument] knows only one kind of file. */
private class CreateFile : ActivityResultContract<NewFile, Uri?>() {
    override fun createIntent(context: Context, input: NewFile): Intent =
        CreateDocument(input.mimeType).createIntent(context, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = CreateDocument("*/*").parseResult(resultCode, intent)
}
