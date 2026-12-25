@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.cast.CastQueueItem
import io.github.askairt.cineratv.cast.buildCastQueue
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.MediaPosterCard
import io.github.askairt.cineratv.ui.components.TrailerHeroBackdrop
import io.github.askairt.cineratv.ui.components.TrailerPreviewAudioPill
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel
import io.github.askairt.cineratv.ui.viewmodel.DetailViewModel
import kotlinx.coroutines.delay

/**
 * Hands an external "watch on X" link to the provider's own app, preferring the
 * TV build when one is installed. Returns false when nothing on the device can
 * open it, so the caller can report that instead of failing silently.
 */
private fun launchExternalStream(
  context: android.content.Context,
  stream: StreamSource
): Boolean {
  val raw = stream.externalUrl ?: return false

  // The intent: form carries its own fallback (S.browser_fallback_url), and only
  // it can address a TV app directly; a plain https link would just open a browser.
  if (raw.startsWith("intent:", ignoreCase = true)) {
    return runCatching {
      val intent = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  return runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(raw)))
    true
  }.getOrDefault(false)
}

@Composable
fun DetailScreen(
  mediaType: MediaType,
  mediaId: String,
  viewModel: DetailViewModel,
  isWideLayout: Boolean,
  castViewModel: CastViewModel,
  onBack: () -> Unit,
  onStartPlayback: (PlaybackRequest) -> Unit,
  onCastStarted: () -> Unit,
  onOpenMagnetLauncher: () -> Unit,
  onOpenAddons: () -> Unit,
  providerName: String? = null,
  providerUrl: String? = null,
  onOpenDetail: ((MediaType, String) -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isInLibrary by viewModel.isInLibrary.collectAsStateWithLifecycle()
  val watchedEpisodeIds by viewModel.watchedEpisodeIds.collectAsStateWithLifecycle()
  val episodeProgress by viewModel.episodeProgress.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var castRequest by remember { mutableStateOf<PlaybackRequest?>(null) }
  var castQueue by remember { mutableStateOf<List<CastQueueItem>>(emptyList()) }
  var showCastDialog by remember { mutableStateOf(false) }
  val openExternalLink: (StreamSource) -> Unit = { stream ->
    val opened = launchExternalStream(context, stream)
    if (!opened) {
      Toast.makeText(
        context,
        "${stream.externalService ?: stream.title} is not installed on this device.",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  val isProvider = providerName != null

  fun currentCastQueue(): List<CastQueueItem> {
    val detail = uiState.detail ?: return emptyList()
    return buildCastQueue(
      mediaId = detail.id,
      mediaType = detail.type,
      title = detail.title,
      posterUrl = detail.posterUrl,
      backdropUrl = detail.backdropUrl,
      logoUrl = detail.logoUrl,
      releaseYear = detail.releaseInfo,
      providerName = detail.providerName,
      episodes = detail.episodes,
      currentEpisodeId = uiState.streamTargetEpisode?.id
    )
  }

  LaunchedEffect(mediaType, mediaId, providerName, providerUrl) {
    if (providerName != null && providerUrl != null) {
      viewModel.loadProvider(providerName, providerUrl)
    } else {
      viewModel.load(mediaType, mediaId)
    }
  }

  BackHandler(enabled = uiState.showStreamSheet) {
    viewModel.dismissStreamPicker()
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .clipToBounds()
      .background(CinemaObsidian)
      .testTag("detail_screen")
  ) {
    // Landscape phones are short and wide while TVs are tall: size the hero from
    // the actual viewport (about 52% TV / 46% mobile) instead of a fixed dp
    // height, so it never swallows a landscape screen or feels flat on a TV.
    val pad = if (isWideLayout) {
      if (maxWidth >= 1100.dp) 40.dp else 32.dp
    } else {
      16.dp
    }
    val heroHeight = if (isWideLayout) {
      (maxHeight * 0.52f).coerceIn(200.dp, 520.dp)
    } else {
      (maxHeight * 0.46f).coerceIn(220.dp, 360.dp)
    }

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
                onClick = {
                  if (providerName != null && providerUrl != null) {
                    viewModel.loadProvider(providerName, providerUrl)
                  } else {
                    viewModel.load(mediaType, mediaId)
                  }
                },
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
        val hasEpisodes = detail.type == MediaType.SERIES && detail.episodes.isNotEmpty()

        val listState = rememberLazyListState()
        val heroHeightPx = with(LocalDensity.current) { heroHeight.toPx() }
        val isHeroVisible by remember(listState, heroHeightPx) {
          derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
              listState.firstVisibleItemScrollOffset < heroHeightPx * 0.35f
          }
        }

        var isTrailerMuted by remember(detail.id) { mutableStateOf(true) }
        var isTrailerPlaying by remember(detail.id) { mutableStateOf(false) }
        // Bumped whenever the hero is tapped; TrailerPreviewPillHost watches it
        // (together with the trailer's playing state) to bring the pill back.
        var previewPillReveal by remember(detail.id) { mutableIntStateOf(0) }

        // Immersive trailer hero: renders the backdrop immediately, promotes to
        // a muted looping preview after 1.5s dwell, fades backdrop to pure black
        // while playing, and pauses itself when scrolled past 35% or sheet opens.
        TrailerHeroBackdrop(
          backdropUrl = detail.backdropUrl ?: detail.posterUrl,
          trailerStreamUrl = uiState.trailerStreamUrl,
          shouldPlay = isHeroVisible && !uiState.showStreamSheet,
          isMuted = isTrailerMuted,
          onTrailerPlayingChanged = { isTrailerPlaying = it },
          modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .testTag("detail_hero_backdrop")
        )

        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(detail.id, heroHeightPx) {
              // Tap anywhere over the hero to bring the preview pill back.
              // Taps on buttons are consumed by the buttons first; drags are
              // left to the LazyColumn so scrolling still works.
              detectTapGestures { offset ->
                if (offset.y <= heroHeightPx) previewPillReveal++
              }
            },
          contentPadding = PaddingValues(bottom = 48.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          // Top Back bar + interactive trailer audio toggle (overlays the hero)
          item(key = "detail_top_bar") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pad, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              TvActionButton(
                label = "Back",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBack,
                primary = false,
                tag = "detail_back_button"
              )
              TrailerPreviewPillHost(
                isPlaying = isTrailerPlaying,
                isMuted = isTrailerMuted,
                onToggleMute = { isTrailerMuted = !isTrailerMuted },
                revealKey = previewPillReveal
              )
            }
          }

          // Hero title, mono metadata, synopsis and unified action row
          item(key = "detail_hero_info") {
            DetailHeaderSection(
              detail = detail,
              isInLibrary = isInLibrary,
              isWideLayout = isWideLayout,
              horizontalPad = pad,
              topSpacer = (heroHeight - 150.dp).coerceAtLeast(0.dp),
              onWatchClick = {
                if (detail.type == MediaType.SERIES && seasonEpisodes.isNotEmpty()) {
                  viewModel.openStreamPickerForEpisode(seasonEpisodes.first())
                } else {
                  viewModel.openStreamPickerForMovie()
                }
              },
              onToggleLibrary = viewModel::toggleLibrary,
              onOpenMagnetLauncher = onOpenMagnetLauncher,
              onOpenCast = {
                castRequest = null
                castQueue = emptyList()
                showCastDialog = true
              },
              showLibrary = !isProvider,
              showMagnet = !isProvider,
              providerName = providerName
            )
          }

          // Where to Watch: guide addon (WatchHub) deep links.
          if (!isProvider && (uiState.watchLinks.isNotEmpty() || uiState.isLoadingWatchLinks)) {
            item(key = "detail_watch_links") {
              WatchLinksSection(
                links = uiState.watchLinks,
                isLoading = uiState.isLoadingWatchLinks,
                horizontalPad = pad,
                onOpen = openExternalLink
              )
            }
          }

          // Always show Cast & Crew (Director/Producer names + full cast portrait row)
          item(key = "detail_cast") {
            CastAndCrewSection(
              directors = detail.directors,
              producers = detail.producers,
              cast = detail.castMembers.ifEmpty { detail.cast.map { CastMember(it) } },
              horizontalPad = pad
            )
          }

          // Episodes section for series (shown directly beneath Cast & Crew)
          if (hasEpisodes) {
            item(key = "detail_episodes_header") {
              Text(
                text = "Episodes",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = pad)
              )
            }
            item(key = "detail_seasons") {
              LazyRow(
                contentPadding = PaddingValues(horizontal = pad),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                items(seasons, key = { it }) { seasonNum ->
                  CinemaChip(
                    label = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                    selected = uiState.selectedSeason == seasonNum,
                    onClick = { viewModel.selectSeason(seasonNum) },
                    tag = "season_chip_$seasonNum",
                    compact = true
                  )
                }
              }
            }
            if (seasonEpisodes.isEmpty()) {
              item(key = "episodes_empty") {
                Text(
                  text = "No episodes listed for this season.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = pad)
                )
              }
            } else {
              items(seasonEpisodes, key = { it.id }) { ep ->
                val isEpWatched = ep.id in watchedEpisodeIds
                EpisodeCardRow(
                  episode = ep,
                  isWatched = isEpWatched,
                  progress = if (isEpWatched) 1f else episodeProgress[ep.id],
                  onClick = { viewModel.openStreamPickerForEpisode(ep) },
                  onMarkWatched = { viewModel.markEpisodeWatched(ep) },
                  onUnsetWatched = { viewModel.unmarkEpisodeWatched(ep.id) },
                  modifier = Modifier.padding(horizontal = pad)
                )
              }
            }
          }

          // Similar Movies / Series matching primary genres
          if (uiState.similarItems.isNotEmpty() && onOpenDetail != null) {
            item(key = "detail_similar_titles") {
              SimilarTitlesSection(
                isSeries = detail.type == MediaType.SERIES,
                items = uiState.similarItems,
                horizontalPad = pad,
                onOpenDetail = onOpenDetail
              )
            }
          }
        }

        // Stream Sources sidebar. Kept composed while hidden so the slide-out
        // animation can run; `visible` drives both enter and exit.
        StreamPickerPage(
          visible = uiState.showStreamSheet,
          targetLabel = uiState.streamTargetLabel,
          query = uiState.streamQuery,
          onSelectStream = { stream ->
            if (stream.kind == StreamKind.EXTERNAL_LINK) {
              openExternalLink(stream)
            } else {
              viewModel.buildPlaybackRequest(stream)?.let { req ->
                viewModel.dismissStreamPicker()
                onStartPlayback(req)
              }
            }
          },
          onCastStream = { stream ->
            if (stream.kind == StreamKind.EXTERNAL_LINK) {
              openExternalLink(stream)
            } else {
              viewModel.buildPlaybackRequest(stream)?.let { req ->
                viewModel.dismissStreamPicker()
                castRequest = req
                castQueue = currentCastQueue()
                showCastDialog = true
              }
            }
          },
          onRetry = {
            val episode = uiState.streamTargetEpisode
            if (episode != null) {
              viewModel.openStreamPickerForEpisode(episode)
            } else {
              viewModel.openStreamPickerForMovie()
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

        if (showCastDialog) {
          val pendingCast = castRequest
          CastDeviceDialog(
            viewModel = castViewModel,
            request = pendingCast,
            startPositionMs = 0L,
            initialSubtitle = null,
            queue = castQueue,
            onDismiss = { showCastDialog = false },
            onCastStarted = {
              showCastDialog = false
              castRequest = null
              castQueue = emptyList()
              if (pendingCast != null) onCastStarted()
            }
          )
        }
      }
    }
  }
}

/** Inactivity window before the trailer audio pill fades away. */
internal const val TRAILER_PILL_AUTO_HIDE_MS = 3_800L

/**
 * Hosts the Detail hero's `PREVIEW · MUTED/SOUND` audio pill.
 *
 * The pill appears when [isPlaying] turns true and fades out after
 * [TRAILER_PILL_AUTO_HIDE_MS] of inactivity. It returns whenever [revealKey]
 * changes (a tap on the hero), the user toggles mute, or the pill gains D-pad
 * focus. While focused it stays visible; losing focus restarts the countdown.
 */
@Composable
internal fun TrailerPreviewPillHost(
  isPlaying: Boolean,
  isMuted: Boolean,
  onToggleMute: () -> Unit,
  modifier: Modifier = Modifier,
  revealKey: Int = 0
) {
  var visible by remember(isPlaying) { mutableStateOf(isPlaying) }
  var reset by remember { mutableIntStateOf(0) }
  var focused by remember { mutableStateOf(false) }

  LaunchedEffect(isPlaying, revealKey, reset) {
    if (isPlaying) {
      visible = true
      delay(TRAILER_PILL_AUTO_HIDE_MS)
      if (!focused) visible = false
    } else {
      visible = false
    }
  }

  AnimatedVisibility(
    visible = isPlaying && visible,
    enter = fadeIn(tween(220)),
    exit = fadeOut(tween(450)),
    modifier = modifier
  ) {
    TrailerPreviewAudioPill(
      isMuted = isMuted,
      onToggleMute = {
        onToggleMute()
        reset++
      },
      modifier = Modifier
        .testTag("trailer_preview_pill")
        .onFocusChanged { state ->
          if (state.hasFocus) {
            reset++
          } else if (focused) {
            // Keep counting down once focus leaves the pill.
            reset++
          }
          focused = state.hasFocus
        }
    )
  }
}

/**
 * "Where to Watch" strip for guide links (WatchHub and similar add-ons).
 */
@Composable
private fun WatchLinksSection(
  links: List<StreamSource>,
  isLoading: Boolean,
  horizontalPad: Dp,
  onOpen: (StreamSource) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("detail_watch_links"),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Text(
      text = "Where to Watch",
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(horizontal = horizontalPad)
    )

    if (links.isEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = horizontalPad, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            color = ProjectorAmber,
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp
          )
          Text(
            text = "Looking for streaming services…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    } else {
      LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPad),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(links, key = { "watch_${it.id}" }) { link ->
          TvActionButton(
            label = link.externalService?.takeIf { it.isNotBlank() } ?: link.addonName,
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            onClick = { onOpen(link) },
            primary = false,
            tag = "detail_watch_link_${link.id}"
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
  horizontalPad: Dp,
  topSpacer: Dp,
  onWatchClick: () -> Unit,
  onToggleLibrary: () -> Unit,
  onOpenMagnetLauncher: () -> Unit,
  onOpenCast: () -> Unit,
  showLibrary: Boolean = true,
  showMagnet: Boolean = true,
  providerName: String? = null
) {
  var descriptionExpanded by remember(detail.id) { mutableStateOf(false) }
  val isSeries = detail.type == MediaType.SERIES
  val firstSeasonEpisode = detail.episodes.firstOrNull()

  Column(
    modifier = Modifier
      .widthIn(max = 1180.dp)
      .fillMaxWidth()
      .padding(horizontal = horizontalPad),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Spacer(Modifier.height(topSpacer))

    Text(
      text = detail.title,
      style = if (isWideLayout) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge,
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis
    )

    // Mono metadata row
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = detail.type.label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = ProjectorAmber
      )
      if (!providerName.isNullOrBlank()) {
        Text(
          text = "VIA ${providerName.uppercase()}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (detail.releaseInfo.isNotBlank()) {
        Text(
          text = detail.releaseInfo,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (detail.runtime.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp)
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = detail.runtime,
            style = MaterialTheme.typography.labelSmall,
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
            modifier = Modifier.size(12.dp)
          )
          Spacer(Modifier.width(3.dp))
          Text(
            text = "${detail.imdbRating} IMDB",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
          )
        }
      }
    }

    if (detail.genres.isNotEmpty()) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        detail.genres.take(6).forEach { genre ->
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = CinemaSurfaceHigh
          ) {
            Text(
              text = genre,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      }
    }

    if (detail.description.isNotBlank()) {
      val longText = detail.description.length > 160
      Text(
        text = detail.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
        maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
          .widthIn(max = 760.dp)
          .then(
            if (longText) {
              Modifier.clickable { descriptionExpanded = !descriptionExpanded }
            } else {
              Modifier
            }
          )
      )
      if (longText) {
        Text(
          text = if (descriptionExpanded) "Show less" else "Read more",
          style = MaterialTheme.typography.labelSmall,
          color = ProjectorAmber,
          modifier = Modifier
            .clickable { descriptionExpanded = !descriptionExpanded }
            .testTag("detail_description_toggle")
        )
      }
    }

    Spacer(Modifier.height(2.dp))

    // Unified action row: Play / Resume, Watchlist, Sources, Cast, Magnet
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      item {
        TvActionButton(
          label = if (isSeries) {
            "Play S${firstSeasonEpisode?.season ?: 1}·E${firstSeasonEpisode?.episode ?: 1}"
          } else {
            "Play / Resume"
          },
          icon = Icons.Filled.PlayArrow,
          onClick = onWatchClick,
          primary = true,
          tag = "detail_watch_button"
        )
      }
      if (showLibrary) {
        item {
          TvActionButton(
            label = if (isInLibrary) "In Library" else "Watchlist",
            icon = if (isInLibrary) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            onClick = onToggleLibrary,
            primary = false,
            tag = "detail_library_button"
          )
        }
      }
      item {
        TvActionButton(
          label = "Sources",
          icon = Icons.Filled.PlayArrow,
          onClick = onWatchClick,
          primary = false,
          tag = "detail_sources_button"
        )
      }
      item {
        TvActionButton(
          label = "Cast",
          icon = Icons.Filled.Cast,
          onClick = onOpenCast,
          primary = false,
          tag = "detail_cast_button"
        )
      }
      if (showMagnet) {
        item {
          TvActionButton(
            label = "Magnet",
            icon = Icons.Filled.Link,
            onClick = onOpenMagnetLauncher,
            primary = false,
            tag = "detail_magnet_button"
          )
        }
      }
    }
  }
}

