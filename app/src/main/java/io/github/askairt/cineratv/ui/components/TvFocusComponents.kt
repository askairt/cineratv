package io.github.askairt.cineratv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.LocalUiMetrics
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald

/**
 * Editorial TV / D-Pad surface: zero neon glow, zero colored shadow.
 *
 * Focus is drawn with [editorialDoubleRing] — a crisp 2dp outer ring separated
 * from the content by a 2dp canvas gap and a restrained 1.04f spring lift.
 * Unfocused cards keep a single 1dp hairline border.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFocusableSurface(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onLongClick: (() -> Unit)? = null,
  onFocused: (() -> Unit)? = null,
  shape: Shape = RoundedCornerShape(10.dp),
  containerColor: Color = MaterialTheme.colorScheme.surface,
  focusedContainerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
  focusedScale: Float = 1.04f,
  @Suppress("UNUSED_PARAMETER") borderWidth: Dp = 2.dp,
  content: @Composable (isFocused: Boolean) -> Unit
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()

  LaunchedEffect(isFocused) {
    if (isFocused) onFocused?.invoke()
  }

  val bg by animateColorAsState(
    targetValue = if (isFocused) focusedContainerColor else containerColor,
    label = "tv_focus_bg"
  )

  val clickModifier = if (onLongClick != null) {
    Modifier
      .onPreviewKeyEvent { keyEvent ->
        if (keyEvent.type == KeyEventType.KeyDown &&
          keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_MENU
        ) {
          onLongClick()
          true
        } else {
          false
        }
      }
      .combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick
      )
  } else {
    Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
  }

  Box(
    modifier = modifier.editorialDoubleRing(
      focused = isFocused,
      shape = shape,
      scaleOnFocus = focusedScale
    )
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .then(clickModifier),
      shape = shape,
      color = bg
    ) {
      content(isFocused)
    }
  }
}

@Composable
fun TvActionButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  primary: Boolean = true,
  tag: String = "tv_action_button",
  focusRequester: FocusRequester? = null
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val compactUi = LocalUiMetrics.current.isCompact
  val buttonShape = RoundedCornerShape(12.dp)
  val containerColor = when {
    primary -> MaterialTheme.colorScheme.primary
    isFocused -> CinemaSurfaceElevated
    else -> CinemaSurfaceHigh.copy(alpha = 0.9f)
  }
  val contentColor = if (primary) {
    MaterialTheme.colorScheme.onPrimary
  } else {
    MaterialTheme.colorScheme.onSurface
  }

  Box(
    modifier = modifier
      .testTag(tag)
      .editorialDoubleRing(focused = isFocused, shape = buttonShape, scaleOnFocus = 1.03f)
  ) {
    Surface(
      modifier = Modifier
        .heightIn(min = if (compactUi) 40.dp else 46.dp)
        .clip(buttonShape)
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
      shape = buttonShape,
      color = containerColor
    ) {
      Row(
        modifier = Modifier.padding(
          horizontal = if (compactUi) 14.dp else 18.dp,
          vertical = if (compactUi) 9.dp else 11.dp
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
      ) {
        if (icon != null) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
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
}

@Composable
fun CinemaChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tag: String = "cinema_chip",
  compact: Boolean = false,
  dense: Boolean = false
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val compactUi = LocalUiMetrics.current.isCompact
  val chipShape = RoundedCornerShape(24.dp)
  val bgColor = when {
    selected -> MaterialTheme.colorScheme.primary
    isFocused -> CinemaSurfaceElevated
    else -> CinemaSurfaceHigh
  }
  val fgColor = if (selected) {
    MaterialTheme.colorScheme.onPrimary
  } else {
    MaterialTheme.colorScheme.onSurface
  }

  Box(
    modifier = modifier
      .testTag(tag)
      .editorialDoubleRing(focused = isFocused, shape = chipShape, scaleOnFocus = 1.04f)
  ) {
    Surface(
      modifier = Modifier
        .heightIn(min = if (dense) 34.dp else if (compactUi) 36.dp else 44.dp)
        .clip(chipShape)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
      shape = chipShape,
      color = bgColor,
      border = if (selected && !isFocused) BorderStroke(1.dp, ProjectorAmber) else null
    ) {
      Box(
        modifier = Modifier.padding(
          horizontal = when {
            dense -> 10.dp
            compactUi && compact -> 10.dp
            compactUi -> 14.dp
            compact -> 12.dp
            else -> 18.dp
          },
          vertical = when {
            dense -> 3.dp
            compactUi && compact -> 4.dp
            compactUi -> 8.dp
            compact -> 6.dp
            else -> 10.dp
          }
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
}

@Composable
fun MediaPosterCard(
  item: MediaItem,
  onClick: () -> Unit,
  onFocused: () -> Unit,
  modifier: Modifier = Modifier,
  cardWidth: Dp = 128.dp,
  isInLibrary: Boolean = false,
  onOpenDetails: (() -> Unit)? = null,
  onToggleLibrary: (() -> Unit)? = null
) {
  val compact = LocalUiMetrics.current.isCompact
  val resolvedWidth = if (compact) 108.dp else cardWidth
  var menuExpanded by remember { mutableStateOf(false) }
  val hasContextMenu = onOpenDetails != null || onToggleLibrary != null

  Box(modifier = modifier) {
    TvFocusableSurface(
      onClick = onClick,
      onLongClick = if (hasContextMenu) { { menuExpanded = true } } else null,
      onFocused = onFocused,
      modifier = Modifier
        .testTag("poster_card_${item.id}")
        .width(resolvedWidth),
      shape = RoundedCornerShape(10.dp),
      focusedScale = 1.04f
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
                colors = listOf(Color.Transparent, Color.Transparent, CinemaObsidian.copy(alpha = 0.82f))
              )
            )
        )

        if (item.imdbRating.isNotBlank()) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(CinemaObsidian.copy(alpha = 0.80f))
              .padding(horizontal = 5.dp, vertical = 2.dp)
          ) {
            Text(
              text = item.imdbRating,
              style = MaterialTheme.typography.labelSmall,
              color = AlabasterText,
              maxLines = 1
            )
          }
        }

        if (item.isOpenCinema) {
          Box(
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(CinemaObsidian.copy(alpha = 0.82f))
              .padding(horizontal = 5.dp, vertical = 2.dp)
          ) {
            Text(
              text = "FREE HD",
              style = MaterialTheme.typography.labelSmall,
              color = StreamReadyEmerald,
              maxLines = 1
            )
          }
        }

        if (isFocused) {
          Box(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(6.dp)
              .size(24.dp)
              .clip(CircleShape)
              .background(ProjectorAmber),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = null,
              tint = CinemaObsidian,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp)
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isFocused) AlabasterText else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(1.dp))
        Text(
          text = buildString {
            val typeTag = if (compact && item.type.label.equals("TV Show", ignoreCase = true)) {
              "TV"
            } else {
              item.type.label.uppercase()
            }
            append(typeTag)
            if (item.releaseInfo.isNotBlank()) {
              append(" · ")
              append(item.releaseInfo.take(4))
            }
            item.providerName?.takeIf { it.isNotBlank() }?.let { provider ->
              append(" · ")
              append(provider)
            }
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }

  if (hasContextMenu) {
    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
      modifier = Modifier.background(CinemaSurface)
    ) {
      if (onOpenDetails != null) {
        CardContextMenuItem(
          label = "Details",
          icon = Icons.Filled.Info,
          onClick = {
            menuExpanded = false
            onOpenDetails()
          }
        )
      }
      if (onToggleLibrary != null) {
        CardContextMenuItem(
          label = if (isInLibrary) "Remove from Library" else "Add to Library",
          icon = if (isInLibrary) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd,
          onClick = {
            menuExpanded = false
            onToggleLibrary()
          }
        )
      }
    }
  }
  }
}

@Composable
private fun CardContextMenuItem(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  tint: Color = MaterialTheme.colorScheme.onSurface
) {
  DropdownMenuItem(
    text = {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = tint
      )
    },
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint.copy(alpha = 0.85f),
        modifier = Modifier.size(18.dp)
      )
    },
    onClick = onClick
  )
}

@Composable
fun ContinueWatchingCard(
  entry: WatchHistoryEntity,
  onClick: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
  onOpenDetails: (() -> Unit)? = null,
  onRemoveFromLibrary: (() -> Unit)? = null,
  onMarkWatched: (() -> Unit)? = null
) {
  val progress = if (entry.durationMs > 0L) {
    (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0.15f
  }
  val episodeTag = remember(entry.subtitle, entry.episodeId) {
    val pattern = Regex("S(\\d+)\\s*E(\\d+)", RegexOption.IGNORE_CASE)
    val match = pattern.find(entry.subtitle) ?: entry.episodeId?.let { pattern.find(it) }
    match?.let {
      "S%02d·E%02d".format(it.groupValues[1].toInt(), it.groupValues[2].toInt())
    }
  }
  var menuExpanded by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
    TvFocusableSurface(
      onClick = onClick,
      onLongClick = { menuExpanded = true },
      modifier = Modifier
        .testTag("continue_card_${entry.key}")
        .width(212.dp)
        .height(119.dp),
      shape = RoundedCornerShape(10.dp),
      focusedScale = 1.04f
    ) { isFocused ->
    Box(
      modifier = Modifier
        .fillMaxSize()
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
              listOf(Color.Transparent, CinemaObsidian.copy(alpha = 0.88f))
            )
          )
      )

      IconButton(
        onClick = onRemove,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(2.dp)
          .size(32.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = "Remove from continue watching",
          tint = AlabasterText.copy(alpha = 0.85f),
          modifier = Modifier.size(16.dp)
        )
      }

      Column(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .fillMaxWidth()
          .padding(start = 10.dp, end = 10.dp, bottom = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          if (episodeTag != null) {
            Text(
              text = episodeTag,
              style = MaterialTheme.typography.labelSmall,
              color = ProjectorAmber,
              maxLines = 1
            )
          }
          if (entry.subtitle.isNotBlank() && episodeTag == null) {
            Text(
              text = entry.subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Text(
          text = entry.title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isFocused) AlabasterText else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(3.dp)
          .background(AlabasterText.copy(alpha = 0.12f))
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth(progress)
            .height(3.dp)
            .background(ProjectorAmber)
        )
      }
    }
  }

  DropdownMenu(
    expanded = menuExpanded,
    onDismissRequest = { menuExpanded = false },
    modifier = Modifier.background(CinemaSurface)
  ) {
    if (onOpenDetails != null) {
      CardContextMenuItem(
        label = "Details",
        icon = Icons.Filled.Info,
        onClick = {
          menuExpanded = false
          onOpenDetails()
        }
      )
    }
    CardContextMenuItem(
      label = "Clear Progress",
      icon = Icons.Filled.DeleteOutline,
      onClick = {
        menuExpanded = false
        onRemove()
      }
    )
    if (onRemoveFromLibrary != null) {
      CardContextMenuItem(
        label = "Remove from Library",
        icon = Icons.Filled.BookmarkRemove,
        onClick = {
          menuExpanded = false
          onRemoveFromLibrary()
        }
      )
    }
    if (onMarkWatched != null) {
      CardContextMenuItem(
        label = "Mark as Watched",
        icon = Icons.Filled.CheckCircle,
        tint = ProjectorAmber,
        onClick = {
          menuExpanded = false
          onMarkWatched()
        }
      )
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
