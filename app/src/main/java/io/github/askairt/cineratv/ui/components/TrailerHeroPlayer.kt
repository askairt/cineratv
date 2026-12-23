package io.github.askairt.cineratv.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import kotlinx.coroutines.delay

/**
 * Immersive Detail-screen backdrop that automatically transitions into a muted
 * looping Media3 trailer preview after a 1500ms editorial dwell.
 *
 * Falls back gracefully to a subtle Ken Burns backdrop animation when no
 * trailer stream is available or when [shouldPlay] becomes false (e.g., user
 * scrolled past 35% of the hero or opened the stream picker sheet).
 */
@OptIn(UnstableApi::class)
@Composable
fun TrailerHeroBackdrop(
  backdropUrl: String?,
  trailerStreamUrl: String?,
  shouldPlay: Boolean,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  var isMuted by remember { mutableStateOf(true) }
  var dwellElapsed by remember(trailerStreamUrl) { mutableStateOf(false) }
  var firstFrameReady by remember(trailerStreamUrl) { mutableStateOf(false) }

  LaunchedEffect(trailerStreamUrl, shouldPlay) {
    if (!trailerStreamUrl.isNullOrBlank() && shouldPlay) {
      delay(1500L)
      dwellElapsed = true
    } else {
      dwellElapsed = false
    }
  }

  val exoPlayer = remember(trailerStreamUrl) {
    if (trailerStreamUrl.isNullOrBlank()) {
      null
    } else {
      ExoPlayer.Builder(context).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
        volume = 0f
        setMediaItem(MediaItem.fromUri(trailerStreamUrl))
        prepare()
        addListener(object : Player.Listener {
          override fun onRenderedFirstFrame() {
            firstFrameReady = true
          }
        })
      }
    }
  }

  LaunchedEffect(exoPlayer, dwellElapsed, shouldPlay, isMuted) {
    exoPlayer?.apply {
      volume = if (isMuted) 0f else 1f
      playWhenReady = dwellElapsed && shouldPlay
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
    exoPlayer?.pause()
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    if (dwellElapsed && shouldPlay) exoPlayer?.play()
  }

  DisposableEffect(exoPlayer) {
    onDispose { exoPlayer?.release() }
  }

  val videoAlpha by animateFloatAsState(
    targetValue = if (dwellElapsed && shouldPlay && firstFrameReady) 1f else 0f,
    animationSpec = tween(durationMillis = 450),
    label = "trailer_crossfade_alpha"
  )

  val kenBurns = rememberInfiniteTransition(label = "detail_hero_ken_burns")
  val kbScale by kenBurns.animateFloat(
    initialValue = 1.00f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 12_000, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "detail_kb_scale"
  )

  Box(modifier = modifier.background(CinemaObsidian)) {
    Image(
      painter = painterResource(id = R.drawable.img_hero_fallback),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )

    if (!backdropUrl.isNullOrBlank()) {
      AsyncImage(
        model = backdropUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer {
            scaleX = kbScale
            scaleY = kbScale
          }
      )
    }

    if (exoPlayer != null) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            player = exoPlayer
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            layoutParams = ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT
            )
          }
        },
        modifier = Modifier
          .fillMaxSize()
          .alpha(videoAlpha)
      )
    }

    // Editorial dark-room scrims: vertical bottom melt + horizontal reading vignette
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            0.0f to CinemaObsidian.copy(alpha = 0.22f),
            0.55f to CinemaObsidian.copy(alpha = 0.45f),
            1.0f to CinemaObsidian
          )
        )
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            0.0f to CinemaObsidian.copy(alpha = 0.88f),
            0.54f to CinemaObsidian.copy(alpha = 0.28f),
            1.0f to Color.Transparent
          )
        )
    )

    if (videoAlpha > 0.1f) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 20.dp, bottom = 18.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(CinemaSurface.copy(alpha = 0.82f))
          .border(1.dp, AlabasterText.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
          .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
      ) {
        Text(
          text = "PREVIEW",
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 10.sp,
          letterSpacing = 1.sp,
          color = ProjectorAmber
        )
        IconButton(
          onClick = { isMuted = !isMuted },
          modifier = Modifier.size(30.dp)
        ) {
          Icon(
            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
            else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = if (isMuted) "Unmute trailer" else "Mute trailer",
            tint = AlabasterText,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}
