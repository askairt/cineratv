package io.github.askairt.cineratv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.local.decodeHeadersJson
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.DiscoverFilters
import io.github.askairt.cineratv.model.DiscoverSourceOption
import io.github.askairt.cineratv.model.DiscoverSourceKind
import io.github.askairt.cineratv.model.DiscoverSources
import io.github.askairt.cineratv.model.DiscoverSort
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.ContinueWatchingCard
import io.github.askairt.cineratv.ui.components.MediaPosterCard
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.components.formatDurationMs
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.AlertCrimson
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.OutfitFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.viewmodel.DiscoverViewModel
import io.github.askairt.cineratv.ui.viewmodel.HomeViewModel

private enum class DiscoverYearRange(
  val label: String,
  val start: Int?,
  val end: Int?
) {
  ANY("Any", null, null),
  Y2020S("2020s", 2020, 2029),
  Y2010S("2010s", 2010, 2019),
  Y2000S("2000s", 2000, 2009),
  Y1990S("1990s", 1990, 1999),
  Y1980S("1980s", 1980, 1989)
}

private enum class DiscoverMinRating(val label: String, val min: Float?) {
  ANY("Any", null),
  R6("6+", 6f),
  R7("7+", 7f),
  R8("8+", 8f)
}

@Composable
fun DiscoverScreen(
  viewModel: DiscoverViewModel,
  isWideLayout: Boolean,
  onOpenDetail: (MediaType, String) -> Unit,
  onOpenProviderDetail: (String, String) -> Unit,
  modifier: Modifier = Modifier,
  libraryIds: Set<String> = emptySet(),
  onToggleLibrary: ((MediaItem) -> Unit)? = null
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val kidsSettings by KidsModePrefs.settings.collectAsStateWithLifecycle()
  val kidsMode = kidsSettings.enabled
  val pad = if (isWideLayout) 28.dp else 16.dp
  var providerMenuExpanded by remember { mutableStateOf(false) }
  var sortMode by rememberSaveable { mutableStateOf(DiscoverSort.POPULAR.name) }
  val sort = DiscoverSort.entries.firstOrNull { it.name == sortMode } ?: DiscoverSort.POPULAR
  var yearRangeName by rememberSaveable { mutableStateOf(DiscoverYearRange.ANY.name) }
  val yearRange = DiscoverYearRange.entries.firstOrNull { it.name == yearRangeName }
    ?: DiscoverYearRange.ANY
  var minRatingName by rememberSaveable { mutableStateOf(DiscoverMinRating.ANY.name) }
  val minRating = DiscoverMinRating.entries.firstOrNull { it.name == minRatingName }
    ?: DiscoverMinRating.ANY

  val sortedItems = remember(state.items, sort, yearRange, minRating) {
    DiscoverFilters.apply(
      items = state.items,
      yearStart = yearRange.start,
      yearEnd = yearRange.end,
      minRating = minRating.min,
      sort = sort
    )
  }

  LaunchedEffect(kidsMode) {
    if (kidsMode) viewModel.enterKidsMode()
  }

  val openItem: (MediaItem) -> Unit = { media ->
    val provider = media.providerName
    val providerUrl = media.providerUrl
    if (provider != null && providerUrl != null) {
      onOpenProviderDetail(provider, providerUrl)
    } else {
      onOpenDetail(media.type, media.id)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("discover_screen")
  ) {
    // Sticky 52dp command bar: pill search + provider source switcher
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(52.dp)
        .background(CinemaObsidian)
        .padding(horizontal = pad),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Surface(
        modifier = Modifier
          .weight(1f)
          .height(38.dp),
        shape = RoundedCornerShape(999.dp),
        color = CinemaSurfaceHigh,
        border = BorderStroke(1.dp, AlabasterText.copy(alpha = 0.07f))
      ) {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
          Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
          ) {
            if (state.query.isEmpty()) {
              Text(
                text = if (kidsMode) "Search Family & Animation titles…" else "Search movies or TV shows…",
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
              modifier = Modifier.size(24.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Clear search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
              )
            }
          }
        }
      }

      Surface(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .clickable { viewModel.submitSearch() }
          .testTag("discover_search_button"),
        shape = CircleShape,
        color = ProjectorAmber
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = "Search",
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(17.dp)
          )
        }
      }

      if (!kidsMode) {
      Box {
        val selectedSourceOption = state.sources.firstOrNull { it.key == state.selectedSource }
          ?: DiscoverSources.stremioOption()
        val sourceFilters = state.sources.filter { it.kind == DiscoverSourceKind.STREMIO_ADDON }
        val cs3Sources = state.sources.filter { it.kind == DiscoverSourceKind.CS3_PROVIDER }
        val hasCustomSource = !DiscoverSources.isStremio(state.selectedSource)
        Surface(
          modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable { providerMenuExpanded = true }
            .testTag("discover_provider_dropdown"),
          shape = RoundedCornerShape(999.dp),
          color = CinemaSurfaceHigh,
          border = BorderStroke(
            1.dp,
            if (hasCustomSource) ProjectorAmber.copy(alpha = 0.6f)
            else AlabasterText.copy(alpha = 0.07f)
          )
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = selectedSourceOption.label,
              style = MaterialTheme.typography.labelSmall,
              fontFamily = JetBrainsMonoFontFamily,
              color = if (hasCustomSource) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Icon(
              imageVector = Icons.Filled.ArrowDropDown,
              contentDescription = "Select source",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp)
            )
          }
        }

        DropdownMenu(
          expanded = providerMenuExpanded,
          onDismissRequest = { providerMenuExpanded = false },
          modifier = Modifier.background(CinemaSurface)
        ) {
          val stremioOption = DiscoverSources.stremioOption()
          DropdownMenuItem(
            modifier = Modifier.testTag("discover_source_${DiscoverSources.STREMIO_KEY}"),
            text = {
              Text(
                text = "${stremioOption.label} (${stremioOption.subtitle})",
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.selectedSource == null) ProjectorAmber else MaterialTheme.colorScheme.onSurface
              )
            },
            trailingIcon = {
              if (state.selectedSource == null) {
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
              viewModel.selectSource(null)
            }
          )
          sourceFilters.forEach { option ->
            DiscoverSourceMenuItem(
              option = option,
              isSelected = state.selectedSource == option.key,
              onSelect = {
                providerMenuExpanded = false
                viewModel.selectSource(option.key)
              }
            )
          }
          cs3Sources.forEach { option ->
            DiscoverSourceMenuItem(
              option = option,
              isSelected = state.selectedSource == option.key,
              onSelect = {
                providerMenuExpanded = false
                viewModel.selectSource(option.key)
              }
            )
          }
          if (sourceFilters.isEmpty() && cs3Sources.isEmpty()) {
            DropdownMenuItem(
              text = {
                Text(
                  text = "No Stremio add-ons or CS3 plugins loaded — tap to refresh",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              },
              onClick = {
                providerMenuExpanded = false
                viewModel.refreshSources()
              }
            )
          }
        }
      }
      }
    }

    // Single-row 34dp filter ribbon: type + genre + sort chips
    LazyRow(
      modifier = Modifier
        .fillMaxWidth()
        .height(34.dp),
      contentPadding = PaddingValues(horizontal = pad),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      item(key = "type_movies") {
        CinemaChip(
          label = "Movies",
          selected = state.selectedType == MediaType.MOVIE,
          onClick = { viewModel.selectType(MediaType.MOVIE) },
          tag = "discover_type_movies",
          compact = true,
          dense = true
        )
      }
      item(key = "type_series") {
        CinemaChip(
          label = "Series",
          selected = state.selectedType == MediaType.SERIES,
          onClick = { viewModel.selectType(MediaType.SERIES) },
          tag = "discover_type_series",
          compact = true,
          dense = true
        )
      }
      if (kidsMode) {
        item(key = "genre_kids") {
          CinemaChip(
            label = "Kids",
            selected = true,
            onClick = { },
            tag = "discover_genre_kids",
            compact = true,
            dense = true
          )
        }
      } else {
        items(viewModel.genres, key = { "genre_$it" }) { genre ->
          val genreEnabled = DiscoverSources.isStremio(state.selectedSource)
          CinemaChip(
            label = genre,
            selected = genreEnabled && state.selectedGenre == genre && state.query.isBlank(),
            onClick = { if (genreEnabled) viewModel.selectGenre(genre) },
            tag = "discover_genre_${genre.lowercase()}",
            compact = true,
            dense = true
          )
        }
      }
      item(key = "year_cycle") {
        CinemaChip(
          label = "Year: ${yearRange.label}",
          selected = yearRange != DiscoverYearRange.ANY,
          onClick = {
            yearRangeName = DiscoverYearRange.entries[
              (yearRange.ordinal + 1) % DiscoverYearRange.entries.size
            ].name
          },
          tag = "discover_year_filter",
          compact = true,
          dense = true
        )
      }
      item(key = "rating_cycle") {
        CinemaChip(
          label = "Rating: ${minRating.label}",
          selected = minRating != DiscoverMinRating.ANY,
          onClick = {
            minRatingName = DiscoverMinRating.entries[
              (minRating.ordinal + 1) % DiscoverMinRating.entries.size
            ].name
          },
          tag = "discover_rating_filter",
          compact = true,
          dense = true
        )
      }
      item(key = "sort_cycle") {
        CinemaChip(
          label = "Sort: ${sort.label}",
          selected = sort != DiscoverSort.POPULAR,
          onClick = {
            sortMode = DiscoverSort.entries[(sort.ordinal + 1) % DiscoverSort.entries.size].name
          },
          tag = "discover_sort_chip",
          compact = true,
          dense = true
        )
      }
    }

    Spacer(Modifier.height(4.dp))

    if (kidsMode) {
      KidsModeExitBanner(
        text = "Kids Mode: Family & Animation only",
        tagPrefix = "discover"
      )
    }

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
      sortedItems.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "No titles match these filters.",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = "Try another year range or rating threshold.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.canLoadMore) {
              Spacer(Modifier.height(12.dp))
              TvActionButton(
                label = "Show more results",
                onClick = viewModel::loadMore,
                primary = false,
                tag = "discover_load_more_filtered"
              )
            }
          }
        }
      }
      else -> {
        LazyVerticalGrid(
          columns = if (isWideLayout) GridCells.Adaptive(minSize = 132.dp) else GridCells.Fixed(3),
          contentPadding = PaddingValues(start = pad, end = pad, top = 6.dp, bottom = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxSize()
            .testTag("discover_results_grid")
        ) {
          // Compact 92dp spotlight strip for the leading result
          if (state.query.isBlank()) {
            item(key = "discover_spotlight", span = { GridItemSpan(maxLineSpan) }) {
              sortedItems.firstOrNull()?.let { spotlight ->
                DiscoverSpotlight(
                  item = spotlight,
                  onClick = { openItem(spotlight) }
                )
              }
            }
          }
          items(sortedItems, key = { "${it.type.apiValue}_${it.id}" }) { media ->
            MediaPosterCard(
              item = media,
              cardWidth = 128.dp,
              isInLibrary = media.id in libraryIds,
              onClick = { openItem(media) },
              onFocused = {},
              onOpenDetails = { openItem(media) },
              onToggleLibrary = onToggleLibrary?.let { toggle -> { toggle(media) } }
            )
          }
          if (state.canLoadMore) {
            item(key = "discover_load_more", span = { GridItemSpan(maxLineSpan) }) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
              ) {
                if (state.isLoadingMore) {
                  CircularProgressIndicator(
                    color = ProjectorAmber,
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 3.dp
                  )
                } else {
                  TvActionButton(
                    label = "Show more",
                    onClick = viewModel::loadMore,
                    primary = false,
                    tag = "discover_load_more"
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DiscoverSourceMenuItem(
  option: DiscoverSourceOption,
  isSelected: Boolean,
  onSelect: () -> Unit
) {
  val prefix = when (option.kind) {
    DiscoverSourceKind.STREMIO -> ""
    DiscoverSourceKind.STREMIO_ADDON -> "Stremio · "
    DiscoverSourceKind.CS3_PROVIDER -> "CS3 · "
  }
  val subtitle = if (option.kind == DiscoverSourceKind.CS3_PROVIDER) "" else option.subtitle
  DropdownMenuItem(
    modifier = Modifier.testTag("discover_source_${option.key}"),
    text = {
      Column {
        Text(
          text = "$prefix${option.label}",
          style = MaterialTheme.typography.bodyMedium,
          color = if (isSelected) ProjectorAmber else MaterialTheme.colorScheme.onSurface
        )
        if (subtitle.isNotBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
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
    onClick = onSelect
  )
}

@Composable
private fun DiscoverSpotlight(
  item: MediaItem?,
  onClick: () -> Unit
) {
  if (item == null) return
  val imageUrl = item.backdropUrl ?: item.posterUrl
  TvFocusableSurface(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .height(92.dp)
      .testTag("discover_spotlight"),
    shape = RoundedCornerShape(12.dp),
    focusedScale = 1.01f
  ) { _ ->
    Row(
      modifier = Modifier
        .fillMaxSize()
        .background(CinemaSurfaceHigh),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .width(150.dp)
          .fillMaxHeight()
          .background(CinemaObsidian)
      ) {
        if (!imageUrl.isNullOrBlank()) {
          AsyncImage(
            model = imageUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color.Transparent, CinemaSurfaceHigh)
              )
            )
        )
      }
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = "SPOTLIGHT · ${item.type.label.uppercase()}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMonoFontFamily,
          color = ProjectorAmber,
          maxLines = 1
        )
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleLarge,
          fontFamily = OutfitFontFamily,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = buildString {
            if (item.releaseInfo.isNotBlank()) append(item.releaseInfo)
            if (item.imdbRating.isNotBlank()) {
              if (isNotEmpty()) append(" · ")
              append("IMDB ${item.imdbRating}")
            }
          },
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMonoFontFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1
        )
      }
      Icon(
        imageVector = Icons.Filled.PlayArrow,
        contentDescription = "Open ${item.title}",
        tint = ProjectorAmber,
        modifier = Modifier
          .padding(end = 16.dp)
          .size(24.dp)
      )
    }
  }
}

private enum class LibraryTab(val label: String, val tag: String) {
  CONTINUE("Continue Watching", "library_tab_continue"),
  WATCHLIST("Watchlist", "library_tab_watchlist"),
  HISTORY("History", "library_tab_history"),
  MAGNETS("Magnets", "library_tab_magnets")
}

private enum class LibraryTypeFilter(val label: String) {
  ALL("All"),
  MOVIES("Movies"),
  SERIES("Series")
}

private enum class LibrarySort(val label: String) {
  RECENT("Recent"),
  TITLE("A-Z"),
  TYPE("Type")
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
  val watchHistory by homeViewModel.watchHistory.collectAsStateWithLifecycle()
  val recentStreams by homeViewModel.recentStreams.collectAsStateWithLifecycle()
  val magnets = remember(recentStreams) { recentStreams.filter { it.isMagnet } }

  val pad = if (isWideLayout) 28.dp else 16.dp

  var selectedTabName by rememberSaveable { mutableStateOf(LibraryTab.CONTINUE.name) }
  val selectedTab = LibraryTab.entries.firstOrNull { it.name == selectedTabName } ?: LibraryTab.CONTINUE
  var typeFilterName by rememberSaveable { mutableStateOf(LibraryTypeFilter.ALL.name) }
  val typeFilter = LibraryTypeFilter.entries.firstOrNull { it.name == typeFilterName } ?: LibraryTypeFilter.ALL
  var sortName by rememberSaveable { mutableStateOf(LibrarySort.RECENT.name) }
  val sort = LibrarySort.entries.firstOrNull { it.name == sortName } ?: LibrarySort.RECENT
  var manageMode by rememberSaveable { mutableStateOf(false) }

  fun matchesType(mediaType: MediaType): Boolean = when (typeFilter) {
    LibraryTypeFilter.ALL -> true
    LibraryTypeFilter.MOVIES -> mediaType == MediaType.MOVIE
    LibraryTypeFilter.SERIES -> mediaType == MediaType.SERIES
  }

  val filteredWatchlist = remember(libraryItems, typeFilter, sort) {
    val base = libraryItems.filter { item ->
      when (typeFilter) {
        LibraryTypeFilter.ALL -> true
        LibraryTypeFilter.MOVIES -> item.type == MediaType.MOVIE
        LibraryTypeFilter.SERIES -> item.type == MediaType.SERIES
      }
    }
    when (sort) {
      LibrarySort.RECENT -> base
      LibrarySort.TITLE -> base.sortedBy { it.title.lowercase() }
      LibrarySort.TYPE -> base.sortedBy { it.type.label }
    }
  }

  val filteredHistory = remember(watchHistory, typeFilter, sort) {
    val base = watchHistory.filter { matchesType(MediaType.fromApi(it.mediaType)) }
    when (sort) {
      LibrarySort.TITLE -> base.sortedBy { it.title.lowercase() }
      LibrarySort.TYPE -> base.sortedBy { it.mediaType }
      LibrarySort.RECENT -> base.sortedByDescending { it.updatedAt }
    }
  }

  val filteredContinue = remember(continueWatching, typeFilter) {
    continueWatching.filter { matchesType(MediaType.fromApi(it.mediaType)) }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(top = 14.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = pad),
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column {
        Text(
          text = "My Library",
          style = MaterialTheme.typography.headlineLarge,
          fontFamily = OutfitFontFamily,
          color = MaterialTheme.colorScheme.onBackground
        )
        Text(
          text = "Saved locally on this device · No sign-in required",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    Spacer(Modifier.height(8.dp))

    // Segmented pill header with live mono counters
    LazyRow(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = pad),
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      val tabs = listOf(
        Triple(LibraryTab.CONTINUE, continueWatching.size, LibraryTab.CONTINUE.tag),
        Triple(LibraryTab.WATCHLIST, libraryItems.size, LibraryTab.WATCHLIST.tag),
        Triple(LibraryTab.HISTORY, watchHistory.size, LibraryTab.HISTORY.tag),
        Triple(LibraryTab.MAGNETS, magnets.size, LibraryTab.MAGNETS.tag)
      )
      items(tabs, key = { it.first.name }) { (tab, count, tag) ->
        CinemaChip(
          label = "${tab.label}  $count",
          selected = selectedTab == tab,
          onClick = {
            selectedTabName = tab.name
            manageMode = false
          },
          tag = tag,
          compact = true
        )
      }
    }

    Spacer(Modifier.height(8.dp))

    // Compact toolbar: type filter, sort selector, Manage toggle
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = pad),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      if (selectedTab != LibraryTab.MAGNETS) {
        LibraryTypeFilter.entries.forEach { filter ->
          CinemaChip(
            label = filter.label,
            selected = typeFilter == filter,
            onClick = { typeFilterName = filter.name },
            tag = "library_type_${filter.name.lowercase()}",
            compact = true,
            dense = true
          )
        }
      }
      Spacer(Modifier.weight(1f))
      if (selectedTab != LibraryTab.MAGNETS) {
        CinemaChip(
          label = "Sort: ${sort.label}",
          selected = sort != LibrarySort.RECENT,
          onClick = {
            sortName = LibrarySort.entries[(sort.ordinal + 1) % LibrarySort.entries.size].name
          },
          tag = "library_sort_chip",
          compact = true,
          dense = true
        )
      }
      if (selectedTab != LibraryTab.MAGNETS) {
        CinemaChip(
          label = if (manageMode) "Done" else "Manage",
          selected = manageMode,
          onClick = { manageMode = !manageMode },
          tag = "library_manage_toggle",
          compact = true,
          dense = true
        )
      }
    }

    Spacer(Modifier.height(8.dp))

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (selectedTab) {
        LibraryTab.CONTINUE -> {
          if (filteredContinue.isEmpty()) {
            LibraryEmptyState(
              title = "Nothing in progress",
              body = "Start watching a movie or episode and it will appear here so you can pick it back up.",
              showExplore = true,
              onGoDiscover = onGoDiscover,
              horizontalPad = pad
            )
          } else {
            LazyRow(
              contentPadding = PaddingValues(horizontal = pad, vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(filteredContinue, key = { it.key }) { entry ->
                Box {
                  ContinueWatchingCard(
                    entry = entry,
                    onClick = { onResumePlayback(entry.toPlaybackRequest()) },
                    onRemove = { homeViewModel.removeContinueWatching(entry.key) },
                    onOpenDetails = { onOpenDetail(MediaType.fromApi(entry.mediaType), entry.mediaId) },
                    onRemoveFromLibrary = { homeViewModel.removeFromLibrary(entry.mediaId) },
                    onMarkWatched = { homeViewModel.markWatched(entry) }
                  )
                  if (manageMode) {
                    RemoveBadge(
                      tag = "library_remove_${entry.key}",
                      description = "Remove ${entry.title}",
                      onClick = { homeViewModel.removeContinueWatching(entry.key) },
                      modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                    )
                  }
                }
              }
            }
          }
        }

        LibraryTab.WATCHLIST -> {
          if (libraryItems.isEmpty()) {
            LibraryEmptyState(
              title = "Your Library is Empty",
              body = "Bookmark movies and TV series from Home or Discover to keep them handy here.",
              showExplore = true,
              onGoDiscover = onGoDiscover,
              horizontalPad = pad
            )
          } else if (filteredWatchlist.isEmpty()) {
            LibraryEmptyState(
              title = "No matches",
              body = "No saved titles match the ${typeFilter.label.lowercase()} filter.",
              showExplore = false,
              onGoDiscover = onGoDiscover,
              horizontalPad = pad
            )
          } else {
            LazyVerticalGrid(
              columns = if (isWideLayout) GridCells.Adaptive(minSize = 132.dp) else GridCells.Fixed(3),
              contentPadding = PaddingValues(horizontal = pad, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxSize()
                .testTag("library_grid")
            ) {
              items(filteredWatchlist, key = { it.id }) { item ->
                Box {
                  MediaPosterCard(
                    item = item,
                    cardWidth = 128.dp,
                    isInLibrary = true,
                    onClick = {
                      if (manageMode) {
                        homeViewModel.toggleLibrary(item)
                      } else {
                        onOpenDetail(item.type, item.id)
                      }
                    },
                    onFocused = {},
                    onOpenDetails = { onOpenDetail(item.type, item.id) },
                    onToggleLibrary = { homeViewModel.toggleLibrary(item) }
                  )
                  if (manageMode) {
                    RemoveBadge(
                      tag = "library_remove_${item.id}",
                      description = "Remove ${item.title}",
                      onClick = { homeViewModel.toggleLibrary(item) },
                      modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                    )
                  }
                }
              }
            }
          }
        }

        LibraryTab.HISTORY -> {
          if (filteredHistory.isEmpty()) {
            LibraryEmptyState(
              title = "No watch history yet",
              body = "Titles you play are recorded here with your episode progress.",
              showExplore = true,
              onGoDiscover = onGoDiscover,
              horizontalPad = pad
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(horizontal = pad, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxSize()
                .testTag("library_history_list")
            ) {
              items(filteredHistory, key = { it.key }) { entry ->
                HistoryRow(
                  entry = entry,
                  manageMode = manageMode,
                  onClick = { onResumePlayback(entry.toPlaybackRequest()) },
                  onResume = { onResumePlayback(entry.toPlaybackRequest()) },
                  onRemove = { homeViewModel.removeContinueWatching(entry.key) }
                )
              }
            }
          }
        }

        LibraryTab.MAGNETS -> {
          if (magnets.isEmpty()) {
            LibraryEmptyState(
              title = "No magnets saved",
              body = "Paste a magnet link from a title page or the launcher and it will be kept here.",
              showExplore = false,
              onGoDiscover = onGoDiscover,
              horizontalPad = pad
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(horizontal = pad, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxSize()
                .testTag("library_magnets_list")
            ) {
              items(magnets, key = { it.id }) { stream ->
                MagnetRow(
                  stream = stream,
                  manageMode = manageMode,
                  onClick = {
                    onResumePlayback(
                      PlaybackRequest(
                        title = stream.label,
                        subtitle = "Recent magnet stream",
                        mediaId = "recent_${stream.id}",
                        mediaType = MediaType.MOVIE,
                        magnetUri = stream.uri
                      )
                    )
                  },
                  onRemove = { homeViewModel.deleteRecentStream(stream.id) }
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun WatchHistoryEntity.toPlaybackRequest(): PlaybackRequest = PlaybackRequest(
  title = title,
  subtitle = subtitle,
  mediaId = mediaId,
  mediaType = MediaType.fromApi(mediaType),
  episodeId = episodeId,
  posterUrl = posterUrl,
  backdropUrl = backdropUrl,
  logoUrl = if (mediaId.startsWith("tt")) {
    "https://images.metahub.space/logo/medium/$mediaId/img"
  } else {
    null
  },
  streamUrl = streamUrl,
  magnetUri = magnetUri,
  fileIdx = fileIdx,
  startPositionMs = positionMs,
  headers = decodeHeadersJson(headersJson)
)

@Composable
private fun LibraryEmptyState(
  title: String,
  body: String,
  showExplore: Boolean,
  onGoDiscover: () -> Unit,
  horizontalPad: androidx.compose.ui.unit.Dp
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = horizontalPad),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = Icons.Filled.Bookmarks,
        contentDescription = null,
        tint = ProjectorAmber.copy(alpha = 0.8f),
        modifier = Modifier.size(44.dp)
      )
      Spacer(Modifier.height(10.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (showExplore) {
        Spacer(Modifier.height(14.dp))
        TvActionButton(
          label = "Explore Catalog",
          icon = Icons.Filled.Explore,
          onClick = onGoDiscover,
          tag = "library_explore_cta"
        )
      }
    }
  }
}

@Composable
private fun RemoveBadge(
  tag: String,
  description: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .size(26.dp)
      .testTag(tag)
      .clip(CircleShape)
      .background(AlertCrimson)
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = Icons.Filled.Close,
      contentDescription = description,
      tint = CinemaObsidian,
      modifier = Modifier.size(14.dp)
    )
  }
}

@Composable
private fun HistoryRow(
  entry: WatchHistoryEntity,
  manageMode: Boolean,
  onClick: () -> Unit,
  onResume: () -> Unit,
  onRemove: () -> Unit
) {
  val progress = if (entry.durationMs > 0L) {
    (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
  } else 0f

  TvFocusableSurface(
    onClick = { if (manageMode) onRemove() else onClick() },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("history_row_${entry.key}"),
    shape = RoundedCornerShape(10.dp),
    focusedScale = 1.01f
  ) { _ ->
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .width(52.dp)
          .height(30.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(CinemaSurfaceHigh)
      ) {
        val imageUrl = entry.backdropUrl ?: entry.posterUrl
        if (!imageUrl.isNullOrBlank()) {
          AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
        if (progress > 0f) {
          Box(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(2.dp)
              .background(AlabasterText.copy(alpha = 0.12f))
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(progress)
                .height(2.dp)
                .background(ProjectorAmber)
            )
          }
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = buildString {
            if (entry.subtitle.isNotBlank()) append(entry.subtitle)
            if (entry.positionMs > 0L) {
              if (isNotEmpty()) append(" · ")
              append(formatDurationMs(entry.positionMs))
            }
          },
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMonoFontFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (!manageMode) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = "Resume ${entry.title}",
          tint = ProjectorAmber,
          modifier = Modifier.size(20.dp)
        )
      } else {
        RemoveBadge(
          tag = "history_remove_${entry.key}",
          description = "Remove ${entry.title}",
          onClick = onRemove
        )
      }
    }
  }
}

@Composable
private fun MagnetRow(
  stream: RecentStreamEntity,
  manageMode: Boolean,
  onClick: () -> Unit,
  onRemove: () -> Unit
) {
  TvFocusableSurface(
    onClick = { if (manageMode) onRemove() else onClick() },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("magnet_row_${stream.id}"),
    shape = RoundedCornerShape(10.dp),
    focusedScale = 1.01f
  ) { _ ->
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.PlayArrow,
        contentDescription = null,
        tint = StreamReadyEmerald,
        modifier = Modifier.size(18.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stream.label,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = stream.uri,
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMonoFontFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (manageMode) {
        RemoveBadge(
          tag = "magnet_remove_${stream.id}",
          description = "Remove ${stream.label}",
          onClick = onRemove
        )
      }
    }
  }
}
