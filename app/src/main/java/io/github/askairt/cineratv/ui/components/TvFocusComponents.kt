package io.github.askairt.cineratv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald

/**
 * TV-first focusable container supporting D-pad scale, warm amber outline, ambient glow,
 * and full mouse/touch click interaction.
 */
@Composable
fun TvFocusableSurface(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onFocused: (() -> Unit)? = null,
  shape: Shape = RoundedCornerShape(14.dp),
  containerColor: Color = MaterialTheme.colorScheme.surface,
  focusedContainerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
  focusedScale: Float = 1.05f,
  borderWidth: Dp = 2.5.dp,
  content: @Composable (isFocused: Boolean) -> Unit
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()

  LaunchedEffect(isFocused) {
    if (isFocused) onFocused?.invoke()
  }

  val scale by animateFloatAsState(
    targetValue = if (isFocused) focusedScale else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "tv_focus_scale"
  )
  val bg by animateColorAsState(
    targetValue = if (isFocused) focusedContainerColor else containerColor,
    label = "tv_focus_bg"
  )
  val borderColor by animateColorAsState(
    targetValue = if (isFocused) ProjectorAmber else CinemaOutline.copy(alpha = 0.45f),
    label = "tv_focus_border"
  )

  Surface(
    modifier = modifier
      .scale(scale)
      .shadow(
        elevation = if (isFocused) 16.dp else 2.dp,
        shape = shape,
        ambientColor = if (isFocused) ProjectorAmber else Color.Black,
        spotColor = if (isFocused) ProjectorAmber else Color.Black
      )
      .clip(shape)
      .focusable(interactionSource = interactionSource)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = shape,
    color = bg,
    border = BorderStroke(if (isFocused) borderWidth else 1.dp, borderColor)
  ) {
    content(isFocused)
  }
}

@Composable
fun TvActionButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  primary: Boolean = true,
  tag: String = "tv_action_button"
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()

  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.05f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "btn_scale"
  )

  val containerColor = when {
    primary && isFocused -> MaterialTheme.colorScheme.onPrimaryContainer
    primary -> MaterialTheme.colorScheme.primary
    isFocused -> CinemaSurfaceElevated
    else -> CinemaSurfaceHigh.copy(alpha = 0.9f)
  }
  val contentColor = if (primary) CinemaObsidian else MaterialTheme.colorScheme.onSurface
  val borderColor = if (isFocused) MaterialTheme.colorScheme.onSurface else if (primary) Color.Transparent else CinemaOutline

  Surface(
    modifier = modifier
      .testTag(tag)
      .scale(scale)
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .focusable(interactionSource = interactionSource)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = containerColor,
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = contentColor,
          modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
fun CinemaChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tag: String = "cinema_chip",
  compact: Boolean = false
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.06f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "chip_scale"
  )

  val bgColor = when {
    selected -> MaterialTheme.colorScheme.primary
    isFocused -> CinemaSurfaceElevated
    else -> CinemaSurfaceHigh
  }
  val fgColor = if (selected) CinemaObsidian else MaterialTheme.colorScheme.onSurface
  val border = when {
    isFocused -> BorderStroke(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else ProjectorAmber)
    selected -> BorderStroke(1.dp, ProjectorAmber)
    else -> BorderStroke(1.dp, CinemaOutline)
  }

  Surface(
    modifier = modifier
      .testTag(tag)
      .scale(scale)
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(24.dp))
      .focusable(interactionSource = interactionSource)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = RoundedCornerShape(24.dp),
    color = bgColor,
    border = border
  ) {
    Box(
      modifier = Modifier.padding(
        horizontal = if (compact) 12.dp else 18.dp,
        vertical = if (compact) 6.dp else 10.dp
      ),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = label,
        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
        color = fgColor,
        maxLines = 1
      )
    }
  }
}

