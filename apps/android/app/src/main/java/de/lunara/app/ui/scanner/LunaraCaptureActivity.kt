package de.lunara.app.ui.scanner

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import de.lunara.app.R
import de.lunara.app.core.locale.AppLanguage

class LunaraCaptureActivity : CaptureActivity(), DecoratedBarcodeView.TorchListener {
    private lateinit var scanner: DecoratedBarcodeView
    private lateinit var light: ImageButton

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        // An invitation is as good as a password until somebody has used it.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        super.onCreate(savedInstanceState)
    }

    override fun initializeContent(): DecoratedBarcodeView {
        setContentView(R.layout.activity_lunara_scanner)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.scanner_root)) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        findViewById<View>(R.id.scanner_close).setOnClickListener { finish() }
        scanner = findViewById(R.id.zxing_barcode_scanner)
        scanner.setTorchListener(this)
        light = findViewById(R.id.scanner_light)
        light.isVisible = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        light.setOnClickListener { if (light.isActivated) scanner.setTorchOff() else scanner.setTorchOn() }
        return scanner
    }

    override fun onTorchOn() = showLight(on = true)

    override fun onTorchOff() = showLight(on = false)

    private fun showLight(on: Boolean) {
        light.isActivated = on
        light.contentDescription = getString(if (on) R.string.light_off else R.string.light_on)
    }
}
