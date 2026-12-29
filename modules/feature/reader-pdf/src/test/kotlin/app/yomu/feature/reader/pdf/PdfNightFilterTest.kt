package app.yomu.feature.reader.pdf

import androidx.compose.ui.graphics.ColorMatrix
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PdfNightFilterTest {
    private fun applyMatrix(m: ColorMatrix, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val v = m.values
        val nr = (v[0] * r + v[1] * g + v[2] * b + v[4]).coerceIn(0f, 255f)
        val ng = (v[5] * r + v[6] * g + v[7] * b + v[9]).coerceIn(0f, 255f)
        val nb = (v[10] * r + v[11] * g + v[12] * b + v[14]).coerceIn(0f, 255f)
        return Triple(nr, ng, nb)
    }

    @Test
    fun whitePaperMapsToSoftDarkBackground() {
        val m = buildPdfColorMatrix(night = true, contrast = 1f, grayscale = false)
        val (r, g, b) = applyMatrix(m, 255f, 255f, 255f)
        assertEquals(18f, r, 1f)
        assertEquals(18f, g, 1f)
        assertEquals(18f, b, 1f)
    }

    @Test
    fun blackInkMapsToReadableOffWhite() {
        val m = buildPdfColorMatrix(night = true, contrast = 1f, grayscale = false)
        val (r, g, b) = applyMatrix(m, 0f, 0f, 0f)
        assertEquals(220f, r, 1f)
        assertEquals(220f, g, 1f)
        assertEquals(220f, b, 1f)
    }

    @Test
    fun primaryColorsPreserveTheirHueInsteadOfTurningNegative() {
        val m = buildPdfColorMatrix(night = true, contrast = 1f, grayscale = false)

        val (rr, rg, rb) = applyMatrix(m, 255f, 0f, 0f)
        assertTrue(rr > rg && rr > rb, "Red should stay red-dominant, got ($rr, $rg, $rb)")

        val (gr, gg, gb) = applyMatrix(m, 0f, 200f, 0f)
        assertTrue(gg > gr && gg > gb, "Green should stay green-dominant, got ($gr, $gg, $gb)")

        val (br, bg, bb) = applyMatrix(m, 0f, 0f, 255f)
        assertTrue(bb > br && bb > bg, "Blue should stay blue-dominant, got ($br, $bg, $bb)")
    }

    @Test
    fun grayscaleNightModeProducesNeutralOutput() {
        val m = buildPdfColorMatrix(night = true, contrast = 1f, grayscale = true)
        val (r, g, b) = applyMatrix(m, 200f, 80f, 40f)
        assertEquals(r, g, 1f)
        assertEquals(g, b, 1f)
    }
}
