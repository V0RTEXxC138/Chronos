package dev.veil.launcher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** The size the whole interface is designed for: 1920x1080 at density 2. */
private const val REF_W_DP = 960f
private const val REF_H_DP = 540f

/**
 * How much to scale the interface so it fits a screen of [wDp] x [hDp] density-independent pixels.
 *
 * The design is laid out for 960x540 dp. A different screen can differ in two ways:
 *  - **Size** (a TV that runs its UI at 4K, a 720p box, a non-standard "display size" setting): the same layout would
 *    come out tiny or oversized, so everything is scaled by the ratio.
 *  - **Shape** (4:3, 16:10, 21:9...): the *smaller* of the two ratios is used, so nothing is ever cut off. The extra
 *    space (more width on a wide screen, more height on a tall one) is left to the layout, which stretches into it.
 *
 * A screen within 5% of the design size is left exactly as designed, so ordinary 16:9 TVs are unchanged.
 */
internal fun uiScale(wDp: Float, hDp: Float): Float {
    if (wDp <= 0f || hDp <= 0f) return 1f
    val s = minOf(wDp / REF_W_DP, hDp / REF_H_DP)
    return if (s in 0.95f..1.05f) 1f else s.coerceIn(0.4f, 3f)
}

/**
 * Puts everything inside it on the scale from [uiScale]. Text scales with it (the font scale is kept), so the
 * proportions of the design hold on any screen.
 */
@Composable
fun AdaptiveUi(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val base = LocalDensity.current
        val scale = uiScale(maxWidth.value, maxHeight.value)
        val density = remember(base.density, base.fontScale, scale) {
            Density(density = base.density * scale, fontScale = base.fontScale)
        }
        CompositionLocalProvider(LocalDensity provides density) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
