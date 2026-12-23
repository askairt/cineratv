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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaSurface

/**
 * Editorial TV / D-Pad focus indicator with zero neon bloom or colored shadow.
 * Draws a crisp 2dp outer ring separated from the content by a 2dp canvas gap
 * and applies a restrained 1.04f spring lift.
 *
 * By default an unfocused surface keeps a 1dp hairline border. Navigation
 * items pass [unfocusedHairline] = false so no box/rectangle is drawn around
 * inactive icons — the highlight only exists for the active or focused item.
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
    .then(
      when {
        focused -> Modifier
          .border(2.dp, ringColor, shape)
          .padding(2.dp)
          .border(2.dp, gapColor, shape)
        unfocusedHairline -> Modifier.border(1.dp, AlabasterText.copy(alpha = 0.08f), shape)
        else -> Modifier
      }
    )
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