@Composable
private fun CastAndCrewSection(
  directors: List<String>,
  producers: List<String>,
  cast: List<CastMember>,
  horizontalPad: Dp
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("detail_cast_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Text(
      text = "Cast & Crew",
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(horizontal = horizontalPad)
    )
    if (directors.isEmpty() && producers.isEmpty() && cast.isEmpty()) {
      Text(
        text = "No cast or crew information is available for this title.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = horizontalPad)
      )
      return@Column
    }
    if (directors.isNotEmpty() || producers.isNotEmpty()) {
      Column(
        modifier = Modifier
          .widthIn(max = 1180.dp)
          .fillMaxWidth()
          .padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        if (directors.isNotEmpty()) {
          CrewNamesRow(
            label = if (directors.size > 1) "DIRECTORS" else "DIRECTOR",
            names = directors.joinToString(", "),
            tag = "detail_directors_row"
          )
        }
        if (producers.isNotEmpty()) {
          CrewNamesRow(
            label = if (producers.size > 1) "PRODUCERS" else "PRODUCER",
            names = producers.joinToString(", "),
            tag = "detail_producers_row"
          )
        }
      }
    }
    if (cast.isNotEmpty()) {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("detail_cast_row")
      ) {
        itemsIndexed(cast, key = { index, member -> "cast_${index}_${member.name}" }) { _, member ->
          CastPortraitCard(member)
        }
      }
    }
  }
}

