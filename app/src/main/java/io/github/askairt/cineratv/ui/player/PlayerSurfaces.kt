package io.github.askairt.cineratv.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueuePlayNext
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.askairt.cineratv.data.settings.DecoderMode
import io.github.askairt.cineratv.ui.player.smoothmotion.ColorLookPreset
import io.github.askairt.cineratv.ui.player.smoothmotion.ComputeBackend
import io.github.askairt.cineratv.ui.player.smoothmotion.InterpolationTelemetry
import io.github.askairt.cineratv.ui.player.smoothmotion.SvpProfile
import io.github.askairt.cineratv.ui.player.smoothmotion.TargetFpsMode
import io.github.askairt.cineratv.ui.player.smoothmotion.UpscalerMode
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoEnhanceConfig
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.ProviderReport
import io.github.askairt.cineratv.player.TorrentStreamState
import io.github.askairt.cineratv.ui.screens.StreamSourceList
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.components.formatBytes
import io.github.askairt.cineratv.ui.components.formatDurationMs
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.LocalUiMetrics
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald

/** Slide time for player panels: short enough not to delay a remote press. */
private const val PANEL_MS = 200

/** Which screen edge a player panel slides in from. */
enum class PlayerPanelSide { LEFT, RIGHT }

/**
 * How the video is fitted into the screen.
 *
 * `ORIGINAL` maps to the same resize mode as `FIT` on purpose: it is the "undo"
 * for Fill/Stretch, restoring the decoder's native aspect ratio after the user
 * has zoomed or distorted the picture.
 */
enum class PlayerScreenMode(val label: String, val resizeMode: Int) {
  FIT("Fit", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT),
  FILL("Fill", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
  STRETCH("Stretch", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL),
  ORIGINAL("Original", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);

  fun next(): PlayerScreenMode = entries[(ordinal + 1) % entries.size]
}

/**
 * A translucent side panel over live video, shared by the episode drawer and the
 * audio/subtitle drawers.
 *
 * It is edge-flush and full height on purpose: an inset, rounded card reads as a
 * dialog floating over the film, while a flush panel reads as part of the player.
 * The panel stays composed while [visible] is false so the exit animation runs.
 */
@Composable
fun PlayerSidePanel(
  visible: Boolean,
  side: PlayerPanelSide,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  widthFraction: Float = 0.40f,
  maxWidth: Dp = 620.dp,
  testTag: String = "player_side_panel",
  content: @Composable ColumnScope.() -> Unit
) {
  val sign = if (side == PlayerPanelSide.LEFT) -1 else 1

  Box(modifier = modifier.fillMaxSize()) {
    AnimatedVisibility(
      visible = visible,
      enter = fadeIn(animationSpec = tween(PANEL_MS)),
      exit = fadeOut(animationSpec = tween(PANEL_MS))
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(CinemaObsidian.copy(alpha = 0.40f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss
          )
      )
    }

    AnimatedVisibility(
      visible = visible,
      enter = slideInHorizontally(
        initialOffsetX = { w -> sign * w },
        animationSpec = tween(PANEL_MS, easing = FastOutSlowInEasing)
      ),
      exit = slideOutHorizontally(
        targetOffsetX = { w -> sign * w },
        animationSpec = tween(PANEL_MS, easing = FastOutSlowInEasing)
      ),
      modifier = Modifier.align(if (side == PlayerPanelSide.LEFT) Alignment.CenterStart else Alignment.CenterEnd)
    ) {
      Surface(
        modifier = Modifier
          .fillMaxHeight()
          .widthIn(max = maxWidth, min = 320.dp)
          .fillMaxWidth(widthFraction)
          .testTag(testTag),
        shape = if (side == PlayerPanelSide.LEFT) {
          RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
        } else {
          RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
        },
        // Translucent so the film keeps playing visibly underneath: this is a
        // drawer over the video, not a modal that replaces it.
        color = CinemaSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, ProjectorAmber.copy(alpha = 0.32f))
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 16.dp),
          content = content
        )
      }
    }
  }
}

/** Header shared by every player drawer: eyebrow label, title, close button. */
@Composable
fun PlayerPaneHeader(
  eyebrow: String,
  title: String,
  onDismiss: () -> Unit,
  tagPrefix: String,
  subtitle: String? = null,
  leading: (@Composable () -> Unit)? = null
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (leading != null) {
      leading()
      Spacer(Modifier.width(6.dp))
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = eyebrow.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = ProjectorAmber
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    IconButton(
      onClick = onDismiss,
      modifier = Modifier
        .size(40.dp)
        .testTag("${tagPrefix}_close")
    ) {
      Icon(
        imageVector = Icons.Filled.Close,
        contentDescription = "Close",
        tint = MaterialTheme.colorScheme.onSurface
      )
    }
  }
  Spacer(Modifier.height(10.dp))
}

