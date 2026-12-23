package io.github.askairt.cineratv.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaSurface

/**
 * Zero-jitter Editorial TV / D-Pad focus indicator with zero neon bloom.
 *
 * Unlike conditional `.padding(2.dp)`, both rings are drawn in [drawWithContent]
 * so the child's measured size never shrinks or reflows on focus transitions.
 */
fun Modifier.editorialDoubleRing(
  focused: Boolean,
  shape: Shape = RoundedCornerShape(10.dp),
  ringColor: Color = AlabasterText,
  gapColor: Color = CinemaObsidian,
  scaleOnFocus: Float = 1.04f,
  unfocusedHairline: Boolean = true
): Modifier = composed {
  val scale by animateFloatAsState(
    targetValue = if (focused) scaleOnFocus else 1.0f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMediumLow
    ),
    label = "editorial_focus_scale"
  )

  this
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .drawWithContent {
      drawContent()
      when {
        focused -> {
          val outerStroke = 2.dp.toPx()
          val gapStroke = 2.dp.toPx()

          // Inner canvas-colored separation gap
          inset(outerStroke + gapStroke / 2f) {
            val gapOutline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
              outline = gapOutline,
              color = gapColor,
              style = Stroke(width = gapStroke)
            )
          }

          // Crisp outer editorial ring
          inset(outerStroke / 2f) {
            val outerOutline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
              outline = outerOutline,
              color = ringColor,
              style = Stroke(width = outerStroke)
            )
          }
        }
        unfocusedHairline -> {
          val stroke = 1.dp.toPx()
          inset(stroke / 2f) {
            val hairlineOutline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
              outline = hairlineOutline,
              color = AlabasterText.copy(alpha = 0.08f),
              style = Stroke(width = stroke)
            )
          }
        }
      }
    }
}

@Composable
fun EditorialHairlinePill(
  modifier: Modifier = Modifier,
  backgroundColor: Color = CinemaSurface.copy(alpha = 0.84f),
  horizontalPadding: Dp = 10.dp,
  verticalPadding: Dp = 4.dp,
  content: @Composable BoxScope.() -> Unit
) {
  val pillShape = RoundedCornerShape(999.dp)
  Box(
    modifier = modifier
      .clip(pillShape)
      .background(backgroundColor)
      .border(1.dp, AlabasterText.copy(alpha = 0.10f), pillShape)
      .padding(horizontal = horizontalPadding, vertical = verticalPadding),
    content = content
  )
}
