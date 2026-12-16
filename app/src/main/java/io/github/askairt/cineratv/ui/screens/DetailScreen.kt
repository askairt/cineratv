package io.github.askairt.cineratv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.StreamFilterSortBar
import io.github.askairt.cineratv.ui.components.StreamSortOption
import io.github.askairt.cineratv.ui.components.StreamSourceMetadataRow
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.components.filterAndSortStreams
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.ui.viewmodel.DetailViewModel

@Composable
fun DetailScreen(
  mediaType: MediaType,
  mediaId: String,
  viewModel: DetailViewModel,
  isWideLayout: Boolean,
  onBack: () -> Unit,
  onStartPlayback: (PlaybackRequest) -> Unit,
  onOpenMagnetLauncher: () -> Unit,
  onOpenAddons: () -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isInLibrary by viewModel.isInLibrary.collectAsStateWithLifecycle()

  LaunchedEffect(mediaType, mediaId) {
    viewModel.load(mediaType, mediaId)
  }

  BackHandler(enabled = uiState.showStreamSheet) {
    viewModel.dismissStreamPicker()
  }

  val pad = if (isWideLayout) 32.dp else 16.dp

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CinemaObsidian)
      .testTag("detail_screen")
  ) {
    when {
      uiState.isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = ProjectorAmber)
        }
      }
      uiState.detail == null -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = uiState.errorMessage ?: "Unable to load media details.",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              TvActionButton(
                label = "Retry",
                onClick = { viewModel.load(mediaType, mediaId) },
                tag = "detail_retry_button"
              )
              TvActionButton(
                label = "Go Back",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                primary = false,
                tag = "detail_back_fallback"
              )
            }
          }
        }
      }
      else -> {
        val detail = uiState.detail!!
        val seasons = remember(detail.episodes) {
          detail.episodes.map { it.season }.distinct().sorted()
        }
        val seasonEpisodes = remember(detail.episodes, uiState.selectedSeason) {
          detail.episodes.filter { it.season == uiState.selectedSeason }
        }

        // Atmospheric Backdrop behind detail content
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(if (isWideLayout) 420.dp else 300.dp)
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_hero_fallback),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
          val backdrop = detail.backdropUrl ?: detail.posterUrl
          if (!backdrop.isNullOrBlank()) {
            AsyncImage(
              model = backdrop,
              contentDescription = detail.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(
                    CinemaObsidian.copy(alpha = 0.45f),
                    CinemaObsidian.copy(alpha = 0.80f),
                    CinemaObsidian
                  )
                )
              )
          )
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(top = 18.dp, bottom = 52.dp),
          verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
          // Top Back bar
          item(key = "detail_top_bar") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pad),
              verticalAlignment = Alignment.CenterVertically
            ) {
              TvActionButton(
                label = "Back",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                primary = false,
                tag = "detail_back_button"
              )
            }
          }

          // Hero Metadata Section
          item(key = "detail_hero_info") {
            DetailHeaderSection(
              detail = detail,
              isInLibrary = isInLibrary,
              isWideLayout = isWideLayout,
              horizontalPad = pad,
              onWatchClick = {
                if (detail.type == MediaType.SERIES && seasonEpisodes.isNotEmpty()) {
                  viewModel.openStreamPickerForEpisode(seasonEpisodes.first())
                } else {
                  viewModel.openStreamPickerForMovie()
                }
              },
              onToggleLibrary = viewModel::toggleLibrary,
              onOpenMagnetLauncher = onOpenMagnetLauncher
            )
          }

          // Cast & Crew Section
          if (detail.cast.isNotEmpty() || detail.directors.isNotEmpty()) {
            item(key = "detail_cast") {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  text = "Cast & Crew",
                  style = MaterialTheme.typography.headlineMedium,
                  color = MaterialTheme.colorScheme.onBackground,
                  modifier = Modifier.padding(horizontal = pad)
                )
                if (detail.directors.isNotEmpty()) {
                  Text(
                    text = "Directed by ${detail.directors.joinToString(", ")}",
                    style = MaterialTheme.typography.titleSmall,
                    color = ProjectorAmber,
                    modifier = Modifier.padding(horizontal = pad)
                  )
                }
                if (detail.cast.isNotEmpty()) {
                  LazyRow(
                    contentPadding = PaddingValues(horizontal = pad),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                  ) {
                    items(detail.cast, key = { it }) { actor ->
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CinemaSurfaceHigh,
                        border = BorderStroke(1.dp, CinemaOutline)
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = ProjectorAmber,
                            modifier = Modifier.size(16.dp)
                          )
                          Spacer(Modifier.width(8.dp))
                          Text(
                            text = actor,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          // Seasons & Episodes Guide for TV Shows
          if (detail.type == MediaType.SERIES && seasons.isNotEmpty()) {
            item(key = "detail_seasons") {
              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                  text = "Episodes",
                  style = MaterialTheme.typography.headlineMedium,
                  color = MaterialTheme.colorScheme.onBackground,
                  modifier = Modifier.padding(horizontal = pad)
                )
                LazyRow(
                  contentPadding = PaddingValues(horizontal = pad),
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  items(seasons, key = { it }) { seasonNum ->
                    CinemaChip(
                      label = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                      selected = uiState.selectedSeason == seasonNum,
                      onClick = { viewModel.selectSeason(seasonNum) },
                      tag = "season_chip_$seasonNum"
                    )
                  }
                }
              }
            }

            items(seasonEpisodes, key = { it.id }) { ep ->
              EpisodeCardRow(
                episode = ep,
                onClick = { viewModel.openStreamPickerForEpisode(ep) },
                modifier = Modifier.padding(horizontal = pad)
              )
            }
          }
        }

        // Stream Sources Selection Overlay (D-pad + Mouse + Touch friendly)
        if (uiState.showStreamSheet) {
          StreamPickerOverlay(
            targetLabel = uiState.streamTargetLabel,
            isLoading = uiState.isLoadingStreams,
            streams = uiState.streams,
            addonErrors = uiState.streamAddonErrors,
            onSelectStream = { stream ->
              viewModel.buildPlaybackRequest(stream)?.let { req ->
                viewModel.dismissStreamPicker()
                onStartPlayback(req)
              }
            },
            onOpenAddons = {
              viewModel.dismissStreamPicker()
              onOpenAddons()
            },
            onOpenMagnet = {
              viewModel.dismissStreamPicker()
              onOpenMagnetLauncher()
            },
            onDismiss = viewModel::dismissStreamPicker
          )
        }
      }
    }
  }
}

