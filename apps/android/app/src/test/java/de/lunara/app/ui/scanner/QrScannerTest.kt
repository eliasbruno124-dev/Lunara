package de.lunara.app.ui.scanner

import com.google.zxing.client.android.Intents
import org.junit.Assert.assertEquals
import org.junit.Test

class QrScannerTest {
    @Test
    fun `the scanner is part of Lunara, turns with the device and stays silent`() {
        val options = qrScanOptions("Hold the code inside the frame")

        assertEquals(LunaraCaptureActivity::class.java, options.captureActivity)
        assertEquals("Hold the code inside the frame", options.moreExtras[Intents.Scan.PROMPT_MESSAGE])
        assertEquals(false, options.moreExtras[Intents.Scan.ORIENTATION_LOCKED])
        assertEquals(false, options.moreExtras[Intents.Scan.BEEP_ENABLED])
    }

    @Test
    fun `a blocked camera is explained by Lunara, not by a dialog of the library`() {
        val extras = qrScanOptions("").moreExtras

        assertEquals(false, extras[Intents.Scan.SHOW_MISSING_CAMERA_PERMISSION_DIALOG])
        assertEquals(null, extras[Intents.Scan.MISSING_CAMERA_PERMISSION_DIALOG_MESSAGE])
    }
}
