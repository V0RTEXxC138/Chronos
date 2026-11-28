package dev.veil.launcher

import dev.veil.launcher.ui.uiScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveScaleTest {
    @Test fun designSizeIsUntouched() {
        assertEquals(1f, uiScale(960f, 540f), 0f)
        assertEquals(1f, uiScale(980f, 548f), 0f) // within 5%
    }

    @Test fun smallerOrBiggerSameShapeScalesProportionally() {
        assertEquals(1.333f, uiScale(1280f, 720f), 0.01f) // 4K TV running the UI at density 3
        assertEquals(2f, uiScale(1920f, 1080f), 0.01f)    // 4K TV running the UI at density 2
        assertEquals(0.75f, uiScale(720f, 405f), 0.01f)
    }

    @Test fun otherShapesNeverCutOffContent() {
        // 4:3: limited by width, so the content is 960 dp wide and gets extra height.
        val s43 = uiScale(1024f, 768f)
        assertTrue(1024f / s43 <= 960f + 1f)
        // 21:9 ultrawide: limited by height, so the content is 540 dp tall and gets extra width.
        val s219 = uiScale(1260f, 540f)
        assertEquals(1f, s219, 0f)
        assertTrue(1260f / s219 > 960f)
    }

    @Test fun absurdSizesAreClamped() {
        assertEquals(0.4f, uiScale(100f, 100f), 0f)
        assertEquals(3f, uiScale(9000f, 9000f), 0f)
        assertEquals(1f, uiScale(0f, 0f), 0f)
    }
}