/** One row in a picker list. The episode list keeps its own row (it has a thumbnail). */
@Composable
fun PlayerSelectableRow(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
  badge: String? = null,
  trailing: String? = null
) {
  TvFocusableSurface(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag),
    shape = RoundedCornerShape(12.dp),
    focusedScale = 1.02f
  ) { isFocused ->
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      if (!badge.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(5.dp),
          color = ProjectorAmber.copy(alpha = 0.18f)
        ) {
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isFocused || selected) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (!trailing.isNullOrBlank()) {
        Text(
          text = trailing,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (selected) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = "Selected",
          tint = StreamReadyEmerald,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}

// ---------------------------------------------------------------------------
// Drawers
// ---------------------------------------------------------------------------

/**
 * Episode drawer. Seasons are chips at the top and the current episode is pinned
 * to the front of its season so "next episode" is always one press down.
 */
@Composable
fun PlayerEpisodesPanel(
  visible: Boolean,
  seriesTitle: String,
  currentEpisodeId: String?,
  nextEpisodeId: String?,
  episodes: List<EpisodeItem>,
  onSelectEpisode: (EpisodeItem) -> Unit,
  onDismiss: () -> Unit,
  watchedEpisodeIds: Set<String> = emptySet()
) {
  val seasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
  val currentSeason = remember(episodes, currentEpisodeId) {
    episodes.firstOrNull { it.id == currentEpisodeId }?.season
      ?: seasons.firstOrNull { it > 0 }
      ?: seasons.firstOrNull()
      ?: 1
  }
  var selectedSeason by remember(currentSeason) { mutableIntStateOf(currentSeason) }

  val seasonEpisodes = remember(episodes, selectedSeason, currentSeason, currentEpisodeId) {
    val list = episodes.filter { it.season == selectedSeason }
    if (selectedSeason != currentSeason) return@remember list
    val idx = list.indexOfFirst { it.id == currentEpisodeId }
    if (idx > 0) list.subList(idx, list.size) + list.subList(0, idx) else list
  }

  PlayerSidePanel(
    visible = visible,
    side = PlayerPanelSide.LEFT,
    onDismiss = onDismiss,
    widthFraction = 0.44f,
    maxWidth = 660.dp,
    testTag = "player_episodes_panel"
  ) {
    PlayerPaneHeader(
      eyebrow = "Series",
      title = seriesTitle,
      subtitle = "${episodes.size} episodes",
      onDismiss = onDismiss,
      tagPrefix = "player_episodes"
    )

    if (seasons.size > 1) {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
      ) {
        items(seasons, key = { it }) { season ->
          CinemaChip(
            label = if (season == 0) "Specials" else "S$season",
            selected = selectedSeason == season,
            onClick = { selectedSeason = season },
            tag = "player_season_chip_$season",
            compact = true
          )
        }
      }
    }

    LazyColumn(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      items(seasonEpisodes, key = { it.id }) { ep ->
        val isCurrent = ep.id == currentEpisodeId
        val isNext = ep.id == nextEpisodeId
        val isWatched = ep.id in watchedEpisodeIds
        TvFocusableSurface(
          onClick = { onSelectEpisode(ep) },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("player_episode_row_${ep.id}"),
          shape = RoundedCornerShape(12.dp),
          focusedScale = 1.02f
        ) { isFocused ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Box(
              modifier = Modifier
                .width(112.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(7.dp))
                .background(CinemaSurfaceHigh)
            ) {
              if (!ep.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                  model = ep.thumbnailUrl,
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
                )
              }
              Surface(
                modifier = Modifier
                  .align(Alignment.BottomStart)
                  .padding(4.dp),
                shape = RoundedCornerShape(4.dp),
                color = CinemaObsidian.copy(alpha = 0.85f)
              ) {
                Text(
                  text = "E${ep.episode}",
                  style = MaterialTheme.typography.labelSmall,
                  color = ProjectorAmber,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
              }
            }

            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = ep.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isFocused || isCurrent) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (ep.overview.isNotBlank()) {
                Text(
                  text = ep.overview,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
              if (isCurrent) {
                PlayerTag(text = "NOW PLAYING", color = ProjectorAmber)
              } else if (isNext) {
                PlayerTag(text = "UP NEXT", color = StreamReadyEmerald)
              } else if (isWatched) {
                PlayerTag(text = "WATCHED", color = StreamReadyEmerald)
              }
            }

            if (isWatched) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Watched",
                tint = StreamReadyEmerald,
                modifier = Modifier.size(16.dp)
              )
            }
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = null,
              tint = if (isFocused || isNext) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PlayerTag(text: String, color: Color) {
  Surface(
    shape = RoundedCornerShape(4.dp),
    color = color.copy(alpha = 0.18f)
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
    )
  }
}

/** Audio drawer. */
@Composable
fun PlayerAudioPanel(
  visible: Boolean,
  tracks: List<PlayerAudioOption>,
  onSelect: (PlayerAudioOption) -> Unit,
  onDismiss: () -> Unit
) {
  PlayerSidePanel(
    visible = visible,
    side = PlayerPanelSide.RIGHT,
    onDismiss = onDismiss,
    widthFraction = 0.34f,
    maxWidth = 480.dp,
    testTag = "player_audio_panel"
  ) {
    PlayerPaneHeader(
      eyebrow = "Playback",
      title = "Audio Tracks",
      subtitle = if (tracks.isEmpty()) null else "${tracks.size} track(s) in this stream",
      onDismiss = onDismiss,
      tagPrefix = "player_audio"
    )

    if (tracks.isEmpty()) {
      EmptyPaneHint("No selectable audio tracks yet. Wait for playback to start, or this stream only carries a single default track.")
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        items(tracks, key = { "${it.groupIndex}_${it.trackIndex}" }) { option ->
          PlayerSelectableRow(
            title = option.label,
            subtitle = option.details,
            selected = option.isSelected,
            onClick = { onSelect(option) },
            tag = "player_audio_option_${option.groupIndex}_${option.trackIndex}",
            badge = option.languageCode
          )
        }
      }
    }
  }
}

/** Subtitle drawer. */
@Composable
fun PlayerSubtitlePanel(
  visible: Boolean,
  subtitles: List<io.github.askairt.cineratv.model.SubtitleTrack>,
  selectedUrl: String?,
  isLoading: Boolean,
  style: SubtitleStyle,
  onStyleChange: (SubtitleStyle) -> Unit,
  onSelect: (io.github.askairt.cineratv.model.SubtitleTrack?) -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit
) {
  PlayerSidePanel(
    visible = visible,
    side = PlayerPanelSide.RIGHT,
    onDismiss = onDismiss,
    widthFraction = 0.36f,
    maxWidth = 520.dp,
    testTag = "player_subtitle_panel"
  ) {
    PlayerPaneHeader(
      eyebrow = "Playback",
      title = "Subtitles",
      subtitle = "OpenSubtitles v3 and enabled subtitle addons",
      onDismiss = onDismiss,
      tagPrefix = "player_subtitle"
    )

    SubtitleStyleControls(style = style, onStyleChange = onStyleChange)
    Spacer(Modifier.height(8.dp))

    if (isLoading) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = ProjectorAmber)
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        item(key = "subtitle_off") {
          PlayerSelectableRow(
            title = "Off",
            subtitle = "Disable subtitles",
            selected = selectedUrl == null,
            onClick = { onSelect(null) },
            tag = "player_subtitle_off"
          )
        }
        if (subtitles.isEmpty()) {
          item(key = "subtitle_empty") {
            EmptyPaneHint("No online subtitles found for this video. Subtitle search needs a catalogue movie or episode (with an IMDb ID).")
          }
        } else {
          items(subtitles, key = { it.id + it.url }) { track ->
            PlayerSelectableRow(
              title = track.displayLanguage,
              subtitle = "${track.label} • ${track.sourceName}",
              selected = selectedUrl == track.url,
              onClick = { onSelect(track) },
              tag = "player_subtitle_option_${track.id}",
              badge = track.langCode.uppercase().take(3)
            )
          }
        }
      }
    }

    Spacer(Modifier.height(8.dp))
    RailChip(
      label = "Search again",
      icon = Icons.Filled.Subtitles,
      onClick = onRefresh,
      tag = "player_subtitle_refresh",
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
private fun SubtitleStyleControls(
  style: SubtitleStyle,
  onStyleChange: (SubtitleStyle) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(CinemaObsidian.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      text = "CAPTION STYLE",
      style = MaterialTheme.typography.labelSmall,
      color = ProjectorAmber
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = "Color",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(64.dp)
      )
      Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        SubtitleColorOption.entries.forEach { option ->
          val selected = style.color == option
          Box(
            modifier = Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(option.value)
              .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ProjectorAmber else Color.White.copy(alpha = 0.25f),
                shape = CircleShape
              )
              .clickable { onStyleChange(style.copy(color = option)) }
              .testTag("player_subtitle_color_${option.name.lowercase()}"),
            contentAlignment = Alignment.Center
          ) {
            if (selected) {
              Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "${option.label} selected",
                tint = CinemaObsidian,
                modifier = Modifier.size(15.dp)
              )
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = "Size",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(64.dp)
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SubtitleSizeOption.entries.forEach { option ->
          SubtitleStyleChip(
            label = option.label,
            selected = style.size == option,
            onClick = { onStyleChange(style.copy(size = option)) },
            tag = "player_subtitle_size_${option.name.lowercase()}"
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = "Background",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(64.dp)
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SubtitleBackgroundOption.entries.forEach { option ->
          SubtitleStyleChip(
            label = option.label,
            selected = style.background == option,
            onClick = { onStyleChange(style.copy(background = option)) },
            tag = "player_subtitle_bg_${option.name.lowercase()}"
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = "Timing",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(64.dp)
      )
      Text(
        text = formatSubtitleOffsetLabel(style.subtitleOffsetMs),
        style = MaterialTheme.typography.labelMedium,
        color = if (style.subtitleOffsetMs == 0) {
          MaterialTheme.colorScheme.onSurface
        } else {
          ProjectorAmber
        },
        modifier = Modifier.testTag("player_subtitle_timing_value")
      )
      Spacer(Modifier.weight(1f))
      Text(
        text = "Subtitle delay",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
      )
    }

    val offsetMs = style.subtitleOffsetMs
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      SubtitleTimingButton(
        label = "-0.5s",
        onClick = {
          onStyleChange(style.copy(subtitleOffsetMs = clampSubtitleOffsetMs(offsetMs - 500)))
        },
        tag = "player_subtitle_timing_minus_500",
        modifier = Modifier.weight(1f)
      )
      SubtitleTimingButton(
        label = "-0.1s",
        onClick = {
          onStyleChange(style.copy(subtitleOffsetMs = clampSubtitleOffsetMs(offsetMs - 100)))
        },
        tag = "player_subtitle_timing_minus_100",
        modifier = Modifier.weight(1f)
      )
      SubtitleTimingButton(
        label = "Reset",
        onClick = { onStyleChange(style.copy(subtitleOffsetMs = 0)) },
        tag = "player_subtitle_timing_reset",
        modifier = Modifier.weight(1f),
        active = offsetMs == 0
      )
      SubtitleTimingButton(
        label = "+0.1s",
        onClick = {
          onStyleChange(style.copy(subtitleOffsetMs = clampSubtitleOffsetMs(offsetMs + 100)))
        },
        tag = "player_subtitle_timing_plus_100",
        modifier = Modifier.weight(1f)
      )
      SubtitleTimingButton(
        label = "+0.5s",
        onClick = {
          onStyleChange(style.copy(subtitleOffsetMs = clampSubtitleOffsetMs(offsetMs + 500)))
        },
        tag = "player_subtitle_timing_plus_500",
        modifier = Modifier.weight(1f)
      )
    }
  }
}

/** Compact D-pad-focusable button used by the subtitle timing row. */
@Composable
private fun SubtitleTimingButton(
  label: String,
  onClick: () -> Unit,
  tag: String,
  modifier: Modifier = Modifier,
  active: Boolean = false
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  Surface(
    modifier = modifier
      .testTag(tag)
      .height(30.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = RoundedCornerShape(8.dp),
    color = when {
      isFocused -> CinemaSurfaceHigh
      active -> ProjectorAmber.copy(alpha = 0.2f)
      else -> CinemaObsidian.copy(alpha = 0.55f)
    },
    border = BorderStroke(
      1.dp,
      if (isFocused || active) ProjectorAmber else CinemaOutline.copy(alpha = 0.4f)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (isFocused || active) ProjectorAmber else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        maxLines = 1,
        softWrap = false
      )
    }
  }
}

@Composable
private fun SubtitleStyleChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  Surface(
    modifier = Modifier
      .testTag(tag)
      .height(30.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = RoundedCornerShape(8.dp),
    color = when {
      isFocused -> CinemaSurfaceHigh
      selected -> ProjectorAmber.copy(alpha = 0.2f)
      else -> CinemaObsidian.copy(alpha = 0.55f)
    },
    border = BorderStroke(
      1.dp,
      if (selected || isFocused) ProjectorAmber else CinemaOutline.copy(alpha = 0.4f)
    )
  ) {
    Box(
      modifier = Modifier
        .padding(horizontal = 12.dp)
        .wrapContentWidth(),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected || isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        maxLines = 1
      )
    }
  }
}

/**
 * Stream picker for a chosen episode. Only shown when the previous provider has
 * nothing for the new episode; the normal path auto-plays the same provider.
 */
@Composable
fun PlayerEpisodeStreamPanel(
  visible: Boolean,
  episode: EpisodeItem?,
  streams: List<StreamSource>,
  errors: List<String>,
  isLoading: Boolean,
  onSelectStream: (EpisodeItem, StreamSource) -> Unit,
  onBack: () -> Unit,
  onDismiss: () -> Unit
) {
  PlayerSidePanel(
    visible = visible && episode != null,
    side = PlayerPanelSide.RIGHT,
    onDismiss = onDismiss,
    widthFraction = 0.46f,
    maxWidth = 680.dp,
    testTag = "player_episode_stream_panel"
  ) {
    PlayerPaneHeader(
      eyebrow = "Next episode",
      title = if (episode != null) "S${episode.season}E${episode.episode} streams" else "Streams",
      subtitle = episode?.title,
      onDismiss = onDismiss,
      tagPrefix = "player_episode_stream",
      leading = {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(40.dp)
            .testTag("player_episode_stream_back")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back to episodes",
            tint = ProjectorAmber
          )
        }
      }
    )

    when {
      streams.isEmpty() && isLoading -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = ProjectorAmber)
        }
      }
      streams.isEmpty() -> {
        EmptyPaneHint(
          if (errors.isEmpty()) "No streams returned for this episode."
          else errors.joinToString("\n")
        )
      }
      else -> {
        StreamSourceList(
          streams = streams,
          onSelect = { stream -> episode?.let { onSelectStream(it, stream) } },
          modifier = Modifier.weight(1f),
          tagPrefix = "player_ep_stream"
        )
      }
    }
  }
}