@Composable
private fun DetailHeaderSection(
  detail: MediaDetail,
  isInLibrary: Boolean,
  isWideLayout: Boolean,
  horizontalPad: androidx.compose.ui.unit.Dp,
  onWatchClick: () -> Unit,
  onToggleLibrary: () -> Unit,
  onOpenMagnetLauncher: () -> Unit
) {
  val content: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(ProjectorAmber.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
          Text(
            text = detail.type.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber
          )
        }
        if (detail.releaseInfo.isNotBlank()) {
          Text(
            text = detail.releaseInfo,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        if (detail.runtime.isNotBlank()) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Schedule,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = detail.runtime,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        if (detail.imdbRating.isNotBlank()) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = null,
              tint = ProjectorAmber,
              modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = "${detail.imdbRating} IMDb",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }

      Text(
        text = detail.title,
        style = if (isWideLayout) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground
      )

      if (detail.genres.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(detail.genres, key = { it }) { genre ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = CinemaSurfaceHigh
            ) {
              Text(
                text = genre,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              )
            }
          }
        }
      }

      if (detail.description.isNotBlank()) {
        Text(
          text = detail.description,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
          modifier = Modifier.widthIn(max = 760.dp)
        )
      }

      Spacer(Modifier.height(4.dp))

      LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
          TvActionButton(
            label = if (detail.type == MediaType.SERIES) "Select Stream (S1E1)" else "Find Streams",
            icon = Icons.Filled.PlayArrow,
            onClick = onWatchClick,
            primary = true,
            tag = "detail_watch_button"
          )
        }
        item {
          TvActionButton(
            label = if (isInLibrary) "In Library" else "Add to Library",
            icon = if (isInLibrary) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            onClick = onToggleLibrary,
            primary = false,
            tag = "detail_library_button"
          )
        }
        item {
          TvActionButton(
            label = "Paste Magnet / URL",
            icon = Icons.Filled.Link,
            onClick = onOpenMagnetLauncher,
            primary = false,
            tag = "detail_magnet_button"
          )
        }
      }
    }
  }

  if (isWideLayout) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = horizontalPad),
      horizontalArrangement = Arrangement.spacedBy(26.dp),
      verticalAlignment = Alignment.Top
    ) {
      Surface(
        modifier = Modifier
          .width(190.dp)
          .aspectRatio(2f / 3f),
        shape = RoundedCornerShape(16.dp),
        color = CinemaSurfaceHigh,
        border = BorderStroke(1.dp, CinemaOutline)
      ) {
        if (!detail.posterUrl.isNullOrBlank()) {
          AsyncImage(
            model = detail.posterUrl,
            contentDescription = detail.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
      }
      Box(modifier = Modifier.weight(1f)) { content() }
    }
  } else {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = horizontalPad),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      content()
    }
  }
}