@Composable
fun MediaPosterCard(
  item: MediaItem,
  onClick: () -> Unit,
  onFocused: () -> Unit,
  modifier: Modifier = Modifier,
  cardWidth: Dp = 148.dp
) {
  TvFocusableSurface(
    onClick = onClick,
    onFocused = onFocused,
    modifier = modifier
      .testTag("poster_card_${item.id}")
      .width(cardWidth),
    shape = RoundedCornerShape(14.dp),
    focusedScale = 1.06f
  ) { isFocused ->
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f)
          .background(CinemaSurfaceHigh)
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_hero_fallback),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
          alpha = 0.35f
        )
        if (!item.posterUrl.isNullOrBlank()) {
          AsyncImage(
            model = item.posterUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Transparent, CinemaObsidian.copy(alpha = 0.85f))
              )
            )
        )

        if (item.imdbRating.isNotBlank()) {
          Row(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(8.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(CinemaObsidian.copy(alpha = 0.82f))
              .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = null,
              tint = ProjectorAmber,
              modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
              text = item.imdbRating,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }

        if (item.isOpenCinema) {
          Box(
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(8.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(StreamReadyEmerald.copy(alpha = 0.9f))
              .padding(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Text(
              text = "FREE HD",
              style = MaterialTheme.typography.labelSmall,
              color = CinemaObsidian
            )
          }
        }

        if (isFocused) {
          Box(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(8.dp)
              .size(28.dp)
              .clip(CircleShape)
              .background(ProjectorAmber),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = null,
              tint = CinemaObsidian,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 9.dp)
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = buildString {
            append(item.type.label)
            if (item.releaseInfo.isNotBlank()) {
              append(" • ")
              append(item.releaseInfo.take(9))
            }
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
fun ContinueWatchingCard(
  entry: WatchHistoryEntity,
  onClick: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier
) {
  val progress = if (entry.durationMs > 0L) {
    (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0.15f
  }

  TvFocusableSurface(
    onClick = onClick,
    modifier = modifier
      .testTag("continue_card_${entry.key}")
      .width(248.dp),
    shape = RoundedCornerShape(14.dp),
    focusedScale = 1.04f
  ) { isFocused ->
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 9f)
          .background(CinemaSurfaceHigh)
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_hero_fallback),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
          alpha = 0.45f
        )
        val imageUrl = entry.backdropUrl ?: entry.posterUrl
        if (!imageUrl.isNullOrBlank()) {
          AsyncImage(
            model = imageUrl,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, CinemaObsidian.copy(alpha = 0.85f))
              )
            )
        )

        IconButton(
          onClick = onRemove,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp)
            .size(40.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Remove from continue watching",
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
          )
        }

        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .size(44.dp)
            .clip(CircleShape)
            .background(if (isFocused) ProjectorAmber else CinemaObsidian.copy(alpha = 0.72f))
            .border(1.5.dp, ProjectorAmber, CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Resume ${entry.title}",
            tint = if (isFocused) CinemaObsidian else ProjectorAmber,
            modifier = Modifier.size(26.dp)
          )
        }

        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(4.dp),
          color = ProjectorAmber,
          trackColor = CinemaOutline
        )
      }

      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(
          text = entry.title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (entry.subtitle.isNotBlank()) {
          Spacer(Modifier.height(2.dp))
          Text(
            text = entry.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

fun formatDurationMs(ms: Long): String {
  val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    String.format("%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format("%02d:%02d", minutes, seconds)
  }
}

fun formatBytes(bytes: Long): String {
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format("%.1f KB", kb)
  val mb = kb / 1024.0
  if (mb < 1024.0) return String.format("%.1f MB", mb)
  return String.format("%.2f GB", mb / 1024.0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamSourceMetadataRow(
  stream: StreamSource,
  modifier: Modifier = Modifier
) {
  val hasMeta = stream.seeders != null ||
    !stream.fileSize.isNullOrBlank() ||
    stream.audioLanguages.isNotEmpty() ||
    !stream.indexer.isNullOrBlank()
  if (!hasMeta) return

  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    stream.seeders?.let { seeds ->
      val seedColor = when {
        seeds >= 20 -> StreamReadyEmerald
        seeds >= 5 -> ProjectorAmber
        else -> TerracottaAccent
      }
      StreamMetaPill(
        text = "$seeds seeds",
        accentColor = seedColor
      )
    }

    stream.fileSize?.takeIf { it.isNotBlank() }?.let { size ->
      StreamMetaPill(
        text = size,
        accentColor = MaterialTheme.colorScheme.onSurface
      )
    }

    if (stream.audioLanguages.isNotEmpty()) {
      StreamMetaPill(
        text = "Audio: ${stream.audioLanguages.joinToString(" • ")}",
        accentColor = ProjectorAmber
      )
    }

    stream.indexer?.takeIf { it.isNotBlank() }?.let { indexer ->
      StreamMetaPill(
        text = indexer,
        accentColor = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun StreamMetaPill(
  text: String,
  accentColor: Color
) {
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(6.dp))
      .background(accentColor.copy(alpha = 0.14f))
      .padding(horizontal = 7.dp, vertical = 3.dp)
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = accentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

enum class StreamSortOption(val label: String) {
  DEFAULT("Default"),
  SEEDERS("Seeders"),
  QUALITY("Quality");

  fun next(): StreamSortOption {
    val all = entries
    return all[(ordinal + 1) % all.size]
  }
}

private fun qualityRank(badge: String): Int = when (badge.uppercase()) {
  "4K" -> 5
  "1080P" -> 4
  "720P" -> 3
  "480P" -> 2
  "HLS", "HD" -> 1
  else -> 0
}

fun filterAndSortStreams(
  streams: List<StreamSource>,
  qualityFilter: String,
  sortOption: StreamSortOption
): List<StreamSource> {
  val filtered = if (qualityFilter == "All") {
    streams
  } else {
    streams.filter { it.qualityBadge.equals(qualityFilter, ignoreCase = true) }
  }
  return when (sortOption) {
    StreamSortOption.DEFAULT -> filtered
    StreamSortOption.SEEDERS -> filtered.sortedWith(
      compareByDescending<StreamSource> { it.seeders ?: -1 }
        .thenByDescending { qualityRank(it.qualityBadge) }
    )
    StreamSortOption.QUALITY -> filtered.sortedWith(
      compareByDescending<StreamSource> { qualityRank(it.qualityBadge) }
        .thenByDescending { it.seeders ?: -1 }
    )
  }
}

@Composable
fun StreamFilterSortBar(
  streams: List<StreamSource>,
  qualityFilter: String,
  onQualityFilterChange: (String) -> Unit,
  sortOption: StreamSortOption,
  onSortOptionChange: (StreamSortOption) -> Unit,
  modifier: Modifier = Modifier
) {
  val availableQualities = remember(streams) {
    val preferredOrder = listOf("4K", "1080p", "720p", "480p", "HLS", "HD")
    val present = streams.mapNotNull { it.qualityBadge.takeIf(String::isNotBlank) }.distinct()
    val sorted = preferredOrder.filter { p -> present.any { it.equals(p, ignoreCase = true) } } +
      present.filter { p -> preferredOrder.none { it.equals(p, ignoreCase = true) } }
    listOf("All") + sorted
  }

  LazyRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    item(key = "sort_toggle") {
      CinemaChip(
        label = "Sort: ${sortOption.label}",
        selected = sortOption != StreamSortOption.DEFAULT,
        onClick = { onSortOptionChange(sortOption.next()) },
        tag = "stream_sort_toggle",
        compact = true
      )
    }

    items(availableQualities, key = { "q_$it" }) { quality ->
      CinemaChip(
        label = quality,
        selected = qualityFilter.equals(quality, ignoreCase = true),
        onClick = { onQualityFilterChange(quality) },
        tag = "stream_filter_$quality",
        compact = true
      )
    }
  }
}