@Composable
private fun CrewNamesRow(
  label: String,
  names: String,
  tag: String
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.Top
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = ProjectorAmber,
      modifier = Modifier
        .width(84.dp)
        .padding(top = 2.dp)
    )
    Text(
      text = names,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f)
    )
  }
}

/**
 * Editorial cast portrait: rounded 2:3-ish portrait frame with an initials
 * monogram tinted from the active palette. When the metadata source supplied a
 * photo URL it is drawn on top, so a missing or broken image simply reveals the
 * monogram underneath instead of an empty placeholder.
 */
@Composable
private fun CastPortraitCard(
  member: CastMember,
  modifier: Modifier = Modifier
) {
  val initials = remember(member.name) { initialsOf(member.name) }
  val tint = remember(member.name) {
    val palette = listOf(ProjectorAmber, TerracottaAccent, StreamReadyEmerald, CinemaOutline)
    palette[(member.name.hashCode() and Int.MAX_VALUE) % palette.size]
  }

  Column(
    modifier = modifier
      .width(98.dp)
      .testTag("cast_card_${member.name}"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp)
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(116.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(CinemaSurfaceHigh)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(tint.copy(alpha = 0.45f), CinemaSurfaceElevated)
            )
          ),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = initials,
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          color = AlabasterText.copy(alpha = 0.9f)
        )
      }
      if (!member.photoUrl.isNullOrBlank()) {
        val portraitContext = LocalContext.current
        val portraitRequest = remember(member.photoUrl) {
          ImageRequest.Builder(portraitContext)
            .data(member.photoUrl)
            .addHeader("User-Agent", "CineraTV/1.8 (Android; editorial media client)")
            .crossfade(true)
            .build()
        }
        AsyncImage(
          model = portraitRequest,
          contentDescription = member.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .testTag("cast_portrait_${member.name}")
        )
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color.Transparent, CinemaObsidian.copy(alpha = 0.55f))
            )
          )
      )
    }
    Text(
      text = member.name,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis
    )
    member.character?.takeIf { it.isNotBlank() }?.let { role ->
      Text(
        text = role.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

private fun initialsOf(name: String): String {
  val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
  return when {
    parts.isEmpty() -> "?"
    parts.size == 1 -> parts[0].take(2).uppercase()
    else -> "${parts[0].first()}${parts[1].first()}".uppercase()
  }
}

@Composable
private fun SimilarTitlesSection(
  isSeries: Boolean,
  items: List<MediaItem>,
  horizontalPad: Dp,
  onOpenDetail: (MediaType, String) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 8.dp)
      .testTag("detail_similar_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Text(
      text = if (isSeries) "Similar Series" else "Similar Movies",
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(horizontal = horizontalPad)
    )
    LazyRow(
      contentPadding = PaddingValues(horizontal = horizontalPad),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("detail_similar_row")
    ) {
      items(items, key = { "similar_${it.id}" }) { item ->
        MediaPosterCard(
          item = item,
          onClick = { onOpenDetail(item.type, item.id) },
          onFocused = {}
        )
      }
    }
  }
}

