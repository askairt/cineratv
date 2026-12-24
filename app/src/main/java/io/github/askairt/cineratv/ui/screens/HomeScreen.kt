package io.github.askairt.cineratv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.local.decodeHeadersJson
import io.github.askairt.cineratv.model.HomeUpNextItem
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.ui.components.ContinueWatchingCard
import io.github.askairt.cineratv.ui.components.MediaPosterCard
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.components.editorialDoubleRing
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.viewmodel.HomeViewModel
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import kotlinx.coroutines.delay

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
  val kidsSettings by KidsModePrefs.settings.collectAsStateWithLifecycle()
  val kidsMode = kidsSettings.enabled

  val horizontalPadding = if (isWideLayout) 28.dp else 16.dp
  val cardWidth = if (isWideLayout) 128.dp else 108.dp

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

  val heroItems = uiState.heroItems.ifEmpty { listOfNotNull(uiState.featuredItem) }
  val libraryIds = remember(libraryItems) { libraryItems.map { it.id }.toSet() }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("home_screen_list"),
    contentPadding = PaddingValues(bottom = 40.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp)
  ) {
    if (kidsMode) {
      item(key = "kids_mode_banner") {
        KidsModeExitBanner(
          text = "Kids Mode: Family & Animation only",
          tagPrefix = "home"
        )
      }
    }
    // 1. Compact animated hero carousel (top 5 titles, 7s cycle, paused on focus)
    item(key = "hero_banner") {
      FeaturedHeroBanner(
        items = heroItems,
        libraryIds = libraryIds,
        isWideLayout = isWideLayout,
        onOpenDetail = { media -> onOpenDetail(media.type, media.id) },
        onToggleLibrary = { media -> viewModel.toggleLibrary(media) }
      )
    }

    // Error banner if remote catalog failed while Open Cinema still displays
    if (uiState.errorMessage != null) {
      item(key = "home_error") {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
          shape = RoundedCornerShape(12.dp),
          color = CinemaSurfaceHigh
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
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

    // 2. Continue Watching Shelf — 212 x 119 cards, 3dp progress bar
    if (continueWatching.isNotEmpty() && !kidsMode) {
      item(key = "continue_watching_shelf") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          ShelfHeader(
            title = "Continue Watching",
            horizontalPadding = horizontalPadding
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                      startPositionMs = entry.positionMs,
                      headers = decodeHeadersJson(entry.headersJson)
                    )
                  )
                },
                onRemove = { viewModel.removeContinueWatching(entry.key) },
                onOpenDetails = { onOpenDetail(MediaType.fromApi(entry.mediaType), entry.mediaId) },
                onRemoveFromLibrary = { viewModel.removeFromLibrary(entry.mediaId) },
                onMarkWatched = { viewModel.markWatched(entry) }
              )
            }
          }
        }
      }
    }

    if (uiState.upNext.isNotEmpty() && !kidsMode) {
      item(key = "up_next_shelf") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          ShelfHeader(
            title = "Up Next",
            horizontalPadding = horizontalPadding
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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

    if (uiState.becauseYouWatched != null && !kidsMode) {
      val shelf = uiState.becauseYouWatched!!
      item(key = "because_you_watched_shelf") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          ShelfHeader(
            title = shelf.title,
            horizontalPadding = horizontalPadding
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            items(shelf.items, key = { "because_${it.id}" }) { media ->
              MediaPosterCard(
                item = media,
                cardWidth = cardWidth,
                isInLibrary = media.id in libraryIds,
                onClick = { onOpenDetail(media.type, media.id) },
                onFocused = { viewModel.onItemFocused(media) },
                onOpenDetails = { onOpenDetail(media.type, media.id) },
                onToggleLibrary = { viewModel.toggleLibrary(media) }
              )
            }
          }
        }
      }
    }

    // 3. Catalog Shelves (Popular Movies, Popular TV, Open Cinema, Top Rated)
    items(uiState.shelves, key = { it.id }) { shelf ->
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ShelfHeader(
          title = shelf.title,
          horizontalPadding = horizontalPadding
        )
        LazyRow(
          contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(shelf.items, key = { "${shelf.id}_${it.id}" }) { media ->
            MediaPosterCard(
              item = media,
              cardWidth = cardWidth,
              isInLibrary = media.id in libraryIds,
              onClick = { onOpenDetail(media.type, media.id) },
              onFocused = { viewModel.onItemFocused(media) },
              onOpenDetails = { onOpenDetail(media.type, media.id) },
              onToggleLibrary = { viewModel.toggleLibrary(media) }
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
  horizontalPadding: Dp
) {
  Text(
    text = title,
    style = MaterialTheme.typography.headlineMedium,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = Modifier.padding(horizontal = horizontalPadding)
  )
}

@Composable
private fun UpNextCard(
  item: HomeUpNextItem,
  onClick: () -> Unit
) {
  TvFocusableSurface(
    onClick = onClick,
    modifier = Modifier
      .width(222.dp)
      .testTag("up_next_card_${item.mediaId}_${item.season}_${item.episode}"),
    shape = RoundedCornerShape(10.dp),
    focusedScale = 1.04f
  ) { isFocused ->
    Surface(
      color = CinemaSurfaceHigh,
      shape = RoundedCornerShape(10.dp)
    ) {
      Row(
        modifier = Modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .width(54.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(8.dp))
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
            color = if (isFocused) AlabasterText else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "S%02d·E%02d".format(item.season, item.episode),
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber
          )
          Text(
            text = item.episodeTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

private const val HERO_AUTO_ADVANCE_MS = 7_000L

@Composable
private fun FeaturedHeroBanner(
  items: List<MediaItem>,
  libraryIds: Set<String>,
  isWideLayout: Boolean,
  onOpenDetail: (MediaItem) -> Unit,
  onToggleLibrary: (MediaItem) -> Unit
) {
  // Landscape phones are short and wide, so the hero follows the viewport
  // (about 52% on TV/wide layouts) instead of a fixed dp height that would
  // swallow the whole screen and hide the first rail.
  val screenHeight = LocalConfiguration.current.screenHeightDp.dp
  val isShortViewport = screenHeight < 480.dp
  val bannerHeight = when {
    isWideLayout && isShortViewport -> (screenHeight * 0.54f).coerceIn(200.dp, 250.dp)
    isWideLayout -> (screenHeight * 0.52f).coerceIn(200.dp, 380.dp)
    isShortViewport -> (screenHeight * 0.56f).coerceIn(200.dp, 260.dp)
    else -> (screenHeight * 0.42f).coerceIn(220.dp, 320.dp)
  }
  val horizontalPad = if (isWideLayout) 28.dp else 16.dp

  if (items.isEmpty()) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(bannerHeight)
        .clipToBounds()
        .background(CinemaObsidian)
    )
    return
  }

  var index by remember(items) { mutableIntStateOf(0) }
  val safeIndex = index.coerceIn(0, items.lastIndex)
  val item = items[safeIndex]

  var heroFocused by remember { mutableStateOf(false) }
  var revealStep by remember { mutableIntStateOf(0) }

  // Auto-advance every 7s unless any hero control currently holds D-pad focus.
  LaunchedEffect(items.size, safeIndex, heroFocused) {
    if (items.size > 1 && !heroFocused) {
      delay(HERO_AUTO_ADVANCE_MS)
      index = (safeIndex + 1) % items.size
    }
  }

  // Staggered editorial reveal: title, mono metadata, description, CTA pair.
  LaunchedEffect(safeIndex) {
    revealStep = 0
    repeat(4) {
      delay(250L)
      revealStep += 1
    }
  }

  // Ken Burns drift on the backdrop (1.00f -> 1.07f over 12s, reverse repeat).
  val kenBurns = rememberInfiniteTransition(label = "hero_ken_burns")
  val kbScale by kenBurns.animateFloat(
    initialValue = 1.00f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 12_000, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "hero_kb_scale"
  )

  val backdropUrl = item.backdropUrl ?: item.posterUrl

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(bannerHeight)
      .clipToBounds()
      .background(CinemaObsidian)
      .onFocusChanged { heroFocused = it.hasFocus }
  ) {
    Crossfade(
      targetState = backdropUrl,
      animationSpec = tween(durationMillis = 600),
      label = "hero_backdrop_crossfade"
    ) { imageUrl ->
      Box(modifier = Modifier.fillMaxSize()) {
        Image(
          painter = painterResource(id = R.drawable.img_hero_fallback),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              scaleX = kbScale
              scaleY = kbScale
            }
        )
        if (!imageUrl.isNullOrBlank()) {
          AsyncImage(
            model = imageUrl,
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
      }
    }

    // Dual directional scrims melt the artwork into the CinemaObsidian canvas
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            colors = listOf(
              CinemaObsidian.copy(alpha = 0.94f),
              CinemaObsidian.copy(alpha = 0.62f),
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
        .widthIn(max = 620.dp)
        .padding(
          start = horizontalPad,
          // Keep clear of the carousel pills in the bottom-right corner on a
          // short landscape hero where the synopsis and CTAs share the height.
          end = if (isShortViewport) horizontalPad + 104.dp else horizontalPad,
          bottom = if (isShortViewport) 14.dp else 26.dp
        )
    ) {
      RevealPane(visible = revealStep >= 1) {
        Text(
          text = item.title,
          style = when {
            isShortViewport -> MaterialTheme.typography.titleLarge
            isWideLayout -> MaterialTheme.typography.headlineLarge
            else -> MaterialTheme.typography.headlineMedium
          },
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = if (isShortViewport) 1 else 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      Spacer(Modifier.height(if (isShortViewport) 4.dp else 6.dp))

      RevealPane(visible = revealStep >= 2) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = item.type.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber
          )
          if (item.releaseInfo.isNotBlank()) {
            Text(
              text = item.releaseInfo,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1
            )
          }
          if (item.imdbRating.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
        }
      }

      if (item.description.isNotBlank()) {
        Spacer(Modifier.height(if (isShortViewport) 4.dp else 6.dp))
        RevealPane(visible = revealStep >= 3) {
          Text(
            text = item.description,
            style = if (isShortViewport) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Spacer(Modifier.height(if (isShortViewport) 8.dp else 12.dp))

      RevealPane(visible = revealStep >= 4) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TvActionButton(
            label = "Watch Now",
            icon = Icons.Filled.PlayArrow,
            onClick = { onOpenDetail(item) },
            primary = true,
            tag = "hero_primary_cta"
          )
          TvActionButton(
            label = if (item.id in libraryIds) "In Library" else "+ Library",
            icon = if (item.id in libraryIds) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            onClick = { onToggleLibrary(item) },
            primary = false,
            tag = "hero_library_cta"
          )
        }
      }
    }

    // Animated progress pills: clickable and D-pad focusable
    Row(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = horizontalPad, bottom = if (isShortViewport) 10.dp else 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      items.forEachIndexed { i, _ ->
        HeroProgressPill(
          selected = i == safeIndex,
          index = i,
          tag = "hero_pill_$i",
          onClick = { index = i }
        )
      }
    }
  }
}

@Composable
private fun RevealPane(
  visible: Boolean,
  content: @Composable () -> Unit
) {
  val density = LocalDensity.current
  val alpha by animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = tween(250),
    label = "hero_reveal_alpha"
  )
  val offset by animateDpAsState(
    targetValue = if (visible) 0.dp else 14.dp,
    animationSpec = tween(250),
    label = "hero_reveal_offset"
  )
  Box(
    modifier = Modifier.graphicsLayer {
      this.alpha = alpha
      translationY = with(density) { offset.toPx() }
    }
  ) {
    content()
  }
}

@Composable
private fun HeroProgressPill(
  selected: Boolean,
  index: Int,
  tag: String,
  onClick: () -> Unit
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val width by animateDpAsState(
    targetValue = if (selected) 24.dp else 8.dp,
    animationSpec = tween(220),
    label = "hero_pill_width"
  )
  val pillShape = RoundedCornerShape(999.dp)
  Box(
    modifier = Modifier
      .testTag(tag)
      .editorialDoubleRing(focused = isFocused, shape = pillShape, scaleOnFocus = 1.15f)
      .clip(pillShape)
      .focusable(interactionSource = interactionSource)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
      .padding(vertical = 6.dp)
      .width(width)
      .height(4.dp)
      .background(
        if (selected) ProjectorAmber else AlabasterText.copy(alpha = 0.35f)
      )
  )
}
