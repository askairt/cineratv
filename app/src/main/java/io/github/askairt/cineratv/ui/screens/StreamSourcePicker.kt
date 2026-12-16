package io.github.askairt.cineratv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.data.stream.StreamLens
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamQueryState
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.StreamSourceMetadataRow
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.LocalUiMetrics
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent

/** Panel slide time. Long enough to read as motion on a TV, short enough not to delay input. */
private const val PANEL_SLIDE_MS = 220
private const val PANEL_FADE_MS = 180

/** Links shown per provider before the group collapses behind a "Show N more" row. */
private const val MAX_VISIBLE_PER_GROUP = 4

/**
 * How a source is labelled and coloured. The picker is not torrent-only: a
 * direct file, a magnet and an "open Netflix" pointer are three different
 * actions, so they get three different treatments instead of a shared badge.
 */
private enum class SourceFamily(val label: String, val accent: Color) {
  PLAY("Playable", StreamReadyEmerald),
  TORRENT("Torrent", TerracottaAccent),
  OFFICIAL("Official", ProjectorAmber);

  companion object {
    fun of(stream: StreamSource): SourceFamily = when (stream.kind) {
      StreamKind.MAGNET_OR_TORRENT -> TORRENT
      StreamKind.EXTERNAL_LINK -> OFFICIAL
      StreamKind.DIRECT_HTTP -> PLAY
    }
  }
}

private fun StreamSource.family(): SourceFamily = SourceFamily.of(this)

private fun qualityRank(badge: String): Int = when (badge.uppercase()) {
  "4K" -> 5
  "1080P" -> 4
  "720P" -> 3
  "480P" -> 2
  "HLS", "HD" -> 1
  else -> 0
}

/** Best stream of a group, used to rank whole sources against each other. */
private fun List<StreamSource>.bestRank(): Int =
  maxOfOrNull { qualityRank(it.qualityBadge) * 10_000 + (it.seeders ?: 0) } ?: 0

private data class SourceGroup(
  val name: String,
  val family: SourceFamily,
  val streams: List<StreamSource>
)

/**
 * Groups by the addon/provider that answered, because that is what a user
 * actually chooses between ("Torrentio", a scraper, the built-in catalogue) and
 * what the flat list was hiding. Groups are ordered by their best stream.
 */
private fun groupBySource(streams: List<StreamSource>): List<SourceGroup> =
  streams.groupBy { it.addonName.ifBlank { "Unknown source" } }
    .map { (name, list) ->
      val sorted = list.sortedWith(
        compareByDescending<StreamSource> { qualityRank(it.qualityBadge) }
          .thenByDescending { it.seeders ?: -1 }
      )
      SourceGroup(name, sorted.first().family(), sorted)
    }
    .sortedWith(
      // Built-in open catalogue leads; the rest by the strength of their best link.
      compareByDescending<SourceGroup> { if (it.family == SourceFamily.PLAY) 1 else 0 }
        .thenByDescending { it.streams.bestRank() }
    )

@Composable
private fun SourceBadge(stream: StreamSource) {
  val family = stream.family()
  val label = stream.qualityBadge.ifBlank {
    // Guide links have no quality; the service is the useful label there.
    when (family) {
      SourceFamily.OFFICIAL -> stream.externalService ?: "LINK"
      SourceFamily.TORRENT -> "TORRENT"
      SourceFamily.PLAY -> "FILE"
    }
  }
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .background(family.accent.copy(alpha = 0.18f))
      .padding(horizontal = 8.dp, vertical = 4.dp)
  ) {
    Text(
      text = label.take(12),
      style = MaterialTheme.typography.labelMedium,
      color = family.accent,
      maxLines = 1
    )
  }
}

/**
 * One row of the picker. Focus is the primary affordance on TV, so the amber
 * title/outline is driven by focus rather than always-on.
 */
@Composable
fun StreamSourceRow(
  stream: StreamSource,
  onClick: () -> Unit,
  tag: String
) {
  val family = stream.family()
  TvFocusableSurface(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag),
    shape = RoundedCornerShape(14.dp),
    focusedScale = 1.01f
  ) { isFocused ->
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(78.dp)
      ) {
        SourceBadge(stream)
        Spacer(Modifier.height(4.dp))
        Text(
          text = family.label.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stream.title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (stream.description.isNotBlank()) {
          Spacer(Modifier.height(2.dp))
          Text(
            text = stream.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(6.dp))
        StreamSourceMetadataRow(stream = stream)
      }

      Icon(
        imageVector = if (family == SourceFamily.OFFICIAL) {
          Icons.Filled.OpenInNew
        } else {
          Icons.Filled.PlayArrow
        },
        contentDescription = if (family == SourceFamily.OFFICIAL) "Open service" else "Play",
        tint = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(26.dp)
      )
    }
  }
}

