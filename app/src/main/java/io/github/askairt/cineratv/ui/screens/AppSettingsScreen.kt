@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.BuildConfig
import io.github.askairt.cineratv.data.provider.LinkCache
import io.github.askairt.cineratv.data.settings.HeroMode
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.settings.ThemeMode
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.data.trakt.TraktHistoryItem
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.formatBytes
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.CineraPaletteId
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel

/**
 * App-wide settings, reachable from the main navigation where the Magnet tab
 * used to be.
 *
 * Everything here is state the app already owns: appearance (palette + light/
 * dark/system), the unified stream quality limits shared with the Addons screen,
 * the resolved-link and torrent caches, and the magnet/direct-URL launcher that
 * no longer deserves a tab of its own.
 */
@Composable
fun AppSettingsScreen(
  viewModel: AddonsAndMagnetViewModel,
  castViewModel: CastViewModel,
  isWideLayout: Boolean,
  onOpenMagnetLauncher: () -> Unit,
  onOpenCastControls: () -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val castState by castViewModel.uiState.collectAsStateWithLifecycle()
  val homeSettings by HomePrefs.settings.collectAsStateWithLifecycle()
  var showCastDialog by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val dark = ThemePrefs.isDark(context)
  val pad = if (isWideLayout) 28.dp else 16.dp

  LaunchedEffect(Unit) {
    viewModel.refreshLinkCacheStats()
    viewModel.refreshCacheSize()
    viewModel.checkForUpdatesIfNeeded()
    viewModel.checkTraktIfNeeded()
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("app_settings_screen"),
    contentPadding = PaddingValues(horizontal = pad, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp)
  ) {
    item(key = "settings_header") {
      Column(modifier = Modifier.widthIn(max = 880.dp)) {
        Text(
          text = "App Settings",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "Look and feel, stream quality limits, and the caches Cinera keeps " +
            "so playback starts instantly.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    // 1. Appearance: mode + palette
    item(key = "appearance_card") {
      SettingsCard(title = "Appearance", tag = "settings_appearance_card") {
        Text(
          text = "Mode",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "Dark is the default cinema look. Light is easier to read in a bright " +
            "room; System follows the device's night setting.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(ThemeMode.entries.toList(), key = { "theme_mode_${it.name}" }) { mode ->
            CinemaChip(
              label = mode.label,
              selected = ThemePrefs.mode == mode,
              onClick = { ThemePrefs.setMode(mode) },
              tag = "settings_theme_mode_${mode.name.lowercase()}",
              compact = true
            )
          }
        }

        Spacer(Modifier.height(4.dp))
        Text(
          text = "Theme colour",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "Each palette has its own Light and Dark variant, applied to every " +
            "screen and the player.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          CineraPaletteId.entries.forEach { palette ->
            PaletteCard(
              palette = palette,
              selected = ThemePrefs.palette == palette,
              dark = dark,
              onClick = { ThemePrefs.setPalette(palette) },
              tag = "settings_palette_${palette.name.lowercase()}"
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "Selected:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(
            text = "${ThemePrefs.palette.label} • ${if (dark) "Dark" else "Light"} • " +
              ThemePrefs.mode.label,
            style = MaterialTheme.typography.labelMedium,
            color = ProjectorAmber,
            modifier = Modifier.testTag("settings_theme_summary")
          )
        }
      }
    }

    // 2. Home shelves and hero banner
    item(key = "settings_home_card") {
      SettingsCard(title = "Home", tag = "settings_home_card") {
        Text(
          text = "The hero banner rotates through trending titles or random picks " +
            "from the shelves you enable. Focusing a shelf title pins it for a while.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
          text = "Hero banner",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(HeroMode.entries.toList(), key = { "home_hero_${it.name}" }) { mode ->
            CinemaChip(
              label = mode.label,
              selected = homeSettings.heroMode == mode,
              onClick = { HomePrefs.setHeroMode(mode) },
              tag = "settings_home_hero_${mode.name.lowercase()}",
              compact = true
            )
          }
        }
        Text(
          text = "Shelves",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          HomeShelfToggle(
            label = "Trending",
            selected = homeSettings.showTrending,
            tag = "settings_home_trending",
            onChange = HomePrefs::setShowTrending
          )
          HomeShelfToggle(
            label = "Top Rated",
            selected = homeSettings.showTopRated,
            tag = "settings_home_top_rated",
            onChange = HomePrefs::setShowTopRated
          )
          HomeShelfToggle(
            label = "New Releases",
            selected = homeSettings.showNewReleases,
            tag = "settings_home_new_releases",
            onChange = HomePrefs::setShowNewReleases
          )
          HomeShelfToggle(
            label = "Genre Shelves",
            selected = homeSettings.showGenreShelves,
            tag = "settings_home_genres",
            onChange = HomePrefs::setShowGenreShelves
          )
          HomeShelfToggle(
            label = "Kids",
            selected = homeSettings.showKids,
            tag = "settings_home_kids",
            onChange = HomePrefs::setShowKids
          )
          HomeShelfToggle(
            label = "Open Cinema",
            selected = homeSettings.showOpenCinema,
            tag = "settings_home_open_cinema",
            onChange = HomePrefs::setShowOpenCinema
          )
        }
        Text(
          text = "Genre shelves add Action, Comedy, Sci-Fi, Horror, Drama and " +
            "Romance rows (movies and series mixed). Kids mixes Family and Animation.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    // 2. Stream & quality preferences
    item(key = "settings_cast_card") {
      SettingsCard(title = "TV Casting", tag = "settings_cast_card") {
        Text(
          text = "Resolve a title on this phone and play it on an Android 6+ TV " +
            "receiver over your Wi-Fi. The TV never needs CloudStream extensions or " +
            "a torrent engine.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        castState.session?.let { session ->
          Text(
            text = if (session.error != null) {
              "Casting ${session.title}: ${session.error}"
            } else {
              "Casting ${session.title} on ${session.receiverName}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (session.error != null) {
              MaterialTheme.colorScheme.error
            } else {
              StreamReadyEmerald
            }
          )
        }
        if (castState.receivers.isNotEmpty()) {
          Text(
            text = "${castState.receivers.size} paired TV(s)",
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          if (castState.session != null) {
            TvActionButton(
              label = "Open controls",
              onClick = onOpenCastControls,
              tag = "settings_cast_controls"
            )
          }
          TvActionButton(
            label = "Pair / manage TVs",
            onClick = { showCastDialog = true },
            primary = castState.session == null,
            tag = "settings_cast_pair"
          )
        }
        if (showCastDialog) {
          CastDeviceDialog(
            viewModel = castViewModel,
            request = null,
            startPositionMs = 0L,
            initialSubtitle = null,
            onDismiss = { showCastDialog = false },
            onCastStarted = {}
          )
        }
      }
    }

    // 3. Stream & quality preferences
    item(key = "settings_stream_card") {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StreamPreferencesCard(
          allowedQualities = uiState.allowedQualities,
          maxPerQuality = uiState.maxPerQuality,
          sortOrder = uiState.streamSortOrder,
          onToggleQuality = viewModel::toggleQuality,
          onMaxPerQuality = viewModel::setMaxPerQuality,
          onSortOrder = viewModel::setStreamSortOrder,
          title = "Stream & Quality Preferences",
          description = "The same unified filter and per-quality cap the Addons screen " +
            "uses, applied while sources are collected for the Watch picker and the " +
            "in-player source drawer."
        )
        if (uiState.providerError && uiState.providerMessage != null) {
          Text(
            text = uiState.providerMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
      }
    }

    // 3. Trakt account: device-code login, watched history, auto scrobble
    item(key = "settings_trakt_card") {
      SettingsCard(title = "Trakt", tag = "settings_trakt_card") {
        if (uiState.traktLoggedIn) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Sync,
              contentDescription = null,
              tint = ProjectorAmber,
              modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Signed in to Trakt",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = uiState.traktUsername?.let { "Account: $it" }
                  ?: "Watched titles are marked on Trakt when playback finishes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TvActionButton(
                label = if (uiState.traktIsLoadingHistory) "Loading…" else "Refresh History",
                icon = Icons.Filled.Refresh,
                onClick = viewModel::refreshTraktHistory,
                primary = false,
                tag = "settings_trakt_refresh"
              )
              TvActionButton(
                label = "Logout",
                onClick = viewModel::logoutTrakt,
                primary = false,
                tag = "settings_trakt_logout"
              )
            }
          }

          Text(
            text = "Watched history from Trakt",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          when {
            uiState.traktIsLoadingHistory && uiState.traktHistory.isEmpty() -> Text(
              text = "Loading history…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            uiState.traktHistory.isEmpty() -> Text(
              text = "No watched history found on this Trakt account.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> Column(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_trakt_history"),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              uiState.traktHistory.forEach { item ->
                TraktHistoryRow(item)
              }
            }
          }
        } else {
          Text(
            text = "Connect your Trakt account to read your watch history and to mark " +
              "titles or episodes as watched when you finish them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          val device = uiState.traktDeviceCode
          if (device == null) {
            OutlinedTextField(
              value = uiState.traktClientId,
              onValueChange = viewModel::updateTraktClientId,
              label = { Text("Trakt Client ID") },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ProjectorAmber,
                unfocusedBorderColor = CinemaOutline,
                focusedContainerColor = CinemaSurfaceHigh,
                unfocusedContainerColor = CinemaSurfaceHigh
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_trakt_client_id")
            )
            OutlinedTextField(
              value = uiState.traktClientSecret,
              onValueChange = viewModel::updateTraktClientSecret,
              label = { Text("Trakt Client Secret") },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ProjectorAmber,
                unfocusedBorderColor = CinemaOutline,
                focusedContainerColor = CinemaSurfaceHigh,
                unfocusedContainerColor = CinemaSurfaceHigh
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_trakt_client_secret")
            )
            Text(
              text = "Trakt requires each app to use its own API keys. Create a free " +
                "API app at trakt.tv/settings/apps/api, then paste its Client ID " +
                "and Client Secret here.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TvActionButton(
              label = if (uiState.traktIsLoggingIn) "Starting…" else "Login with Trakt",
              icon = Icons.AutoMirrored.Filled.Login,
              onClick = viewModel::loginWithTrakt,
              primary = true,
              tag = "settings_trakt_login"
            )
          } else {
            Text(
              text = "Open this page on a phone or computer and enter the code below:",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = device.verificationUrl,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = device.userCode,
              style = MaterialTheme.typography.headlineMedium,
              color = ProjectorAmber,
              modifier = Modifier.testTag("settings_trakt_user_code")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              TvActionButton(
                label = "Open Activate Page",
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = { openExternalUrl(context, device.verificationUrl) },
                primary = true,
                tag = "settings_trakt_open_activate"
              )
              TvActionButton(
                label = "Cancel",
                onClick = viewModel::cancelTraktLogin,
                primary = false,
                tag = "settings_trakt_cancel"
              )
            }
            Text(
              text = "Waiting for Trakt authorization…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (uiState.traktMessage != null) {
          Text(
            text = uiState.traktMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = if (uiState.traktError) {
              MaterialTheme.colorScheme.error
            } else {
              StreamReadyEmerald
            },
            modifier = Modifier.testTag("settings_trakt_message")
          )
        }
      }
    }

    // 4. Resolved-link cache
    item(key = "link_cache_card") {
      SettingsCard(title = "Resolved Link Cache", tag = "settings_link_cache_card") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.SwapHoriz,
            contentDescription = null,
            tint = ProjectorAmber,
            modifier = Modifier.size(28.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${uiState.linkCacheEntries} of ${LinkCache.MAX_ENTRIES} titles cached",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "CloudStream providers keep their resolved links for " +
                "${LinkCache.TTL_MS / 60_000} minutes, so re-opening a title or switching " +
                "sources does not re-run every extractor. Clearing makes the next Watch " +
                "open resolve from scratch.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          TvActionButton(
            label = "Clear Links",
            icon = Icons.Filled.DeleteSweep,
            onClick = {
              viewModel.clearLinkCache()
              viewModel.refreshLinkCacheStats()
            },
            primary = false,
            tag = "settings_clear_link_cache"
          )
        }
      }
    }

    // 4. Torrent cache (existing storage control)
    item(key = "settings_storage_card") {
      SettingsCard(title = "Stream Storage", tag = "settings_storage_card") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Storage,
            contentDescription = null,
            tint = ProjectorAmber,
            modifier = Modifier.size(28.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Local torrent stream cache",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "App-private storage, no permissions required. Currently using " +
                formatBytes(uiState.cacheSizeBytes) + ".",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          TvActionButton(
            label = "Clear Cache",
            icon = Icons.Filled.DeleteSweep,
            onClick = viewModel::clearTorrentCache,
            primary = false,
            tag = "settings_clear_torrent_cache"
          )
        }
        if (uiState.statusMessage != null) {
          Text(
            text = uiState.statusMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = if (uiState.isError) {
              MaterialTheme.colorScheme.error
            } else {
              StreamReadyEmerald
            }
          )
        }
      }
    }

    // 5. Magnet / direct URL launcher, now without a navigation tab
    item(key = "settings_magnet_card") {
      SettingsCard(title = "Magnet & Direct URL", tag = "settings_magnet_card") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Link,
            contentDescription = null,
            tint = ProjectorAmber,
            modifier = Modifier.size(28.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Open a link directly",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Paste a magnet or direct video URL, or pick a recent one. The same " +
                "launcher is still reachable from a title page.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          TvActionButton(
            label = "Open Launcher",
            icon = Icons.Filled.Link,
            onClick = onOpenMagnetLauncher,
            primary = false,
            tag = "settings_open_magnet_launcher"
          )
        }
      }
    }

    // 6. In-app update from GitHub releases
    item(key = "settings_update_card") {
      SettingsCard(title = "App Update", tag = "settings_update_card") {
        val info = uiState.updateInfo
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.SystemUpdate,
            contentDescription = null,
            tint = ProjectorAmber,
            modifier = Modifier.size(28.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Installed version ${uiState.currentVersion}",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = when {
                uiState.isCheckingUpdate -> "Checking GitHub for the latest release…"
                info != null && uiState.updateAvailable ->
                  "New version ${info.version} is available" +
                    if (info.apkSizeBytes > 0L) " (${formatBytes(info.apkSizeBytes)})" else ""
                info != null -> "You are on the latest version."
                else -> "Checks GitHub Releases for a newer APK and installs it in place."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          TvActionButton(
            label = if (uiState.isCheckingUpdate) "Checking…" else "Check for Updates",
            icon = Icons.Filled.Refresh,
            onClick = { viewModel.checkForUpdates() },
            primary = false,
            tag = "settings_check_update"
          )
        }

        if (info != null && uiState.updateAvailable) {
          Text(
            text = "Changelog for ${info.version}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 220.dp)
              .testTag("settings_update_changelog"),
            shape = RoundedCornerShape(12.dp),
            color = CinemaSurfaceHigh
          ) {
            Text(
              text = info.changelog.trim().ifBlank {
                "No changelog was published for this release."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
            )
          }

          if (uiState.isDownloadingUpdate) {
            val fraction = if (uiState.updateBytesTotal > 0L) {
              (uiState.updateBytesDone.toFloat() / uiState.updateBytesTotal).coerceIn(0f, 1f)
            } else {
              0f
            }
            LinearProgressIndicator(
              progress = { fraction },
              modifier = Modifier.fillMaxWidth()
            )
            Text(
              text = "Downloading… ${(fraction * 100).toInt()}% " +
                "(${formatBytes(uiState.updateBytesDone)} / ${formatBytes(uiState.updateBytesTotal)})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          } else if (uiState.updateReadyToInstall) {
            TvActionButton(
              label = "Install Update",
              icon = Icons.Filled.SystemUpdate,
              onClick = viewModel::installDownloadedUpdate,
              primary = true,
              tag = "settings_install_update"
            )
          } else {
            TvActionButton(
              label = "Download & Install",
              icon = Icons.Filled.Download,
              onClick = viewModel::downloadAndInstallUpdate,
              primary = true,
              tag = "settings_download_update"
            )
          }
        }

        if (uiState.updateMessage != null) {
          Text(
            text = uiState.updateMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = if (uiState.updateError) {
              MaterialTheme.colorScheme.error
            } else {
              StreamReadyEmerald
            },
            modifier = Modifier.testTag("settings_update_message")
          )
        }
      }
    }

    // 7. About
    item(key = "settings_about_card") {
      SettingsCard(title = "About", tag = "settings_about_card") {
        Text(
          text = "Cinera TV ${BuildConfig.VERSION_NAME}",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "Ships no media sources: install Stremio addons under Addons and enable " +
            "CloudStream extension providers under Sources. Licensed GPL-3.0.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun TraktHistoryRow(item: TraktHistoryItem) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("settings_trakt_history_item"),
    shape = RoundedCornerShape(10.dp),
    color = CinemaSurfaceHigh
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
      Text(
        text = item.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      val meta = listOf(item.subtitle, item.watchedAt.take(10))
        .filter { it.isNotBlank() }
        .joinToString(" • ")
      if (meta.isNotBlank()) {
        Text(
          text = meta,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
  runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
  }
}

/** Shared card shell so every settings section has the same surface and padding. */
@Composable
private fun HomeShelfToggle(
  label: String,
  selected: Boolean,
  tag: String,
  onChange: (Boolean) -> Unit
) {
  CinemaChip(
    label = label,
    selected = selected,
    onClick = { onChange(!selected) },
    tag = tag,
    compact = true
  )
}

@Composable
private fun SettingsCard(
  title: String,
  tag: String,
  content: @Composable () -> Unit
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp)
      .testTag(tag),
    shape = RoundedCornerShape(18.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      content()
    }
  }
}

/**
 * One palette choice: swatches for the accent colours on the left, name and a
 * check mark on the right. Focus is drawn as a border because this is a D-pad
 * first UI.
 */
@Composable
private fun PaletteCard(
  palette: CineraPaletteId,
  selected: Boolean,
  dark: Boolean,
  onClick: () -> Unit,
  tag: String
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val tokens = remember(palette, dark) { palette.tokens(dark) }
  val swatches = remember(tokens) { palette.preview(dark) }

  Surface(
    modifier = Modifier
      .widthIn(min = 156.dp)
      .testTag(tag)
      .clip(RoundedCornerShape(14.dp))
      .focusable(interactionSource = interactionSource)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = RoundedCornerShape(14.dp),
    color = when {
      selected -> tokens.primaryContainer
      isFocused -> CinemaSurfaceElevated
      else -> CinemaSurfaceHigh
    },
    border = BorderStroke(
      if (selected || isFocused) 2.dp else 1.dp,
      when {
        selected -> tokens.primary
        isFocused -> ProjectorAmber
        else -> CinemaOutline
      }
    )
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        swatches.forEachIndexed { index, color ->
          Box(
            modifier = Modifier
              .size(16.dp)
              .clip(CircleShape)
              .background(color)
              .testTag("${tag}_swatch_$index")
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = palette.label,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (selected) {
          Spacer(Modifier.width(5.dp))
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = "Selected palette",
            tint = tokens.primary,
            modifier = Modifier.size(15.dp)
          )
        }
      }
    }
  }
}