@Composable
private fun ColumnScope.EmptyPaneHint(text: String) {
  Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 8.dp)
    )
  }
}

/**
 * Watch Sources drawer for the stream currently playing.
 *
 * Same unified list as the detail-page picker ([StreamSourceList]: quality tabs,
 * provider filter, source grouping), so switching a stream mid-playback does not
 * lose any of the filtering. The playing stream is marked; selecting another one
 * swaps the MediaItem behind the still-running player, keeping the position.
 */
@Composable
fun PlayerSourcePanel(
  visible: Boolean,
  title: String,
  subtitle: String,
  streams: List<StreamSource>,
  errors: List<String>,
  providerReports: List<ProviderReport> = emptyList(),
  isLoading: Boolean,
  finished: Boolean,
  activeStreamId: String?,
  onSelectStream: (StreamSource) -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit
) {
  PlayerSidePanel(
    visible = visible,
    side = PlayerPanelSide.RIGHT,
    onDismiss = onDismiss,
    widthFraction = 0.50f,
    maxWidth = 760.dp,
    testTag = "player_source_panel"
  ) {
    PlayerPaneHeader(
      eyebrow = "Playback",
      title = "Watch Sources",
      subtitle = subtitle.ifBlank { title },
      onDismiss = onDismiss,
      tagPrefix = "player_sources",
      leading = {
        IconButton(
          onClick = onRefresh,
          modifier = Modifier
            .size(40.dp)
            .testTag("player_sources_refresh")
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = "Search again",
            tint = ProjectorAmber
          )
        }
      }
    )

    when {
      streams.isEmpty() && isLoading -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            CircularProgressIndicator(color = ProjectorAmber)
            Text(
              text = "Searching sources for this title…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
      streams.isEmpty() && finished -> {
        val reportText = providerReports.joinToString("\n") {
          "${it.providerName}: ${it.message}"
        }
        EmptyPaneHint(
          if (errors.isEmpty() && reportText.isBlank()) {
            "No other sources were found for this title. Add a stream addon or enable a provider under Settings, then refresh."
          } else if (reportText.isNotBlank()) {
            reportText
          } else {
            errors.joinToString("\n")
          }
        )
      }
      else -> {
        if (isLoading) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(
              color = ProjectorAmber,
              strokeWidth = 2.dp,
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = "Still searching more sources…",
              style = MaterialTheme.typography.labelSmall,
              color = ProjectorAmber
            )
          }
        }
        StreamSourceList(
          streams = streams,
          onSelect = onSelectStream,
          modifier = Modifier.weight(1f),
          tagPrefix = "player_src",
          activeStreamId = activeStreamId,
          reports = providerReports,
          onDisableProvider = { }
        )
        if (errors.isNotEmpty()) {
          Spacer(Modifier.height(6.dp))
          Text(
            text = errors.joinToString("  ·  "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }
  }
}

// ---------------------------------------------------------------------------
// On-screen chrome
// ---------------------------------------------------------------------------

/**
 * The player OSD, split the way a TV remote is used:
 *
 * - **Top**: back, title, and the two "send it elsewhere" actions (cast, PiP).
 * - **Middle**: the transport cluster — play/pause with ±10s and the seek bar.
 *   Centred on purpose: the eye is already there, and it keeps the bottom row
 *   free for the settings rail.
 * - **Bottom**: one rail of drawers (audio, subtitles, telemetry, screen mode,
 *   speed, episodes) instead of the old scattered top-right buttons.
 */
@OptIn(
  androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
  androidx.compose.material3.ExperimentalMaterial3Api::class
)
@Composable
fun PlayerOverlay(
  title: String,
  subtitle: String,
  isPlaying: Boolean,
  isBuffering: Boolean,
  currentPositionMs: Long,
  durationMs: Long,
  playbackSpeed: Float,
  screenMode: PlayerScreenMode,
  telemetryEnabled: Boolean,
  torrentState: TorrentStreamState,
  isSeries: Boolean,
  audioTrackCount: Int,
  subtitleLabel: String?,
  onBack: () -> Unit,
  onCast: () -> Unit,
  onPictureInPicture: () -> Unit,
  onTogglePlay: () -> Unit,
  onSeek: (Long) -> Unit,
  onSeekRelative: (Long) -> Unit,
  onOpenAudio: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onToggleTelemetry: () -> Unit,
  onCycleScreenMode: () -> Unit,
  onCycleSpeed: () -> Unit,
  onOpenEpisodes: () -> Unit,
  onOpenSources: () -> Unit,
  xrayActive: Boolean = false,
  onOpenXRay: () -> Unit = {},
  onOpenExternalPlayer: (() -> Unit)? = null,
  decoderBadge: String? = null,
  decoderMode: DecoderMode = DecoderMode.AUTO,
  onSelectDecoderMode: (DecoderMode) -> Unit = {},
  enhanceActive: Boolean = false,
  onOpenEnhance: () -> Unit = {},
  playPauseFocusRequester: FocusRequester? = null
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
          listOf(
            CinemaObsidian.copy(alpha = 0.82f),
            Color.Transparent,
            Color.Transparent,
            CinemaObsidian.copy(alpha = 0.88f)
          )
        )
      )
      .padding(horizontal = 20.dp, vertical = 14.dp)
  ) {
    val isCompact = LocalUiMetrics.current.isCompact

    // ---- Top bar ----------------------------------------------------------
    Row(
      modifier = Modifier
        .align(Alignment.TopStart)
        .fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      CircleTransportButton(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        description = "Back",
        onClick = onBack,
        tag = "player_back_button",
        size = 38.dp
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      if (telemetryEnabled && !isCompact) {
        TelemetryPill(torrentState)
      }

      if (!decoderBadge.isNullOrBlank()) {
        var decoderMenuOpen by remember { mutableStateOf(false) }
        val badgeInteraction = remember { MutableInteractionSource() }
        val badgeFocused by badgeInteraction.collectIsFocusedAsState()
        val isSw = decoderBadge.equals("SW", ignoreCase = true) || decoderMode == DecoderMode.SOFTWARE
        Box {
          Surface(
            modifier = Modifier
              .testTag("player_decoder_badge")
              .height(30.dp)
              .scale(if (badgeFocused) 1.05f else 1f)
              .clip(RoundedCornerShape(8.dp))
              .clickable(
                interactionSource = badgeInteraction,
                indication = null
              ) { decoderMenuOpen = true },
            shape = RoundedCornerShape(8.dp),
            color = when {
              badgeFocused -> CinemaSurfaceHigh
              isSw -> ProjectorAmber.copy(alpha = 0.18f)
              else -> CinemaObsidian.copy(alpha = 0.55f)
            },
            border = BorderStroke(
              1.dp,
              when {
                badgeFocused || isSw -> ProjectorAmber
                else -> CinemaOutline.copy(alpha = 0.45f)
              }
            )
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = decoderBadge,
                style = MaterialTheme.typography.labelSmall,
                color = if (badgeFocused || isSw) ProjectorAmber else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
              )
            }
          }
          DropdownMenu(
            expanded = decoderMenuOpen,
            onDismissRequest = { decoderMenuOpen = false },
            modifier = Modifier.background(CinemaSurface)
          ) {
            DecoderMode.entries.forEach { mode ->
              val selected = mode == decoderMode
              DropdownMenuItem(
                text = {
                  Text(
                    text = mode.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) ProjectorAmber else MaterialTheme.colorScheme.onSurface
                  )
                },
                leadingIcon = {
                  if (selected) {
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = null,
                      tint = ProjectorAmber,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                },
                onClick = {
                  decoderMenuOpen = false
                  onSelectDecoderMode(mode)
                }
              )
            }
            if (onOpenExternalPlayer != null) {
              DropdownMenuItem(
                text = {
                  Text(
                    text = "Open External Player",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                  )
                },
                onClick = {
                  decoderMenuOpen = false
                  onOpenExternalPlayer()
                }
              )
            }
          }
        }
      }

      RailChip(
        label = "P2P",
        icon = Icons.Filled.Hub,
        onClick = onToggleTelemetry,
        tag = "player_telemetry_button",
        active = telemetryEnabled,
        dense = true
      )
      RailChip(
        label = "X-Ray",
        icon = Icons.Filled.Info,
        onClick = onOpenXRay,
        tag = "player_xray_button",
        active = xrayActive,
        dense = true
      )
      RailChip(
        label = if (isCompact) "" else "Cast",
        icon = Icons.Filled.Cast,
        onClick = onCast,
        tag = "player_cast_button",
        dense = true,
        contentDescription = "Cast"
      )
      RailChip(
        label = if (isCompact) "" else "PiP",
        icon = Icons.Filled.PictureInPictureAlt,
        onClick = onPictureInPicture,
        tag = "player_pip_button",
        dense = true,
        contentDescription = "Picture in picture"
      )
    }

    // ---- Bottom dock ------------------------------------------------------
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        CircleTransportButton(
          icon = Icons.Filled.Replay10,
          description = "Back 10 seconds",
          onClick = { onSeekRelative(-10_000L) },
          tag = "player_rewind_button",
          size = 36.dp
        )

        Box(contentAlignment = Alignment.Center) {
          CircleTransportButton(
            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            description = if (isPlaying) "Pause" else "Play",
            onClick = onTogglePlay,
            tag = "player_play_pause_button",
            size = 46.dp,
            primary = true,
            modifier = if (playPauseFocusRequester != null) {
              Modifier.focusRequester(playPauseFocusRequester)
            } else {
              Modifier
            }
          )
          if (isBuffering) {
            CircularProgressIndicator(
              color = ProjectorAmber,
              strokeWidth = 2.dp,
              modifier = Modifier.size(56.dp)
            )
          }
        }

        CircleTransportButton(
          icon = Icons.Filled.Forward10,
          description = "Forward 10 seconds",
          onClick = { onSeekRelative(10_000L) },
          tag = "player_forward_button",
          size = 36.dp
        )

        Spacer(Modifier.width(2.dp))

        Text(
          text = formatDurationMs(currentPositionMs),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface
        )

        val seekFraction = if (durationMs > 0L) {
          (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
          0f
        }
        Slider(
          value = seekFraction,
          onValueChange = { fraction ->
            if (durationMs > 0L) onSeek((fraction * durationMs).toLong())
          },
          thumb = {
            Box(
              modifier = Modifier
                .size(12.dp)
                .background(ProjectorAmber, CircleShape)
            )
          },
          track = {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(CinemaOutline, RoundedCornerShape(2.dp))
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth(seekFraction)
                  .fillMaxHeight()
                  .background(ProjectorAmber, RoundedCornerShape(2.dp))
              )
            }
          },
          modifier = Modifier
            .weight(1f)
            .height(24.dp)
            .testTag("player_seek_slider")
        )

        Text(
          text = if (durationMs > 0L) formatDurationMs(durationMs) else "--:--",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      // ---- Settings rail --------------------------------------------------
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        RailChip(
          label = if (audioTrackCount > 1) "Audio ($audioTrackCount)" else "Audio",
          icon = Icons.Filled.Audiotrack,
          onClick = onOpenAudio,
          tag = "player_audio_button",
          active = audioTrackCount > 1,
          dense = true
        )
        RailChip(
          label = "Sources",
          icon = Icons.Filled.SwapHoriz,
          onClick = onOpenSources,
          tag = "player_sources_button",
          dense = true
        )
        RailChip(
          label = subtitleLabel?.takeIf { it.isNotBlank() } ?: "Subtitles",
          icon = Icons.Filled.Subtitles,
          onClick = onOpenSubtitles,
          tag = "player_subtitles_button",
          active = subtitleLabel != null,
          dense = true
        )
        RailChip(
          label = screenMode.label,
          icon = Icons.Filled.AspectRatio,
          onClick = onCycleScreenMode,
          tag = "player_screen_mode_button",
          dense = true,
          contentDescription = "Screen: ${screenMode.label}"
        )
        RailChip(
          label = "${playbackSpeed}x",
          icon = Icons.Filled.Speed,
          onClick = onCycleSpeed,
          tag = "player_speed_button",
          active = playbackSpeed != 1.0f,
          dense = true
        )
        RailChip(
          label = "Enhance",
          icon = Icons.Filled.AutoAwesome,
          onClick = onOpenEnhance,
          tag = "player_enhance_button",
          active = enhanceActive,
          dense = true
        )
        if (isSeries) {
          RailChip(
            label = "Episodes",
            icon = Icons.Filled.QueuePlayNext,
            onClick = onOpenEpisodes,
            tag = "player_episodes_button",
            dense = true
          )
        }
        if (onOpenExternalPlayer != null) {
          RailChip(
            label = "External",
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            onClick = onOpenExternalPlayer,
            tag = "player_external_button",
            dense = true
          )
        }
      }
    }
  }
}

