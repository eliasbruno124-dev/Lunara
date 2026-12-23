package de.lunara.app.ui.scanner

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import com.journeyapps.barcodescanner.ViewfinderView

private const val OUTSIDE = 0x99000000.toInt()

/** Darkens everything the scanner does not read and marks the four corners. No moving laser. */
class ScannerFrameView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewfinderView(context, attrs) {
    private val density = resources.displayMetrics.density
    private val frame = RectF()
    private val outline = Path()
    private val corners = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }

    override fun onDraw(canvas: Canvas) {
        refreshSizes()
        frame.set(framingRect ?: return)
        val radius = 16 * density
        val arm = 24 * density

        outline.rewind()
        outline.addRoundRect(frame, radius, radius, Path.Direction.CW)
        canvas.withSave {
            clipOutPath(outline)
            drawColor(OUTSIDE)
        }

        outline.rewind()
        outline.moveTo(frame.left, frame.top + radius + arm)
        outline.lineTo(frame.left, frame.top + radius)
        outline.arcTo(frame.left, frame.top, frame.left + 2 * radius, frame.top + 2 * radius, 180f, 90f, false)
        outline.rLineTo(arm, 0f)
        repeat(4) { quarter ->
            canvas.withRotation(90f * quarter, frame.centerX(), frame.centerY()) { drawPath(outline, corners) }
        }
    }
}
