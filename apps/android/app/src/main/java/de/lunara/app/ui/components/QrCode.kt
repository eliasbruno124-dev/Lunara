package de.lunara.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import de.lunara.app.ui.theme.ControlShape

/** Black on white in both color schemes, because many scanners cannot read an inverted code. */
@Composable
internal fun QrCode(content: String, description: String, modifier: Modifier = Modifier) {
    // Without a size and a margin there is exactly one point per module.
    val modules = remember(content) { QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }
    Canvas(
        modifier
            .widthIn(max = 232.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.White, ControlShape)
            .padding(24.dp)
            .semantics {
                contentDescription = description
                role = Role.Image
            },
    ) {
        // Whole pixels, otherwise fine lines show between neighbouring modules.
        val side = (size.minDimension / modules.width).toInt().toFloat()
        val margin = (size.minDimension - side * modules.width) / 2
        for (y in 0 until modules.height) {
            for (x in 0 until modules.width) {
                if (modules[x, y]) drawRect(Color.Black, Offset(margin + x * side, margin + y * side), Size(side, side))
            }
        }
    }
}
