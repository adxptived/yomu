package app.yomu.feature.reader.manga

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CropBordersTransformationTest {
    private fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun `crops noisy black borders and mixed black-white borders without cutting content`() {
        val w = 100
        val h = 100
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                pixels[y * w + x] = when {
                    y < 20 || y >= 80 -> {
                        val n = (x * 7 + y * 13) % 16
                        rgb(n, n, n)
                    }
                    x < 15 || x >= 85 -> rgb(250, 250, 250)
                    else -> rgb(120, 100, 140)
                }
            }
        }
        // Stray bright dust speck inside top black border should not defeat border detection.
        pixels[5 * w + 50] = rgb(255, 255, 255)

        val bounds = CropBordersTransformation.findCropBounds(
            w = w,
            h = h,
            readRow = { y, buf -> System.arraycopy(pixels, y * w, buf, 0, w) },
            readCol = { x, buf -> for (y in 0 until h) buf[y] = pixels[y * w + x] },
        )
        assertNotNull(bounds)
        val cw = bounds!![2]
        val ch = bounds[3]
        assertTrue(cw in 66..74, "Expected width ~70, got $cw")
        assertTrue(ch in 56..64, "Expected height ~60, got $ch")
    }

    @Test
    fun `preserves full-bleed dark page without over-cropping`() {
        val w = 100
        val h = 100
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val isArt = (x + y) % 5 == 0
                pixels[y * w + x] = if (isArt) rgb(180, 180, 180) else rgb(10, 10, 10)
            }
        }
        val bounds = CropBordersTransformation.findCropBounds(
            w = w,
            h = h,
            readRow = { y, buf -> System.arraycopy(pixels, y * w, buf, 0, w) },
            readCol = { x, buf -> for (y in 0 until h) buf[y] = pixels[y * w + x] },
        )
        assertNull(bounds)
    }
}
