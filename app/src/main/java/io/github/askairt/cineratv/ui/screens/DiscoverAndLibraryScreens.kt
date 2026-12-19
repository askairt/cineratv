package io.github.askairt.cineratv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.ContinueWatchingCard
import io.github.askairt.cineratv.ui.components.MediaPosterCard
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.viewmodel.DiscoverViewModel
import io.github.askairt.cineratv.ui.viewmodel.HomeViewModel

@Composable
fun DiscoverScreen(
  viewModel: DiscoverViewModel,
  isWideLayout: Boolean,
  onOpenDetail: (MediaType, String) -> Unit,
  onOpenProviderDetail: (String, String) -> Unit,
  modifier: Modifier = Modifier
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val pad = if (isWideLayout) 28.dp else 16.dp
  var categoryMenuExpanded by remember { mutableStateOf(false) }
  var providerMenuExpanded by remember { mutableStateOf(false) }
  val categoryEnabled = state.selectedProvider == null

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(top = 10.dp)
  ) {
    // Compact Header: Search + Movies/Series + Category Dropdown
    Column(
      modifier = Modifier.padding(horizontal = pad),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Surface(
          modifier = Modifier
            .weight(1f)
            .height(40.dp),
          shape = RoundedCornerShape(10.dp),
          color = CinemaSurfaceHigh,
          border = BorderStroke(1.dp, CinemaOutline)
        ) {
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = null,
              tint = ProjectorAmber,
              modifier = Modifier.size(18.dp)
            )
            Box(
              modifier = Modifier.weight(1f),
              contentAlignment = Alignment.CenterStart
            ) {
              if (state.query.isEmpty()) {
                Text(
                  text = "Search movies or TV shows…",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              BasicTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                  color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(ProjectorAmber),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("discover_search_input")
              )
            }
            if (state.query.isNotBlank()) {
              IconButton(
                onClick = viewModel::clearSearch,
                modifier = Modifier.size(28.dp)
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Clear search",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp)
                )
              }
            }
          }
        }

        Surface(
          modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { viewModel.submitSearch() }
            .testTag("discover_search_button"),
          shape = RoundedCornerShape(10.dp),
          color = ProjectorAmber
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = "Search",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        CinemaChip(
          label = "Movies",
          selected = state.selectedType == MediaType.MOVIE,
          onClick = { viewModel.selectType(MediaType.MOVIE) },
          tag = "discover_type_movies",
          compact = true
        )
        CinemaChip(
          label = "Series",
          selected = state.selectedType == MediaType.SERIES,
          onClick = { viewModel.selectType(MediaType.SERIES) },
          tag = "discover_type_series",
          compact = true
        )

        Spacer(Modifier.weight(1f))

        Box {
          Surface(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .clickable(enabled = categoryEnabled) { categoryMenuExpanded = true }
              .testTag("discover_category_dropdown"),
            shape = RoundedCornerShape(10.dp),
            color = CinemaSurfaceHigh,
            border = BorderStroke(
              1.dp,
              if (state.selectedGenre != "All" && state.query.isBlank()) ProjectorAmber else CinemaOutline
            )
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = when {
                  !categoryEnabled -> "Category: —"
                  state.selectedGenre == "All" -> "Category: All"
                  else -> state.selectedGenre
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (categoryEnabled && state.selectedGenre != "All" && state.query.isBlank()) {
                  ProjectorAmber
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
              )
              Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Select category",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          DropdownMenu(
            expanded = categoryMenuExpanded,
            onDismissRequest = { categoryMenuExpanded = false },
            modifier = Modifier.background(CinemaSurface)
          ) {
            viewModel.genres.forEach { genre ->
              val isSelected = state.selectedGenre == genre && state.query.isBlank()
              DropdownMenuItem(
                text = {
                  Text(
                    text = genre,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) ProjectorAmber else MaterialTheme.colorScheme.onSurface
                  )
                },
                trailingIcon = {
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = null,
                      tint = ProjectorAmber,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                },
                onClick = {
                  categoryMenuExpanded = false
                  viewModel.selectGenre(genre)
                }
              )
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
          text = "Source",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box {
          Surface(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .clickable { providerMenuExpanded = true }
              .testTag("discover_provider_dropdown"),
            shape = RoundedCornerShape(10.dp),
            color = CinemaSurfaceHigh,
            border = BorderStroke(
              1.dp,
              if (state.selectedProvider != null) ProjectorAmber else CinemaOutline
            )
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = state.selectedProvider ?: "Cinemeta",
                style = MaterialTheme.typography.labelMedium,
                color = if (state.selectedProvider != null) {
                  ProjectorAmber
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Select source",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          DropdownMenu(
            expanded = providerMenuExpanded,
            onDismissRequest = { providerMenuExpanded = false },
            modifier = Modifier.background(CinemaSurface)
          ) {
            DropdownMenuItem(
              text = {
                Text(
                  text = "Cinemeta",
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (state.selectedProvider == null) {
                    ProjectorAmber
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  }
                )
              },
              trailingIcon = {
                if (state.selectedProvider == null) {
                  Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = ProjectorAmber,
                    modifier = Modifier.size(16.dp)
                  )
                }
              },
              onClick = {
                providerMenuExpanded = false
                viewModel.selectProvider(null)
              }
            )
            state.providerFilters.forEach { provider ->
              val isSelected = state.selectedProvider == provider
              DropdownMenuItem(
                text = {
                  Text(
                    text = provider,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) ProjectorAmber else MaterialTheme.colorScheme.onSurface
                  )
                },
                trailingIcon = {
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = null,
                      tint = ProjectorAmber,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                },
                onClick = {
                  providerMenuExpanded = false
                  viewModel.selectProvider(provider)
                }
              )
            }
            if (state.providerFilters.isEmpty()) {
              DropdownMenuItem(
                text = {
                  Text(
                    text = "No plugins loaded — tap to refresh",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                },
                onClick = {
                  providerMenuExpanded = false
                  viewModel.refreshProviderFilters()
                }
              )
            }
            if (state.providerFilters.isNotEmpty()) {
              Text(
                text = "Stream-only addons such as Torrentio have no catalogue and cannot filter Discover.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                  .padding(horizontal = 12.dp, vertical = 8.dp)
                  .width(240.dp)
              )
            }
          }
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    when {
      state.isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = ProjectorAmber)
        }
      }
      state.errorMessage != null && state.items.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = state.errorMessage ?: "Search failed",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            TvActionButton(
              label = "Retry",
              onClick = viewModel::loadCatalog,
              tag = "discover_retry_button"
            )
          }
        }
      }
      state.items.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = "No titles matched your filter. Try another search term.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
      else -> {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = if (isWideLayout) 158.dp else 138.dp),
          contentPadding = PaddingValues(horizontal = pad, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
          modifier = Modifier
            .fillMaxSize()
            .testTag("discover_results_grid")
        ) {
          items(state.items, key = { "${it.type.apiValue}_${it.id}" }) { media ->
            MediaPosterCard(
              item = media,
              onClick = {
                val provider = media.providerName
                val providerUrl = media.providerUrl
                if (provider != null && providerUrl != null) {
                  onOpenProviderDetail(provider, providerUrl)
                } else {
                  onOpenDetail(media.type, media.id)
                }
              },
              onFocused = {}
            )
          }
        }
      }
    }
  }
}

