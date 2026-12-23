package de.lunara.app.ui.scanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import de.lunara.app.R

/** Opens the camera for one QR code. Going back without a code reports nothing. */
@Composable
internal fun rememberQrScanner(onText: (String) -> Unit, onCameraBlocked: () -> Unit): () -> Unit {
    val currentOnText by rememberUpdatedState(onText)
    val currentOnCameraBlocked by rememberUpdatedState(onCameraBlocked)
    val prompt = stringResource(R.string.scan_prompt)
    val launcher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val text = result.contents
        when {
            text != null -> currentOnText(text)
            result.originalIntent?.getBooleanExtra(Intents.Scan.MISSING_CAMERA_PERMISSION, false) == true -> currentOnCameraBlocked()
        }
    }
    return remember(launcher, prompt) { { launcher.launch(qrScanOptions(prompt)) } }
}

internal fun qrScanOptions(prompt: String): ScanOptions = ScanOptions()
    .setCaptureActivity(LunaraCaptureActivity::class.java)
    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
    .setPrompt(prompt)
    .setBeepEnabled(false)
    .setOrientationLocked(false)
    .addExtra(Intents.Scan.SHOW_MISSING_CAMERA_PERMISSION_DIALOG, false)