@Composable
private fun TelemetryPill(torrentState: TorrentStreamState) {
  val (text, color) = when (torrentState) {
    is TorrentStreamState.Ready ->
      "${torrentState.peers}p • ${formatBytes(torrentState.downloadRateBps)}/s" to StreamReadyEmerald
    is TorrentStreamState.Buffering ->
      "${torrentState.peers}p • ${torrentState.progressPercent}%" to ProjectorAmber
    is TorrentStreamState.FetchingMetadata -> "metadata" to ProjectorAmber
    is TorrentStreamState.Error -> "offline" to MaterialTheme.colorScheme.error
    TorrentStreamState.Idle -> "idle" to MaterialTheme.colorScheme.onSurfaceVariant
  }
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = CinemaObsidian.copy(alpha = 0.6f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
  }
}

/** Circular transport button: play/pause, ±10s. */
@Composable
private fun CircleTransportButton(
  icon: ImageVector,
  description: String,
  onClick: () -> Unit,
  tag: String,
  size: Dp,
  modifier: Modifier = Modifier,
  primary: Boolean = false
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()

  val container = when {
    primary && isFocused -> Color.White
    primary -> ProjectorAmber
    isFocused -> CinemaSurfaceHigh
    else -> CinemaObsidian.copy(alpha = 0.55f)
  }
  val content = when {
    primary -> CinemaObsidian
    isFocused -> ProjectorAmber
    else -> MaterialTheme.colorScheme.onSurface
  }

  Surface(
    modifier = modifier
      .testTag(tag)
      .size(size)
      .scale(if (isFocused) 1.06f else 1f)
      .clip(CircleShape)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = CircleShape,
    color = container,
    border = BorderStroke(
      if (isFocused) 2.dp else 1.dp,
      if (isFocused) ProjectorAmber else CinemaOutline.copy(alpha = 0.45f)
    )
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = description,
        tint = content,
        modifier = Modifier.size(size * 0.42f)
      )
    }
  }
}