@Composable
private fun EpisodeCardRow(
  episode: EpisodeItem,
  isWatched: Boolean,
  progress: Float? = null,
  onClick: () -> Unit,
  onMarkWatched: () -> Unit,
  onUnsetWatched: () -> Unit,
  modifier: Modifier = Modifier
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxWidth()) {
    TvFocusableSurface(
      onClick = onClick,
      onLongClick = { menuExpanded = true },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("episode_card_${episode.id}"),
      shape = RoundedCornerShape(10.dp),
      focusedScale = 1.02f
    ) { isFocused ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .width(140.dp)
            .height(79.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CinemaSurfaceHigh)
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_hero_fallback),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.4f
          )
          if (!episode.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
              model = episode.thumbnailUrl,
              contentDescription = episode.title,
              contentScale = androidx.compose.ui.layout.ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          }
          Box(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(5.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(CinemaObsidian.copy(alpha = 0.85f))
              .padding(horizontal = 5.dp, vertical = 2.dp)
          ) {
            Text(
              text = "S%02d·E%02d".format(episode.season, episode.episode),
              style = MaterialTheme.typography.labelSmall,
              color = ProjectorAmber
            )
          }
          if (progress != null && progress > 0f) {
            Box(
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp)
                .background(AlabasterText.copy(alpha = 0.16f))
                .testTag("episode_progress_bar_${episode.id}")
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth(progress.coerceIn(0f, 1f))
                  .height(3.dp)
                  .background(if (isWatched) StreamReadyEmerald else ProjectorAmber)
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = episode.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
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
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        if (isWatched) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = "Watched",
            tint = StreamReadyEmerald,
            modifier = Modifier
              .size(20.dp)
              .testTag("episode_watched_icon_${episode.id}")
          )
        }

        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = "Play episode",
          tint = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(24.dp)
        )
      }
    }

    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
      modifier = Modifier.background(CinemaSurface)
    ) {
      DropdownMenuItem(
        text = {
          Text(
            text = "Set as Watched",
            style = MaterialTheme.typography.bodyMedium,
            color = if (!isWatched) StreamReadyEmerald else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (!isWatched) StreamReadyEmerald else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp)
          )
        },
        enabled = !isWatched,
        onClick = {
          menuExpanded = false
          onMarkWatched()
        },
        modifier = Modifier.testTag("episode_menu_mark_watched")
      )
      DropdownMenuItem(
        text = {
          Text(
            text = "Unset Watched",
            style = MaterialTheme.typography.bodyMedium,
            color = if (isWatched) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (isWatched) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp)
          )
        },
        enabled = isWatched,
        onClick = {
          menuExpanded = false
          onUnsetWatched()
        },
        modifier = Modifier.testTag("episode_menu_unset_watched")
      )
    }
  }
}
