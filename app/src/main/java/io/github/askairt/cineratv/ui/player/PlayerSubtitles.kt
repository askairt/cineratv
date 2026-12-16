package io.github.askairt.cineratv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Draws active subtitle cues in a Compose overlay instead of Media3's own
 * SubtitleView. PlayerView scales its subtitle view together with the video in
 * Fill (zoom) mode, which cropped captions; a sibling overlay is unaffected and
 * also lets the user pick colour, size and background.
 */
@Composable
fun PlayerSubtitleOverlay(
  cues: List<String>,
  style: SubtitleStyle,
  modifier: Modifier = Modifier,
  bottomPadding: Dp = 26.dp
) {
  if (cues.isEmpty()) return

  val hasBackground = style.background.alpha > 0f
  val shape = RoundedCornerShape(8.dp)
  val background = if (hasBackground) {
    Color.Black.copy(alpha = style.background.alpha)
  } else {
    Color.Transparent
  }

  Box(
    modifier = modifier
      .padding(horizontal = 28.dp)
      .padding(bottom = bottomPadding),
    contentAlignment = Alignment.BottomCenter
  ) {
    Text(
      text = cues.joinToString("\n"),
      style = TextStyle(
        color = style.color.value,
        fontSize = style.size.fontSizeSp.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = (style.size.fontSizeSp * 1.28f).sp,
        textAlign = TextAlign.Center,
        shadow = if (hasBackground) {
          null
        } else {
          Shadow(
            color = Color.Black,
            offset = Offset(0f, 2f),
            blurRadius = 5f
          )
        }
      ),
      modifier = Modifier
        .background(background, shape)
        .padding(
          horizontal = if (hasBackground) 12.dp else 2.dp,
          vertical = if (hasBackground) 5.dp else 0.dp
        )
        .widthIn(max = 820.dp)
        .testTag("player_subtitle_overlay")
    )
  }
}