@Composable
private fun EpisodeCardRow(
  episode: EpisodeItem,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  TvFocusableSurface(
    onClick = onClick,
    modifier = modifier
      .fillMaxWidth()
      .testTag("episode_card_${episode.id}"),
    shape = RoundedCornerShape(14.dp),
    focusedScale = 1.02f
  ) { isFocused ->
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .width(148.dp)
          .aspectRatio(16f / 9f)
          .clip(RoundedCornerShape(10.dp))
          .background(CinemaSurfaceHigh)
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_hero_fallback),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
          alpha = 0.45f
        )
        if (!episode.thumbnailUrl.isNullOrBlank()) {
          AsyncImage(
            model = episode.thumbnailUrl,
            contentDescription = episode.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
        Box(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(CinemaObsidian.copy(alpha = 0.85f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
          Text(
            text = "S${episode.season} E${episode.episode}",
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "${episode.episode}. ${episode.title}",
          style = MaterialTheme.typography.titleMedium,
          color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (episode.released.isNotBlank()) {
          Text(
            text = "Aired ${episode.released}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        if (episode.overview.isNotBlank()) {
          Text(
            text = episode.overview,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Icon(
        imageVector = Icons.Filled.PlayArrow,
        contentDescription = "Play episode",
        tint = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(28.dp)
      )
    }
  }
}

@Composable
private fun StreamPickerOverlay(
  targetLabel: String,
  isLoading: Boolean,
  streams: List<StreamSource>,
  addonErrors: List<String>,
  onSelectStream: (StreamSource) -> Unit,
  onOpenAddons: () -> Unit,
  onOpenMagnet: () -> Unit,
  onDismiss: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian.copy(alpha = 0.82f))
      .padding(24.dp)
      .testTag("stream_picker_overlay"),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 720.dp)
        .fillMaxWidth()
        .fillMaxHeight(0.84f),
      shape = RoundedCornerShape(22.dp),
      color = CinemaSurface,
      border = BorderStroke(1.5.dp, ProjectorAmber.copy(alpha = 0.65f))
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(22.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Available Streams",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = targetLabel,
              style = MaterialTheme.typography.bodyMedium,
              color = ProjectorAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .size(48.dp)
              .testTag("stream_picker_close")
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close streams",
              tint = MaterialTheme.colorScheme.onSurface
            )
          }
        }

        Spacer(Modifier.height(14.dp))

        when {
          isLoading -> {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = ProjectorAmber)
                Spacer(Modifier.height(12.dp))
                Text(
                  text = "Querying enabled stream addons…",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
          streams.isEmpty() -> {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.widthIn(max = 460.dp)
              ) {
                Icon(
                  imageVector = Icons.Filled.Extension,
                  contentDescription = null,
                  tint = ProjectorAmber,
                  modifier = Modifier.size(44.dp)
                )
                Text(
                  text = "No Streams Returned",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                  text = "Connect a Stremio-compatible stream addon in Addons or paste a magnet / direct video URL directly.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (addonErrors.isNotEmpty()) {
                  Text(
                    text = addonErrors.joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                  )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  TvActionButton(
                    label = "Manage Addons",
                    icon = Icons.Filled.Extension,
                    onClick = onOpenAddons,
                    tag = "stream_empty_addons_cta"
                  )
                  TvActionButton(
                    label = "Paste Magnet",
                    icon = Icons.Filled.Link,
                    onClick = onOpenMagnet,
                    primary = false,
                    tag = "stream_empty_magnet_cta"
                  )
                }
              }
            }
          }
          else -> {
            var qualityFilter by remember { mutableStateOf("All") }
            var sortOption by remember { mutableStateOf(StreamSortOption.SEEDERS) }
            val visibleStreams = remember(streams, qualityFilter, sortOption) {
              filterAndSortStreams(streams, qualityFilter, sortOption)
            }

            StreamFilterSortBar(
              streams = streams,
              qualityFilter = qualityFilter,
              onQualityFilterChange = { qualityFilter = it },
              sortOption = sortOption,
              onSortOptionChange = { sortOption = it }
            )
            Spacer(Modifier.height(10.dp))

            if (visibleStreams.isEmpty()) {
              Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                  text = "No streams match $qualityFilter filter.",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            } else {
              LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
              ) {
                items(visibleStreams, key = { it.id }) { stream ->
                TvFocusableSurface(
                  onClick = { onSelectStream(stream) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stream_item_${stream.id}"),
                  shape = RoundedCornerShape(14.dp),
                  focusedScale = 1.02f
                ) { isFocused ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                  ) {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier.width(68.dp)
                    ) {
                      Box(
                        modifier = Modifier
                          .clip(RoundedCornerShape(8.dp))
                          .background(
                            if (stream.kind == StreamKind.MAGNET_OR_TORRENT) {
                              TerracottaAccent.copy(alpha = 0.22f)
                            } else {
                              StreamReadyEmerald.copy(alpha = 0.22f)
                            }
                          )
                          .padding(horizontal = 8.dp, vertical = 4.dp)
                      ) {
                        Text(
                          text = stream.qualityBadge,
                          style = MaterialTheme.typography.labelMedium,
                          color = if (stream.kind == StreamKind.MAGNET_OR_TORRENT) {
                            TerracottaAccent
                          } else {
                            StreamReadyEmerald
                          }
                        )
                      }
                      Spacer(Modifier.height(4.dp))
                      Text(
                        text = if (stream.kind == StreamKind.MAGNET_OR_TORRENT) "MAGNET" else "HTTP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                      Spacer(Modifier.height(3.dp))
                      Text(
                        text = stream.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                      )
                      Spacer(Modifier.height(6.dp))
                      StreamSourceMetadataRow(stream = stream)
                    }

                    Icon(
                      imageVector = Icons.Filled.PlayArrow,
                      contentDescription = "Play stream",
                      tint = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(28.dp)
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
  }
}
