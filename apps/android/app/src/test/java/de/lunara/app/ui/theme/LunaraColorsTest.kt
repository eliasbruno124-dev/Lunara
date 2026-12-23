package de.lunara.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test

class LunaraColorsTest {
    private val palettes = mapOf("light" to LightColors, "dark" to DarkColors)

    @Test
    fun `text can be read on every surface it appears on`() = palettes.forEach { (name, colors) ->
        with(colors) {
            for (surface in listOf(paper, raised)) for (text in listOf(ink, inkSoft, inkFaint, alert)) assertContrast(name, text, surface, 4.5)
            for (text in listOf(ink, inkSoft)) assertContrast(name, text, well, 4.5)
            assertContrast(name, onInk, ink, 4.5)
            assertContrast(name, onPeriod, period, 4.5)
            assertContrast(name, alert, alertWell, 4.5)
            assertContrast(name, ink, periodSoft, 4.5)
        }
    }

    @Test
    fun `marks and controls stand out from what is behind them`() = palettes.forEach { (name, colors) ->
        with(colors) { for (surface in listOf(paper, raised)) for (mark in listOf(period, fertile, edge)) assertContrast(name, mark, surface, 3.0) }
    }

    private fun assertContrast(palette: String, front: Color, back: Color, atLeast: Double) {
        val (lighter, darker) = listOf(front.luminance(), back.luminance()).sortedDescending()
        val contrast = (lighter + 0.05) / (darker + 0.05)
        assertTrue("$palette: ${front.hex()} on ${back.hex()} has only %.2f:1".format(contrast), contrast >= atLeast)
    }

    private fun Color.hex(): String = "#%06X".format(toArgb() and 0xFFFFFF)
}
