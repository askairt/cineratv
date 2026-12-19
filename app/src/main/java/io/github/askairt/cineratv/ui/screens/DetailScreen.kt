package io.github.askairt.cineratv.ui.screens

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.cast.CastQueueItem
import io.github.askairt.cineratv.cast.buildCastQueue
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.ui.viewmodel.DetailViewModel
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel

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
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isInLibrary by viewModel.isInLibrary.collectAsStateWithLifecycle()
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
              onOpenMagnetLauncher = onOpenMagnetLauncher,
              showLibrary = !isProvider,
              showMagnet = !isProvider,
              providerName = providerName
            )
          }

          // Where to Watch: guide addon (WatchHub) deep links. Deliberately on
          // the title page, not in the stream picker, because they are pointers
          // to another app rather than playable sources.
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

        val pendingCast = castRequest
        if (showCastDialog && pendingCast != null) {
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
              onCastStarted()
            }
          )
        }
      }
    }
  }
}

/**
 * "Where to Watch" strip for guide links (WatchHub and similar add-ons).
 *
 * These are not playable files: each button hands the title to a streaming
 * service's own app or website. Showing them here means the user sees Netflix /
 * Prime Video / HBO availability without opening the stream picker first.
 */
@Composable
private fun WatchLinksSection(
  links: List<StreamSource>,
  isLoading: Boolean,
  horizontalPad: androidx.compose.ui.unit.Dp,
  onOpen: (StreamSource) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("detail_watch_links"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Text(
      text = "Where to Watch",
      style = MaterialTheme.typography.headlineMedium,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(horizontal = horizontalPad)
    )
    Text(
      text = "Streaming services reported by guide add-ons such as WatchHub. Opens the provider's own app when it is installed.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = horizontalPad)
    )

    if (links.isEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = horizontalPad, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            color = ProjectorAmber,
            modifier = Modifier.size(18.dp),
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
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        items(links, key = { "watch_${it.id}" }) { link ->
          TvActionButton(
            label = link.externalService?.takeIf { it.isNotBlank() } ?: link.addonName,
            icon = Icons.Filled.OpenInNew,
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
  horizontalPad: androidx.compose.ui.unit.Dp,
  onWatchClick: () -> Unit,
  onToggleLibrary: () -> Unit,
  onOpenMagnetLauncher: () -> Unit,
  showLibrary: Boolean = true,
  showMagnet: Boolean = true,
  providerName: String? = null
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
        if (!providerName.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = CinemaSurfaceHigh
          ) {
            Text(
              text = "via $providerName",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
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
        if (showLibrary) {
          item {
            TvActionButton(
              label = if (isInLibrary) "In Library" else "Add to Library",
              icon = if (isInLibrary) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
              onClick = onToggleLibrary,
              primary = false,
              tag = "detail_library_button"
            )
          }
        }
        if (showMagnet) {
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
