package io.github.askairt.cineratv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface

/**
 * Limits that apply to every stream search, torrent addons and CloudStream
 * extension providers alike. A single addon can return 250 releases for one
 * film, and the picker becomes a scroll wall; these settings trim the result set
 * before it is rendered.
 *
 * Shared by the Addons screen and App Settings so the two cannot drift into
 * different copies of the same preference.
 *
 * The quality chips are one unified allow-list: whatever is ticked here is what
 * both source families show. There is no second, inverted provider list.
 */
@Composable
internal fun StreamPreferencesCard(
  allowedQualities: Set<String>,
  maxPerQuality: Int,
  sortOrder: StreamSortOrder,
  onToggleQuality: (String, Boolean) -> Unit,
  onMaxPerQuality: (Int) -> Unit,
  onSortOrder: (StreamSortOrder) -> Unit,
  modifier: Modifier = Modifier,
  title: String = "Stream List Limits",
  description: String = "Applies to every stream search: torrent/Stremio addons and " +
    "CloudStream extension providers. Trimming happens while sources are collected, so a " +
    "250-link addon never builds a 250-row list."
) {
  // An empty set means "nothing restricted": show every chip as enabled so the
  // user is not confronted with ten greyed-out toggles on first visit.
  val enabledQualities = allowedQualities.ifEmpty { StreamPrefs.ALL_QUALITIES.toSet() }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp),
    shape = RoundedCornerShape(18.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Text(
        text = "Qualities shown",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(StreamPrefs.ALL_QUALITIES, key = { "quality_$it" }) { quality ->
          CinemaChip(
            label = quality,
            selected = quality in enabledQualities,
            onClick = { onToggleQuality(quality, quality !in enabledQualities) },
            tag = "stream_quality_$quality",
            compact = true
          )
        }
      }
      Text(
        text = "One unified filter for torrents and CloudStream providers. Unticked qualities " +
          "disappear from both, here and on the Watch Source page. HDR copies follow the " +
          "quality they are in.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Text(
        text = "Max links per quality: " + if (maxPerQuality == 0) "unlimited" else "$maxPerQuality",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        // Pre-baked steps: a free numeric field on a TV remote is unusable.
        listOf(0, 3, 5, 10, 20, 30).forEach { value ->
          CinemaChip(
            label = if (value == 0) "All" else "$value",
            selected = maxPerQuality == value,
            onClick = { onMaxPerQuality(value) },
            tag = "stream_max_$value",
            compact = true
          )
        }
      }
      Text(
        text = "Keeps the most-seeded torrent link of each quality and caps each provider's " +
          "links per quality. Guide links (Netflix, Prime Video…) are shown on the title page " +
          "instead of here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Text(
        text = "Sort by",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(StreamSortOrder.entries.toList(), key = { "sort_${it.name}" }) { order ->
          CinemaChip(
            label = order.label,
            selected = sortOrder == order,
            onClick = { onSortOrder(order) },
            tag = "stream_sort_${order.name}",
            compact = true
          )
        }
      }
    }
  }
}