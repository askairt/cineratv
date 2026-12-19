package io.github.askairt.cineratv.ui.screens

import androidx.compose.animation.Crossfade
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.model.HomeUpNextItem
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.ui.components.ContinueWatchingCard
import io.github.askairt.cineratv.ui.components.MediaPosterCard
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  isWideLayout: Boolean,
  onOpenDetail: (MediaType, String) -> Unit,
  onResumePlayback: (PlaybackRequest) -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
  val libraryItems by viewModel.libraryItems.collectAsStateWithLifecycle()

  val horizontalPadding = if (isWideLayout) 28.dp else 16.dp

  if (uiState.isLoading && uiState.shelves.isEmpty()) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = ProjectorAmber)
        Spacer(Modifier.height(14.dp))
        Text(
          text = "Loading Cinema Catalogs…",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
    return
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("home_screen_list"),
    contentPadding = PaddingValues(bottom = 48.dp),
    verticalArrangement = Arrangement.spacedBy(26.dp)
  ) {
    // 1. Crossfading Featured Hero Banner synced to D-pad focus
    item(key = "hero_banner") {
      val featured = uiState.featuredItem
      val inLibrary = featured != null && libraryItems.any { it.id == featured.id }
      FeaturedHeroBanner(
        item = featured,
        inLibrary = inLibrary,
        isWideLayout = isWideLayout,
        onOpenDetail = { if (featured != null) onOpenDetail(featured.type, featured.id) },
        onToggleLibrary = { if (featured != null) viewModel.toggleLibrary(featured) }
      )
    }

    // Error banner if remote catalog failed while Open Cinema still displays
    if (uiState.errorMessage != null) {
      item(key = "home_error") {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
          shape = RoundedCornerShape(14.dp),
          color = CinemaSurfaceHigh
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = uiState.errorMessage ?: "Catalog unavailable",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            TvActionButton(
              label = "Retry",
              icon = Icons.Filled.Refresh,
              onClick = { viewModel.refresh() },
              tag = "home_retry_button"
            )
          }
        }
      }
    }

    // 2. Continue Watching Shelf
    if (continueWatching.isNotEmpty()) {
      item(key = "continue_watching_shelf") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          ShelfHeader(
            title = "Continue Watching",
            subtitle = "Pick up right where you left off",
            horizontalPadding = horizontalPadding
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            items(continueWatching, key = { it.key }) { entry: WatchHistoryEntity ->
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
                onRemove = { viewModel.removeContinueWatching(entry.key) }
              )
            }
          }
        }
      }
    }

    if (uiState.upNext.isNotEmpty()) {
      item(key = "up_next_shelf") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          ShelfHeader(
            title = "Up Next",
            subtitle = "The next episode from series you are watching",
            horizontalPadding = horizontalPadding
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            items(uiState.upNext, key = { "up_next_${it.mediaId}_${it.season}_${it.episode}" }) { next ->
              UpNextCard(
                item = next,
                onClick = { onOpenDetail(next.mediaType, next.mediaId) }
              )
            }
          }
        }
      }
    }

    if (uiState.becauseYouWatched != null) {
      val shelf = uiState.becauseYouWatched!!
      item(key = "because_you_watched_shelf") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          ShelfHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            horizontalPadding = horizontalPadding
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            items(shelf.items, key = { "because_${it.id}" }) { media ->
              MediaPosterCard(
                item = media,
                cardWidth = if (isWideLayout) 156.dp else 136.dp,
                onClick = { onOpenDetail(media.type, media.id) },
                onFocused = { viewModel.onItemFocused(media) }
              )
            }
          }
        }
      }
    }

    // 3. Catalog Shelves (Popular Movies, Popular TV, Open Cinema, Top Rated)
    items(uiState.shelves, key = { it.id }) { shelf ->
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShelfHeader(
          title = shelf.title,
          subtitle = shelf.subtitle,
          horizontalPadding = horizontalPadding
        )
        LazyRow(
          contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          items(shelf.items, key = { "${shelf.id}_${it.id}" }) { media ->
            MediaPosterCard(
              item = media,
              cardWidth = if (isWideLayout) 156.dp else 136.dp,
              onClick = { onOpenDetail(media.type, media.id) },
              onFocused = { viewModel.onItemFocused(media) }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ShelfHeader(
  title: String,
  subtitle: String,
  horizontalPadding: androidx.compose.ui.unit.Dp
) {
  Column(modifier = Modifier.padding(horizontal = horizontalPadding)) {
    Text(
      text = title,
      style = MaterialTheme.typography.headlineMedium,
      color = MaterialTheme.colorScheme.onBackground
    )
    if (subtitle.isNotBlank()) {
      Spacer(Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun UpNextCard(
  item: HomeUpNextItem,
  onClick: () -> Unit
) {
  TvFocusableSurface(
    onClick = onClick,
    modifier = Modifier
      .width(250.dp)
      .testTag("up_next_card_${item.mediaId}_${item.season}_${item.episode}"),
    shape = RoundedCornerShape(16.dp),
    focusedScale = 1.04f
  ) { isFocused ->
    Surface(
      color = CinemaSurfaceHigh,
      border = BorderStroke(1.dp, if (isFocused) ProjectorAmber else CinemaOutline),
      shape = RoundedCornerShape(16.dp)
    ) {
      Row(
        modifier = Modifier.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          modifier = Modifier
            .width(72.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .background(CinemaObsidian)
        ) {
          if (!item.posterUrl.isNullOrBlank()) {
            AsyncImage(
              model = item.posterUrl,
              contentDescription = item.seriesTitle,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          }
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
          Text(
            text = item.seriesTitle,
            style = MaterialTheme.typography.titleSmall,
            color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "S${item.season}E${item.episode}",
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber
          )
          Text(
            text = item.episodeTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
private fun FeaturedHeroBanner(
  item: MediaItem?,
  inLibrary: Boolean,
  isWideLayout: Boolean,
  onOpenDetail: () -> Unit,
  onToggleLibrary: () -> Unit
) {
  val bannerHeight = if (isWideLayout) 360.dp else 310.dp
  val horizontalPad = if (isWideLayout) 28.dp else 16.dp

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(bannerHeight)
      .background(CinemaObsidian)
  ) {
    Crossfade(
      targetState = item?.backdropUrl ?: item?.posterUrl,
      label = "hero_backdrop_crossfade"
    ) { imageUrl ->
      Box(modifier = Modifier.fillMaxSize()) {
        Image(
          painter = painterResource(id = R.drawable.img_hero_fallback),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        if (!imageUrl.isNullOrBlank()) {
          AsyncImage(
            model = imageUrl,
            contentDescription = item?.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
      }
    }

    // Left-to-right theatrical vignette + bottom fade into CinemaObsidian canvas
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            colors = listOf(
              CinemaObsidian.copy(alpha = 0.94f),
              CinemaObsidian.copy(alpha = 0.68f),
              Color.Transparent
            )
          )
        )
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              CinemaObsidian.copy(alpha = 0.35f),
              Color.Transparent,
              CinemaObsidian
            )
          )
        )
    )

    Column(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .widthIn(max = 640.dp)
        .padding(horizontal = horizontalPad, vertical = 22.dp)
    ) {
      if (item != null) {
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
              text = item.type.label.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = ProjectorAmber
            )
          }
          if (item.releaseInfo.isNotBlank()) {
            Text(
              text = item.releaseInfo,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (item.imdbRating.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = ProjectorAmber,
                modifier = Modifier.size(15.dp)
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = item.imdbRating,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }

        Spacer(Modifier.height(10.dp))

        Text(
          text = item.title,
          style = if (isWideLayout) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )

        if (item.description.isNotBlank()) {
          Spacer(Modifier.height(8.dp))
          Text(
            text = item.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
          )
        }

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          TvActionButton(
            label = if (item.isOpenCinema) "Watch Free HD" else "Details & Streams",
            icon = if (item.isOpenCinema) Icons.Filled.PlayArrow else Icons.Filled.Info,
            onClick = onOpenDetail,
            primary = true,
            tag = "hero_primary_cta"
          )
          TvActionButton(
            label = if (inLibrary) "In Library" else "Add to Library",
            icon = if (inLibrary) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            onClick = onToggleLibrary,
            primary = false,
            tag = "hero_library_cta"
          )
        }
      }
    }
  }
}
