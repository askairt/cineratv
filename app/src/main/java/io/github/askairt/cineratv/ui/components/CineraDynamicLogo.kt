package io.github.askairt.cineratv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.OutfitFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber

/**
 * Dynamic, theme-reactive Aperture C brand emblem for [TvCinemaNavRail].
 *
 * Reads live [CineraActiveTokens] ([ProjectorAmber], [AlabasterText],
 * [CinemaSurfaceElevated]), so switching between the 6 curated palettes,
 * Material You Dynamic Color (Android 12+), or Light/Dark mode repaints
 * the in-app logo smoothly without any static raster asset.
 */
@Composable
fun CineraDynamicLogoHeader(
  expanded: Boolean,
  modifier: Modifier = Modifier,
  badgeSize: Dp = 38.dp
) {
  val accentColor by animateColorAsState(
    targetValue = ProjectorAmber,
    animationSpec = tween(durationMillis = 300),
    label = "cinera_logo_accent"
  )
  val inkColor by animateColorAsState(
    targetValue = AlabasterText,
    animationSpec = tween(durationMillis = 300),
    label = "cinera_logo_ink"
  )
  val containerColor by animateColorAsState(
    targetValue = CinemaSurfaceElevated,
    animationSpec = tween(durationMillis = 300),
    label = "cinera_logo_container"
  )

  Row(
    modifier = modifier
      .padding(horizontal = if (expanded) 4.dp else 0.dp, vertical = 4.dp)
      .semantics { contentDescription = "Cinera TV Logo" },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Surface(
      modifier = Modifier.size(badgeSize),
      shape = RoundedCornerShape(10.dp),
      color = containerColor,
      border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f))
    ) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .padding(7.dp)
      ) {
        val strokePx = size.minDimension * 0.165f
        val inset = strokePx / 2f

        // 272-degree geometric C lens ring
        drawArc(
          color = accentColor,
          startAngle = 44f,
          sweepAngle = 272f,
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = Size(size.width - strokePx, size.height - strokePx),
          style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )

        // Nested optical-center Play triangle
        val cx = size.width * 0.56f
        val cy = size.height * 0.50f
        val r = size.minDimension * 0.21f
        val playPath = Path().apply {
          moveTo(cx - r * 0.62f, cy - r * 0.88f)
          lineTo(cx + r * 1.04f, cy)
          lineTo(cx - r * 0.62f, cy + r * 0.88f)
          close()
        }
        drawPath(path = playPath, color = inkColor, style = Fill)
      }
    }

    AnimatedVisibility(
      visible = expanded,
      enter = fadeIn(tween(180)) + expandHorizontally(tween(200)),
      exit = fadeOut(tween(120)) + shrinkHorizontally(tween(180))
    ) {
      Column {
        Text(
          text = "CINERA",
          fontFamily = OutfitFontFamily,
          style = MaterialTheme.typography.titleSmall,
          letterSpacing = 1.6.sp,
          color = inkColor,
          maxLines = 1
        )
        Text(
          text = "CINEMA",
          fontFamily = JetBrainsMonoFontFamily,
          style = MaterialTheme.typography.labelSmall,
          fontSize = 8.5.sp,
          letterSpacing = 1.2.sp,
          color = accentColor,
          maxLines = 1
        )
      }
    }
  }
}
