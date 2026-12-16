package io.github.askairt.cineratv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Screen tier the UI is currently drawn at.
 *
 * The app was designed against a TV: 48dp buttons, 40sp display type and a
 * 680dp two-pane breakpoint. On a 360dp phone in portrait all of that is
 * proportionally too large, and rows of buttons run off the edge. Rather than
 * hand-tuning every screen, the theme shrinks the whole dp grid a notch on
 * phones, so spacing, icons and controls all come down together and keep their
 * relative proportions.
 */
enum class ScreenTier(val dpScale: Float, val textScale: Float) {
  /** TV, tablet, phone in landscape. Nothing is scaled. */
  WIDE(dpScale = 1f, textScale = 1f),

  /** Large phone (>= 420dp wide). */
  LARGE_PHONE(dpScale = 0.96f, textScale = 1f),

  /** The common 360-419dp phone. */
  PHONE(dpScale = 0.90f, textScale = 0.96f),

  /** 320-359dp phones, where the old layout overflowed the most. */
  SMALL_PHONE(dpScale = 0.86f, textScale = 0.93f)
}

/**
 * Metrics resolved once per configuration change and handed down the tree.
 *
 * [widthDp] is the *real* screen width, not the scaled one, so breakpoints stay
 * stable: `isWideLayout` must not flip just because the phone tier shrank dp.
 */
data class UiMetrics(
  val tier: ScreenTier,
  val widthDp: Int
) {
  val isCompact: Boolean get() = tier != ScreenTier.WIDE
  val isSmallPhone: Boolean get() = tier == ScreenTier.SMALL_PHONE
}

val LocalUiMetrics = staticCompositionLocalOf {
  UiMetrics(tier = ScreenTier.WIDE, widthDp = 1280)
}

@Composable
fun rememberUiMetrics(): UiMetrics {
  val configuration = LocalConfiguration.current
  return remember(configuration.screenWidthDp) {
    val width = configuration.screenWidthDp
    val tier = when {
      width >= 680 -> ScreenTier.WIDE
      width >= 420 -> ScreenTier.LARGE_PHONE
      width >= 360 -> ScreenTier.PHONE
      else -> ScreenTier.SMALL_PHONE
    }
    UiMetrics(tier = tier, widthDp = width)
  }
}

/**
 * Provides the scaled density plus the metrics themselves.
 *
 * Two scales are applied independently: [ScreenTier.dpScale] shrinks every dp in
 * the tree, while the font scale is adjusted so text only shrinks by
 * [ScreenTier.textScale]. Text is deliberately shrunk less than the layout — a
 * 10% smaller button reads fine, 10% smaller body copy starts to hurt.
 */
@Composable
fun ProvideResponsiveMetrics(
  metrics: UiMetrics = rememberUiMetrics(),
  content: @Composable () -> Unit
) {
  val base = LocalDensity.current

  // Never fight an accessibility font scale the user set on purpose: if text is
  // already enlarged, keep text at that size and only compact the layout.
  val effectiveTextScale = if (base.fontScale > 1.15f) 1f else metrics.tier.textScale

  val scaled = remember(base, metrics.tier) {
    Density(
      density = base.density * metrics.tier.dpScale,
      fontScale = base.fontScale * (effectiveTextScale / metrics.tier.dpScale)
    )
  }

  CompositionLocalProvider(
    LocalDensity provides scaled,
    LocalUiMetrics provides metrics,
    content = content
  )
}

/** True on phone tiers, for components that need to tighten padding by hand. */
@Composable
fun isCompactUi(): Boolean = LocalUiMetrics.current.isCompact

/** The theme's typography, resolved without pulling in the whole MaterialTheme. */
@Composable
internal fun currentTypography() = MaterialTheme.typography