/** Footer that unfolds the rest of a long provider group. */
@Composable
private fun MoreStreamsRow(count: Int, onClick: () -> Unit, tag: String) {
  TvFocusableSurface(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag),
    shape = RoundedCornerShape(12.dp)
  ) { isFocused ->
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 10.dp),
      horizontalArrangement = Arrangement.Center
    ) {
      Text(
        text = "Show $count more",
        style = MaterialTheme.typography.labelLarge,
        color = if (isFocused) ProjectorAmber else ProjectorAmber.copy(alpha = 0.75f)
      )
    }
  }
}

/**
 * The list itself: kind filters, source grouping, and progressive results.
 * Shared by the detail page picker and the in-player episode picker so both
 * behave identically.
 */
@Composable
fun StreamSourceList(
  streams: List<StreamSource>,
  onSelect: (StreamSource) -> Unit,
  modifier: Modifier = Modifier,
  tagPrefix: String = "stream"
) {
  // Ordering is a user preference, so it is read here rather than passed down
  // from two different screens that would each have to remember to pass it.
  val sortOrder = remember(streams) { StreamPrefs.sortOrder() }
  val ordered = remember(streams, sortOrder) {
    StreamLens.apply(
      streams = streams,
      allowedQualities = null,
      maxPerQuality = 0,
      order = sortOrder
    )
  }
  val groups = remember(ordered) { groupBySource(ordered) }
  val availableFamilies = remember(groups) { groups.map { it.family }.distinct() }

  var selectedFamily by remember { mutableStateOf<SourceFamily?>(null) }
  // A filter can outlive the list it applied to (retry, source switch). Fall
  // back to "all" rather than showing an empty screen with no explanation.
  val activeFamily = selectedFamily?.takeIf { it in availableFamilies }

  // Long provider groups are collapsed to their best few links; the row footer
  // expands one. Keyed by group name so a group that grows mid-search stays in
  // whichever state the user left it.
  val expandedGroups = remember { mutableStateOf(setOf<String>()) }

  val visibleGroups = remember(groups, activeFamily) {
    if (activeFamily == null) groups else groups.filter { it.family == activeFamily }
  }

  Column(modifier = modifier) {
    if (availableFamilies.size > 1) {
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        item(key = "family_all") {
          CinemaChip(
            // "All 24", not "All (24)": the sidebar is narrow, and parentheses
            // pushed the last chip past the panel edge.
            label = "All ${ordered.size}",
            selected = activeFamily == null,
            onClick = { selectedFamily = null },
            tag = "${tagPrefix}_filter_all",
            compact = true
          )
        }
        items(availableFamilies, key = { "family_${it.name}" }) { family ->
          val count = groups.filter { it.family == family }.sumOf { it.streams.size }
          CinemaChip(
            label = "${family.label} $count",
            selected = activeFamily == family,
            onClick = { selectedFamily = family },
            tag = "${tagPrefix}_filter_${family.name}",
            compact = true
          )
        }
      }
      Spacer(Modifier.height(10.dp))
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 8.dp)
    ) {
      visibleGroups.forEach { group ->
        item(key = "group_${group.name}") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = group.name,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            Text(
              text = group.family.label,
              style = MaterialTheme.typography.labelSmall,
              color = group.family.accent
            )
            Text(
              text = "${group.streams.size}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        val expanded = group.name in expandedGroups.value
        val shownStreams = if (expanded || group.streams.size <= MAX_VISIBLE_PER_GROUP) {
          group.streams
        } else {
          group.streams.take(MAX_VISIBLE_PER_GROUP)
        }
        items(shownStreams, key = { "${tagPrefix}_${it.id}" }) { stream ->
          StreamSourceRow(
            stream = stream,
            onClick = { onSelect(stream) },
            tag = "${tagPrefix}_item_${stream.id}"
          )
        }
        if (!expanded && group.streams.size > MAX_VISIBLE_PER_GROUP) {
          item(key = "group_more_${group.name}") {
            MoreStreamsRow(
              count = group.streams.size - MAX_VISIBLE_PER_GROUP,
              onClick = { expandedGroups.value = expandedGroups.value + group.name },
              tag = "${tagPrefix}_more_${group.name}"
            )
          }
        }
      }
    }
  }
}