/** Pill button used by the top bar and the bottom rail. */
@Composable
fun RailChip(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  tag: String,
  modifier: Modifier = Modifier,
  active: Boolean = false,
  dense: Boolean = false,
  contentDescription: String? = null
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val hasLabel = label.isNotBlank()

  val container = when {
    isFocused -> CinemaSurfaceHigh
    active -> ProjectorAmber.copy(alpha = 0.16f)
    else -> CinemaObsidian.copy(alpha = 0.55f)
  }
  val content = if (isFocused || active) ProjectorAmber else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)

  Surface(
    modifier = modifier
      .testTag(tag)
      .height(if (dense) 30.dp else 36.dp)
      .clip(RoundedCornerShape(if (dense) 8.dp else 9.dp))
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = RoundedCornerShape(if (dense) 8.dp else 9.dp),
    color = container,
    border = BorderStroke(
      1.dp,
      if (isFocused) ProjectorAmber else CinemaOutline.copy(alpha = 0.4f)
    )
  ) {
    Row(
      modifier = Modifier.padding(
        horizontal = when {
          !hasLabel -> 8.dp
          dense -> 8.dp
          else -> 11.dp
        }
      ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (dense) 4.dp else 6.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription ?: label.takeIf { it.isNotBlank() },
        tint = content,
        modifier = Modifier.size(if (dense) 14.dp else 16.dp)
      )
      if (hasLabel) {
        Text(
          text = label,
          style = if (dense) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
          color = content,
          maxLines = 1
        )
      }
    }
  }
}