@Composable
fun LibraryScreen(
  homeViewModel: HomeViewModel,
  isWideLayout: Boolean,
  onOpenDetail: (MediaType, String) -> Unit,
  onResumePlayback: (PlaybackRequest) -> Unit,
  onGoDiscover: () -> Unit,
  modifier: Modifier = Modifier
) {
  val libraryItems by homeViewModel.libraryItems.collectAsStateWithLifecycle()
  val continueWatching by homeViewModel.continueWatching.collectAsStateWithLifecycle()
  val pad = if (isWideLayout) 28.dp else 16.dp

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(top = 18.dp)
  ) {
    Column(modifier = Modifier.padding(horizontal = pad)) {
      Text(
        text = "My Library",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Saved locally on this device • No sign-in required",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    if (continueWatching.isNotEmpty()) {
      Spacer(Modifier.height(18.dp))
      Text(
        text = "Continue Watching",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = pad)
      )
      Spacer(Modifier.height(10.dp))
      LazyRow(
        contentPadding = PaddingValues(horizontal = pad, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        items(continueWatching, key = { it.key }) { entry ->
          ContinueWatchingCard(
            entry = entry,
            onClick = {
              onResumePlayback(
                PlaybackRequest(
                  title = entry.title,
                  subtitle = entry.subtitle,
                  mediaId = entry.mediaId,
                  mediaType = MediaType.fromApi(entry.mediaType),
                  episodeId = entry.episodeId,
                  posterUrl = entry.posterUrl,
                  backdropUrl = entry.backdropUrl,
                  logoUrl = if (entry.mediaId.startsWith("tt")) {
                    "https://images.metahub.space/logo/medium/${entry.mediaId}/img"
                  } else {
                    null
                  },
                  streamUrl = entry.streamUrl,
                  magnetUri = entry.magnetUri,
                  fileIdx = entry.fileIdx,
                  startPositionMs = entry.positionMs
                )
              )
            },
            onRemove = { homeViewModel.removeContinueWatching(entry.key) }
          )
        }
      }
    }

    Spacer(Modifier.height(18.dp))

    if (libraryItems.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = pad),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Filled.Bookmarks,
            contentDescription = null,
            tint = ProjectorAmber.copy(alpha = 0.8f),
            modifier = Modifier.size(56.dp)
          )
          Spacer(Modifier.height(12.dp))
          Text(
            text = "Your Library is Empty",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = "Bookmark movies and TV series from Home or Discover to keep them handy here.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(Modifier.height(18.dp))
          TvActionButton(
            label = "Explore Catalog",
            icon = Icons.Filled.Explore,
            onClick = onGoDiscover,
            tag = "library_explore_cta"
          )
        }
      }
    } else {
      Text(
        text = "Saved Watchlist (${libraryItems.size})",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = pad)
      )
      Spacer(Modifier.height(10.dp))
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (isWideLayout) 158.dp else 138.dp),
        contentPadding = PaddingValues(horizontal = pad, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
          .fillMaxSize()
          .testTag("library_grid")
      ) {
        items(libraryItems, key = { it.id }) { item ->
          MediaPosterCard(
            item = item,
            onClick = { onOpenDetail(item.type, item.id) },
            onFocused = {}
          )
        }
      }
    }
  }
}