/** Progress line shown while sources are still answering. */
@Composable
private fun SearchingSourcesRow(query: StreamQueryState) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    CircularProgressIndicator(
      color = ProjectorAmber,
      modifier = Modifier.size(18.dp),
      strokeWidth = 2.dp
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "Searching ${query.pendingSources.size} source(s)…",
        style = MaterialTheme.typography.labelMedium,
        color = ProjectorAmber
      )
      Text(
        text = query.pendingSources.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/**
 * Stream selection as an edge-anchored right sidebar that slides in over the
 * detail page.
 *
 * Two details make it read as a sidebar rather than a dialog: it is flush with
 * the right edge (no side margin, square right corners) and it spans the full
 * height. Rounding all four corners and insetting it — the previous version —
 * is what made it look like a floating card.
 *
 * [visible] is owned by the caller and not gated by an `if` at the call site,
 * so the exit animation can play while the panel is still composed.
 */
@Composable
fun StreamPickerPage(
  visible: Boolean,
  targetLabel: String,
  query: StreamQueryState,
  onSelectStream: (StreamSource) -> Unit,
  onRetry: () -> Unit,
  onOpenAddons: () -> Unit,
  onOpenMagnet: () -> Unit,
  onDismiss: () -> Unit
) {
  val showEmpty = query.finished && query.streams.isEmpty()

  Box(
    modifier = Modifier
      .fillMaxSize()
      .testTag("stream_picker_overlay")
  ) {
    // Scrim: only as dark as it needs to be. The detail page behind it is the
    // context for the choice being made, so it is kept legible.
    AnimatedVisibility(
      visible = visible,
      enter = fadeIn(animationSpec = tween(PANEL_FADE_MS)),
      exit = fadeOut(animationSpec = tween(PANEL_FADE_MS))
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(CinemaObsidian.copy(alpha = 0.38f))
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
        initialOffsetX = { width -> width },
        animationSpec = tween(PANEL_SLIDE_MS, easing = FastOutSlowInEasing)
      ),
      exit = slideOutHorizontally(
        targetOffsetX = { width -> width },
        animationSpec = tween(PANEL_SLIDE_MS, easing = FastOutSlowInEasing)
      ),
      modifier = Modifier.align(Alignment.CenterEnd)
    ) {
      // On a phone a 55% rail leaves ~200dp for stream rows, which is unusable;
      // the panel needs to take the screen there. It also drops the 340dp floor
      // that used to force the panel past the right edge on narrow phones.
      val compactUi = LocalUiMetrics.current.isCompact
      Surface(
        modifier = Modifier
          .then(
            if (compactUi) Modifier.fillMaxWidth(0.92f)
            else Modifier.widthIn(max = 560.dp, min = 340.dp).fillMaxWidth(0.55f)
          )
          .fillMaxHeight()
          // Focusable so the D-pad lands inside the panel instead of escaping to
          // the page behind the scrim.
          .focusable()
          .testTag("stream_picker_panel"),
        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
        // Translucent panel: the backdrop bleeds through just enough to keep the
        // page readable, without turning the text into noise.
        color = CinemaSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, ProjectorAmber.copy(alpha = 0.4f))
      ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 18.dp, vertical = 16.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Watch Sources",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = targetLabel,
              style = MaterialTheme.typography.bodySmall,
              color = ProjectorAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }

          if (!query.isSearching) {
            IconButton(
              onClick = onRetry,
              modifier = Modifier
                .size(44.dp)
                .testTag("stream_picker_refresh")
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Search again",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .size(44.dp)
              .testTag("stream_picker_close")
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close streams",
              tint = MaterialTheme.colorScheme.onSurface
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        TrimmedLinksLine(query)

        when {
          showEmpty -> Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.widthIn(max = 420.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.Extension,
                contentDescription = null,
                tint = ProjectorAmber,
                modifier = Modifier.size(36.dp)
              )
              Text(
                text = "No Sources Found",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
              )
              Text(
                text = if (query.resolvedSources.isEmpty()) {
                  "No stream addons or extensions are enabled. Install one under Addons, or open a magnet link directly."
                } else {
                  "Queried ${query.resolvedSources.size} source(s) and none returned a match for this title."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              if (query.errors.isNotEmpty()) {
                SourceErrorsBlock(query.errors)
              }
              Spacer(Modifier.height(4.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvActionButton(
                  label = "Addons",
                  icon = Icons.Filled.Extension,
                  onClick = onOpenAddons,
                  tag = "stream_empty_addons_cta"
                )
                TvActionButton(
                  label = "Magnet",
                  icon = Icons.Filled.Link,
                  onClick = onOpenMagnet,
                  primary = false,
                  tag = "stream_empty_magnet_cta"
                )
              }
            }
          }

          query.streams.isEmpty() -> Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              CircularProgressIndicator(color = ProjectorAmber)
              Text(
                text = "Asking ${query.pendingSources.size} source(s)…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          else -> {
            if (query.isSearching && !query.finished) {
              SearchingSourcesRow(query)
              Spacer(Modifier.height(8.dp))
            }
            StreamSourceList(
              streams = query.streams,
              onSelect = onSelectStream,
              modifier = Modifier.weight(1f),
              tagPrefix = "stream"
            )
            if (query.errors.isNotEmpty()) {
              Spacer(Modifier.height(6.dp))
              SourceErrorsBlock(query.errors)
            }
          }
        }
        }
      }
    }
  }
}

/** Tells the user how much of a huge result set the limits removed. */
@Composable
private fun TrimmedLinksLine(query: StreamQueryState) {
  val hidden = query.rawStreamCount - query.streams.size
  if (hidden <= 0) return
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      text = "$hidden trimmed",
      style = MaterialTheme.typography.labelSmall,
      color = ProjectorAmber,
      maxLines = 1
    )
    Text(
      text = "by Stream List Limits",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
  Spacer(Modifier.height(6.dp))
}

@Composable
private fun SourceErrorsBlock(errors: List<String>) {
  // Not collapsible: a silent failure looks identical to "no results", and the
  // error line is the only thing that tells the user which source died.
  Text(
    text = errors.joinToString("  ·  "),
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.error,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.fillMaxWidth()
  )
}