/** An embedded audio track, flattened out of Media3's `Tracks` for the picker. */
data class PlayerAudioOption(
  val groupIndex: Int,
  val trackIndex: Int,
  val label: String,
  val languageCode: String,
  val details: String,
  val isSelected: Boolean
)

/** Side drawer for live SmoothMotion optical flow & GPU Video Enhance tuning. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerEnhancePanel(
  visible: Boolean,
  targetFpsMode: TargetFpsMode,
  svpProfile: SvpProfile,
  computeBackend: ComputeBackend,
  enhance: VideoEnhanceConfig,
  showEnhanceHud: Boolean,
  telemetry: InterpolationTelemetry,
  pipelineActive: Boolean,
  onApplyPreset: (io.github.askairt.cineratv.ui.player.smoothmotion.EnhancePreset) -> Unit,
  onTargetFpsChange: (TargetFpsMode) -> Unit,
  onProfileChange: (SvpProfile) -> Unit,
  onBackendChange: (ComputeBackend) -> Unit,
  onEnhanceChange: (VideoEnhanceConfig) -> Unit,
  onShowEnhanceHudChange: (Boolean) -> Unit,
  onDismiss: () -> Unit
) {
  val activePreset = io.github.askairt.cineratv.ui.player.smoothmotion.EnhancePreset.matching(
    targetFpsMode = targetFpsMode,
    profile = svpProfile,
    enhance = enhance
  )
  PlayerSidePanel(
    visible = visible,
    side = PlayerPanelSide.RIGHT,
    onDismiss = onDismiss,
    widthFraction = 0.44f,
    maxWidth = 620.dp,
    testTag = "player_enhance_panel"
  ) {
    PlayerPaneHeader(
      eyebrow = "FlowSync Engine",
      title = "SmoothMotion & Enhance",
      subtitle = if (pipelineActive && telemetry.outputFps > 1f) {
        "${telemetry.sourceFps.toInt()} -> ${telemetry.outputFps.toInt()} FPS • ${telemetry.activeBackendLabel}"
      } else if (pipelineActive) {
        "OpenGL ES pipeline active"
      } else {
        "Off (using native ExoPlayer surface)"
      },
      onDismiss = onDismiss,
      tagPrefix = "player_enhance"
    )

    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(
        text = "Quick Presets",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        io.github.askairt.cineratv.ui.player.smoothmotion.EnhancePreset.entries.forEach { preset ->
          SubtitleStyleChip(
            label = preset.label,
            selected = activePreset == preset,
            onClick = { onApplyPreset(preset) },
            tag = "player_enhance_preset_${preset.name.lowercase()}"
          )
        }
      }

      Text(
        text = "SmoothMotion FPS",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(
          TargetFpsMode.OFF,
          TargetFpsMode.MATCH_DISPLAY,
          TargetFpsMode.FPS_60,
          TargetFpsMode.FPS_90,
          TargetFpsMode.FPS_120,
          TargetFpsMode.MULTIPLIER_2X
        ).forEach { mode ->
          SubtitleStyleChip(
            label = mode.label,
            selected = targetFpsMode == mode,
            onClick = { onTargetFpsChange(mode) },
            tag = "player_enhance_fps_${mode.name.lowercase()}"
          )
        }
      }

      if (targetFpsMode != TargetFpsMode.OFF) {
        Text(
          text = "Motion Profile",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          SvpProfile.entries.forEach { profile ->
            SubtitleStyleChip(
              label = profile.label,
              selected = svpProfile == profile,
              onClick = { onProfileChange(profile) },
              tag = "player_enhance_profile_${profile.name.lowercase()}"
            )
          }
        }

        Text(
          text = "Compute Backend",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          ComputeBackend.entries.forEach { backend ->
            SubtitleStyleChip(
              label = backend.label,
              selected = computeBackend == backend,
              onClick = { onBackendChange(backend) },
              tag = "player_enhance_backend_${backend.name.lowercase()}"
            )
          }
        }
      }

      Text(
        text = "GPU Upscaler",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        UpscalerMode.entries.forEach { mode ->
          SubtitleStyleChip(
            label = mode.label,
            selected = enhance.upscalerMode == mode,
            onClick = { onEnhanceChange(enhance.copy(upscalerMode = mode)) },
            tag = "player_enhance_upscaler_${mode.name.lowercase()}"
          )
        }
      }

      Text(
        text = "Color Look",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ColorLookPreset.entries.forEach { preset ->
          SubtitleStyleChip(
            label = preset.label,
            selected = enhance.colorLook == preset,
            onClick = { onEnhanceChange(enhance.copy(colorLook = preset)) },
            tag = "player_enhance_look_${preset.name.lowercase()}"
          )
        }
      }

      Text(
        text = "GPU Post-Processing",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        SubtitleStyleChip(
          label = if (enhance.debandEnabled) "8-bit Deband: On" else "8-bit Deband: Off",
          selected = enhance.debandEnabled,
          onClick = { onEnhanceChange(enhance.copy(debandEnabled = !enhance.debandEnabled)) },
          tag = "player_enhance_deband"
        )
        SubtitleStyleChip(
          label = if (enhance.hdrToneMapEnabled) "HDR Tone-Map: On" else "HDR Tone-Map: Off",
          selected = enhance.hdrToneMapEnabled,
          onClick = { onEnhanceChange(enhance.copy(hdrToneMapEnabled = !enhance.hdrToneMapEnabled)) },
          tag = "player_enhance_hdr"
        )
        SubtitleStyleChip(
          label = if (enhance.ambientGlowEnabled) "Ambilight: On" else "Ambilight: Off",
          selected = enhance.ambientGlowEnabled,
          onClick = { onEnhanceChange(enhance.copy(ambientGlowEnabled = !enhance.ambientGlowEnabled)) },
          tag = "player_enhance_ambilight"
        )
        SubtitleStyleChip(
          label = if (showEnhanceHud) "Stats HUD: On" else "Stats HUD: Off",
          selected = showEnhanceHud,
          onClick = { onShowEnhanceHudChange(!showEnhanceHud) },
          tag = "player_enhance_hud"
        )
      }
    }
  }
}

/** Compact corner HUD pill showing live SmoothMotion FPS & backend status. */
@Composable
fun SmoothMotionHudPill(
  telemetry: InterpolationTelemetry,
  bypassedHighFps: Boolean,
  modifier: Modifier = Modifier
) {
  val text = when {
    bypassedHighFps && telemetry.sourceFps > 1f ->
      "${telemetry.sourceFps.toInt()} FPS • Bypass"
    telemetry.outputFps > 1f ->
      "${telemetry.sourceFps.toInt()} → ${telemetry.outputFps.toInt()} FPS • ${telemetry.activeBackendLabel}"
    else -> "SmoothMotion • Active"
  }
  val accent = if (bypassedHighFps) MaterialTheme.colorScheme.onSurfaceVariant else ProjectorAmber
  Surface(
    modifier = modifier.testTag("player_enhance_hud_pill"),
    shape = RoundedCornerShape(8.dp),
    color = CinemaObsidian.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
  }
}
