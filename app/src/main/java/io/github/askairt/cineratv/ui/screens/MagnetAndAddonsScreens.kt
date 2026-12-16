@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.data.provider.ProviderEntry
import io.github.askairt.cineratv.data.provider.ProviderRepo
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.ui.viewmodel.AddonsUiState
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.components.formatBytes
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel

@Composable
fun MagnetLauncherScreen(
  viewModel: AddonsAndMagnetViewModel,
  isWideLayout: Boolean,
  onStartPlayback: (PlaybackRequest) -> Unit,
  modifier: Modifier = Modifier
) {
  val recentStreams by viewModel.recentStreams.collectAsStateWithLifecycle()
  var uriInput by rememberSaveable { mutableStateOf("") }
  var labelInput by rememberSaveable { mutableStateOf("") }
  var validationError by rememberSaveable { mutableStateOf<String?>(null) }

  val pad = if (isWideLayout) 28.dp else 16.dp

  fun launchUri(rawUri: String, rawLabel: String) {
    val clean = rawUri.trim()
    val isMagnet = clean.startsWith("magnet:?xt=urn:btih:", ignoreCase = true) ||
      clean.startsWith("magnet:", ignoreCase = true)
    val isHttp = clean.startsWith("http://", ignoreCase = true) ||
      clean.startsWith("https://", ignoreCase = true)

    if (!isMagnet && !isHttp) {
      validationError = "Enter a valid magnet:?xt=urn:btih:… URI or http(s):// direct video link."
      return
    }
    validationError = null
    val title = rawLabel.trim().ifBlank {
      if (isMagnet) extractMagnetDisplayName(clean) else clean.substringAfterLast('/').ifBlank { "Direct Stream" }
    }
    viewModel.recordDirectStream(title, clean)
    onStartPlayback(
      PlaybackRequest(
        title = title,
        subtitle = if (isMagnet) "Local BitTorrent Stream" else "Direct Network Stream",
        mediaId = "direct_${clean.hashCode()}",
        mediaType = MediaType.MOVIE,
        streamUrl = if (isHttp) clean else null,
        magnetUri = if (isMagnet) clean else null
      )
    )
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("magnet_launcher_screen"),
    contentPadding = PaddingValues(horizontal = pad, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp)
  ) {
    item(key = "magnet_header") {
      Column {
        Text(
          text = "Magnet & Direct Stream",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "Stream magnet links sequentially inside the built-in player or open direct MP4 / HLS / MKV URLs.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    item(key = "magnet_form") {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 860.dp),
        shape = RoundedCornerShape(18.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, CinemaOutline)
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          OutlinedTextField(
            value = uriInput,
            onValueChange = {
              uriInput = it
              validationError = null
            },
            label = { Text("Magnet URI or Direct Video URL") },
            placeholder = { Text("magnet:?xt=urn:btih:… or https://…/video.mp4") },
            leadingIcon = {
              Icon(Icons.Filled.Link, contentDescription = null, tint = ProjectorAmber)
            },
            singleLine = false,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { launchUri(uriInput, labelInput) }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = ProjectorAmber,
              unfocusedBorderColor = CinemaOutline,
              focusedContainerColor = CinemaSurfaceHigh,
              unfocusedContainerColor = CinemaSurfaceHigh
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("magnet_uri_input")
          )

          OutlinedTextField(
            value = labelInput,
            onValueChange = { labelInput = it },
            label = { Text("Optional Title") },
            placeholder = { Text("e.g. Blender Open Movie 1080p") },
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
              .testTag("magnet_title_input")
          )

          if (validationError != null) {
            Text(
              text = validationError!!,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error
            )
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            TvActionButton(
              label = "Play in Built-In Player",
              icon = Icons.Filled.PlayArrow,
              onClick = { launchUri(uriInput, labelInput) },
              primary = true,
              tag = "magnet_play_button"
            )
            TvActionButton(
              label = "Try Sample HD Film",
              icon = Icons.Filled.Movie,
              onClick = {
                launchUri(
                  "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                  "Sintel (Open Cinema HD)"
                )
              },
              primary = false,
              tag = "magnet_sample_button"
            )
          }
        }
      }
    }

    if (recentStreams.isNotEmpty()) {
      item(key = "recent_header") {
        Text(
          text = "Recent Direct & Magnet Streams",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
      }

      items(recentStreams, key = { it.id }) { item ->
        TvFocusableSurface(
          onClick = { launchUri(item.uri, item.label) },
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 860.dp)
            .testTag("recent_stream_${item.id}"),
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
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (item.isMagnet) TerracottaAccent.copy(alpha = 0.2f) else StreamReadyEmerald.copy(alpha = 0.2f)
            ) {
              Text(
                text = if (item.isMagnet) "MAGNET" else "HTTP",
                style = MaterialTheme.typography.labelSmall,
                color = if (item.isMagnet) TerracottaAccent else StreamReadyEmerald,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.label,
                style = MaterialTheme.typography.titleSmall,
                color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = item.uri,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            IconButton(
              onClick = { viewModel.deleteRecentStream(item.id) },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Delete recent stream",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun AddonsSettingsScreen(
  viewModel: AddonsAndMagnetViewModel,
  isWideLayout: Boolean,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
  val pad = if (isWideLayout) 28.dp else 16.dp
  val installedUrls = installedAddons.map { it.manifestUrl.trimEnd('/').lowercase() }.toSet()

  LaunchedEffect(Unit) {
    viewModel.refreshCacheSize()
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("addons_settings_screen"),
    contentPadding = PaddingValues(horizontal = pad, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp)
  ) {
    item(key = "addons_header") {
      Column {
        Text(
          text = "Addons, JSON Collections & Cache",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "Install individual manifests, browse legal open-protocol addons, or import your own JSON addon collection config.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    // 1. Install Single Manifest URL
    item(key = "addon_install_card") {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 880.dp),
        shape = RoundedCornerShape(18.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, CinemaOutline)
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text(
            text = "Install Addon by Manifest URL",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            OutlinedTextField(
              value = uiState.manifestInput,
              onValueChange = viewModel::updateManifestInput,
              placeholder = { Text("https://your-addon.example/manifest.json") },
              leadingIcon = {
                Icon(Icons.Filled.Extension, contentDescription = null, tint = ProjectorAmber)
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
              keyboardActions = KeyboardActions(onDone = { viewModel.installAddon() }),
              shape = RoundedCornerShape(12.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ProjectorAmber,
                unfocusedBorderColor = CinemaOutline,
                focusedContainerColor = CinemaSurfaceHigh,
                unfocusedContainerColor = CinemaSurfaceHigh
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("addon_manifest_input")
            )

            if (uiState.isInstalling) {
              CircularProgressIndicator(
                color = ProjectorAmber,
                modifier = Modifier.size(32.dp),
                strokeWidth = 3.dp
              )
            } else {
              TvActionButton(
                label = "Install",
                icon = Icons.Filled.Add,
                onClick = { viewModel.installAddon() },
                tag = "addon_install_button"
              )
            }
          }

          if (uiState.statusMessage != null) {
            Text(
              text = uiState.statusMessage!!,
              style = MaterialTheme.typography.bodyMedium,
              color = if (uiState.isError) MaterialTheme.colorScheme.error else StreamReadyEmerald
            )
          }
        }
      }
    }

    // 2. JSON Addon Collection Importer & Config Template
    item(key = "json_collection_card") {
      Surface(
        modifier = Modifier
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
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "JSON Addon Collection Config",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = "Import a collection of addons from a remote JSON URL (e.g. Gist / self-hosted config) or paste JSON directly. Supports Cinera template, Stremio transportUrl arrays, or plain URL lists.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          // Remote JSON Collection URL fetcher
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            OutlinedTextField(
              value = uiState.collectionUrlInput,
              onValueChange = viewModel::updateCollectionUrlInput,
              placeholder = { Text("https://example.com/my-addons-collection.json") },
              leadingIcon = {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = ProjectorAmber)
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
              keyboardActions = KeyboardActions(onDone = { viewModel.fetchCollectionFromUrl() }),
              shape = RoundedCornerShape(12.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ProjectorAmber,
                unfocusedBorderColor = CinemaOutline,
                focusedContainerColor = CinemaSurfaceHigh,
                unfocusedContainerColor = CinemaSurfaceHigh
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("collection_url_input")
            )

            if (uiState.isLoadingCollection) {
              CircularProgressIndicator(
                color = ProjectorAmber,
                modifier = Modifier.size(30.dp),
                strokeWidth = 3.dp
              )
            } else {
              TvActionButton(
                label = "Fetch URL",
                icon = Icons.Filled.CloudDownload,
                onClick = viewModel::fetchCollectionFromUrl,
                primary = false,
                tag = "collection_fetch_url_button"
              )
            }
          }

          // Raw JSON Editor / Config Template Box
          OutlinedTextField(
            value = uiState.collectionJsonInput,
            onValueChange = viewModel::updateCollectionJsonInput,
            label = { Text("JSON Config Editor") },
            placeholder = {
              Text("""{ "name": "My Collection", "addons": [ { "manifestUrl": "https://…/manifest.json" } ] }""")
            },
            minLines = 4,
            maxLines = 9,
            textStyle = MaterialTheme.typography.labelMedium,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = ProjectorAmber,
              unfocusedBorderColor = CinemaOutline,
              focusedContainerColor = CinemaSurfaceHigh,
              unfocusedContainerColor = CinemaSurfaceHigh
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("collection_json_editor")
          )

          // Wrap instead of scrolling sideways: on a phone the third button ran
          // past the card edge and looked cut off.
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            TvActionButton(
              label = "Parse JSON List",
              icon = Icons.Filled.UploadFile,
              onClick = viewModel::parsePastedJsonCollection,
              primary = true,
              tag = "collection_parse_json_button"
            )
            TvActionButton(
              label = "Load Template",
              icon = Icons.Filled.Code,
              onClick = viewModel::loadSampleJsonTemplate,
              primary = false,
              tag = "collection_load_template_button"
            )
            TvActionButton(
              label = "Export Installed",
              icon = Icons.Filled.DownloadDone,
              onClick = viewModel::exportInstalledToJsonEditor,
              primary = false,
              tag = "collection_export_button"
            )
          }
        }
      }
    }

    // 3. Imported Collection Preview (if user loaded a JSON collection)
    if (uiState.importedCollection.isNotEmpty()) {
      item(key = "imported_collection_header") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 880.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Loaded JSON Collection (${uiState.importedCollection.size})",
            style = MaterialTheme.typography.titleLarge,
            color = ProjectorAmber
          )
          TvActionButton(
            label = "Install All",
            icon = Icons.Filled.Add,
            onClick = viewModel::installAllFromImportedCollection,
            primary = true,
            tag = "collection_install_all_button"
          )
        }
      }

      items(uiState.importedCollection, key = { "imported_${it.manifestUrl}" }) { item ->
        val isInstalled = installedUrls.contains(item.manifestUrl.trimEnd('/').lowercase())
        AddonDirectoryRow(
          item = item,
          isInstalled = isInstalled,
          onInstall = { viewModel.installAddon(item.manifestUrl) }
        )
      }
    }

    // 4. Curated Safe Legal Addon Directory (Excluding Pirated Content)
    item(key = "curated_directory_header") {
      Column(modifier = Modifier.widthIn(max = 880.dp)) {
        Text(
          text = "Curated Legal Addon Directory",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Text(
          text = "Verified public-domain, legal streaming guide, metadata, and subtitle addons.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    items(uiState.curatedDirectory, key = { "curated_${it.manifestUrl}" }) { item ->
      val isInstalled = installedUrls.contains(item.manifestUrl.trimEnd('/').lowercase())
      AddonDirectoryRow(
        item = item,
        isInstalled = isInstalled,
        onInstall = { viewModel.installAddon(item.manifestUrl) }
      )
    }

    // 5. Built-in Core Providers
    item(key = "builtin_providers") {
      Column(
        modifier = Modifier.widthIn(max = 880.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "Built-In Providers",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        BuiltInProviderRow(
          name = "Cinemeta Catalog & Metadata",
          description = "Movies, TV series, cast, directors, release dates & episode guides (v3-cinemeta.strem.io).",
          badge = "CATALOG • META"
        )
        BuiltInProviderRow(
          name = "OpenSubtitles v3 Online Subtitles",
          description = "Automatic multi-language online subtitles fetched by IMDb/episode ID with zero API key required.",
          badge = "SUBTITLES"
        )
        BuiltInProviderRow(
          name = "Open Cinema (Public Domain)",
          description = "Creative Commons & Blender Open Movies with instant 1080p direct playback.",
          badge = "CATALOG • STREAM"
        )
      }
    }

    // 5b. CloudStream Extension Sources
    //
    // Split across several placeable items on purpose: a single item holding a
    // Column of ~750 rows defeats the LazyColumn and composes all of them per
    // frame, which is what made refreshing feel like a freeze.
    item(key = "extension_sources_header") {
      ExtensionSourcesHeader(
        uiState = uiState,
        onRefresh = viewModel::refreshProviders,
        onRepoInputChange = viewModel::updateRepoInput,
        onAddRepository = viewModel::addRepository,
        onRemoveRepository = viewModel::removeRepository
      )
    }

    val installedProviders = uiState.providers.filter { it.installed }
    if (installedProviders.isNotEmpty()) {
      item(key = "extension_installed_title") {
        ExtensionSectionTitle(
          "Installed (${installedProviders.count { it.enabled }} of ${installedProviders.size} enabled)"
        )
      }
      items(installedProviders, key = { "provider_installed_${it.internalName}" }) { entry ->
        ExtensionProviderRow(
          entry = entry,
          busy = uiState.providerBusyName == entry.internalName,
          onInstall = { viewModel.installProvider(entry) },
          onUninstall = { viewModel.uninstallProvider(entry) },
          onToggle = { viewModel.toggleProvider(entry, it) }
        )
      }
    }

    val query = uiState.providerQuery.trim()
    val availableProviders = uiState.providers.filterNot { it.installed }.filter {
      query.isEmpty() ||
        it.displayName.contains(query, ignoreCase = true) ||
        it.repoName.contains(query, ignoreCase = true) ||
        it.language?.contains(query, ignoreCase = true) == true
    }
    val visibleProviders = availableProviders.take(uiState.providerPageSize)

    if (uiState.providers.isNotEmpty()) {
      item(key = "extension_available_title") {
        ExtensionAvailableHeader(
          query = uiState.providerQuery,
          onQueryChange = viewModel::updateProviderQuery,
          matchedCount = availableProviders.size,
          totalCount = uiState.providers.count { !it.installed }
        )
      }
      items(visibleProviders, key = { "provider_available_${it.internalName}" }) { entry ->
        ExtensionProviderRow(
          entry = entry,
          busy = uiState.providerBusyName == entry.internalName,
          onInstall = { viewModel.installProvider(entry) },
          onUninstall = { viewModel.uninstallProvider(entry) },
          onToggle = { viewModel.toggleProvider(entry, it) }
        )
      }
      if (visibleProviders.size < availableProviders.size) {
        item(key = "extension_show_more") {
          ShowMoreProvidersRow(
            shown = visibleProviders.size,
            total = availableProviders.size,
            onShowMore = viewModel::showMoreProviders
          )
        }
      }
    }

    // 6. User-Installed Addons
    item(key = "custom_addons_title") {
      Text(
        text = "Installed Addons (${installedAddons.size})",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
    }

    if (installedAddons.isEmpty()) {
      item(key = "no_custom_addons") {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 880.dp),
          shape = RoundedCornerShape(14.dp),
          color = CinemaSurfaceHigh
        ) {
          Text(
            text = "No extra addons installed yet. Install from the Curated Directory, paste a manifest URL, or import a JSON collection above.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
          )
        }
      }
    } else {
      items(installedAddons, key = { it.id }) { addon ->
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 880.dp)
            .testTag("addon_row_${addon.id}"),
          shape = RoundedCornerShape(14.dp),
          color = CinemaSurface,
          border = BorderStroke(1.dp, CinemaOutline)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = addon.name,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                  text = "v${addon.version}",
                  style = MaterialTheme.typography.labelSmall,
                  color = ProjectorAmber
                )
              }
              if (addon.description.isNotBlank()) {
                Text(
                  text = addon.description,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Text(
                text = addon.manifestUrl,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }

            Switch(
              checked = addon.enabled,
              onCheckedChange = { viewModel.toggleAddon(addon.id, it) },
              colors = SwitchDefaults.colors(
                checkedThumbColor = CinemaObsidian,
                checkedTrackColor = ProjectorAmber
              )
            )
            IconButton(
              onClick = { viewModel.removeAddon(addon.id) },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Remove ${addon.name}",
                tint = MaterialTheme.colorScheme.error
              )
            }
          }
        }
      }
    }

    // 6b. Stream list limits (torrent-heavy addons flood the picker)
    item(key = "stream_prefs_card") {
      StreamPreferencesCard(
        uiState = uiState,
        onToggleQuality = viewModel::toggleQuality,
        onMaxPerQuality = viewModel::setMaxPerQuality,
        onSortOrder = viewModel::setStreamSortOrder
      )
    }

    // 7. Local Torrent Cache Control
    item(key = "cache_management") {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 880.dp),
        shape = RoundedCornerShape(18.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, CinemaOutline)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f)
          ) {
            Icon(
              imageVector = Icons.Filled.Storage,
              contentDescription = null,
              tint = ProjectorAmber,
              modifier = Modifier.size(30.dp)
            )
            Column {
              Text(
                text = "Local Torrent Stream Cache",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "App-private storage (zero permissions required) • Currently using ${formatBytes(uiState.cacheSizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
          Spacer(Modifier.width(12.dp))
          TvActionButton(
            label = "Clear Cache",
            icon = Icons.Filled.DeleteSweep,
            onClick = viewModel::clearTorrentCache,
            primary = false,
            tag = "clear_torrent_cache_button"
          )
        }
      }
    }
  }
}

@Composable
private fun AddonDirectoryRow(
  item: AddonDirectoryItem,
  isInstalled: Boolean,
  onInstall: () -> Unit
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp),
    shape = RoundedCornerShape(14.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, if (isInstalled) StreamReadyEmerald.copy(alpha = 0.5f) else CinemaOutline)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = ProjectorAmber.copy(alpha = 0.16f)
          ) {
            Text(
              text = item.category.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = ProjectorAmber,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
          }
        }
        if (item.description.isNotBlank()) {
          Text(
            text = item.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Text(
          text = item.manifestUrl,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      TvActionButton(
        label = if (isInstalled) "Installed" else "Install",
        icon = if (isInstalled) Icons.Filled.CheckCircle else Icons.Filled.Add,
        onClick = onInstall,
        primary = !isInstalled,
        tag = "directory_install_${item.name.lowercase().replace(" ", "_")}"
      )
    }
  }
}

@Composable
private fun BuiltInProviderRow(
  name: String,
  description: String,
  badge: String
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = CinemaSurfaceHigh,
    border = BorderStroke(1.dp, CinemaOutline.copy(alpha = 0.6f))
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = null,
        tint = StreamReadyEmerald,
        modifier = Modifier.size(24.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Box(modifier = Modifier.padding(start = 8.dp)) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = ProjectorAmber.copy(alpha = 0.18f)
        ) {
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun ExtensionSourcesHeader(
  uiState: AddonsUiState,
  onRefresh: () -> Unit,
  onRepoInputChange: (String) -> Unit,
  onAddRepository: () -> Unit,
  onRemoveRepository: (ProviderRepo) -> Unit
) {
  Surface(
    modifier = Modifier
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
          text = "CloudStream Extension Sources",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Text(
          text = "CloudStream (.cs3) extensions run beside Torrentio and the built-in catalog. " +
            if (uiState.activeProviderCount > 0) {
              "${uiState.activeProviderCount} provider(s) active; each is searched by title when you open the stream picker."
            } else {
              "Each enabled provider is searched by title when you open the stream picker."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      OutlinedTextField(
        value = uiState.repoInput,
        onValueChange = onRepoInputChange,
        placeholder = { Text("https://github.com/user/cloudstream-repo") },
        leadingIcon = {
          Icon(Icons.Filled.Link, contentDescription = null, tint = ProjectorAmber)
        },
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
          .testTag("provider_repo_input")
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        TvActionButton(
          label = "Add Repo",
          icon = Icons.Filled.Add,
          onClick = onAddRepository,
          tag = "provider_repo_add"
        )
        TvActionButton(
          label = if (uiState.isLoadingProviders) "Loading" else "Refresh",
          icon = Icons.Filled.CloudDownload,
          onClick = onRefresh,
          primary = false,
          tag = "provider_refresh"
        )
      }

      if (uiState.repositories.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(uiState.repositories, key = { it.url }) { repo ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = CinemaSurfaceHigh,
              border = BorderStroke(1.dp, CinemaOutline.copy(alpha = 0.6f))
            ) {
              Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = repo.name,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface
                )
                if (!repo.isBuiltIn) {
                  IconButton(
                    onClick = { onRemoveRepository(repo) },
                    modifier = Modifier.size(32.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Delete,
                      contentDescription = "Remove ${repo.name}",
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                } else {
                  Spacer(Modifier.width(8.dp))
                }
              }
            }
          }
        }
      }

      if (uiState.providerMessage != null) {
        Text(
          text = uiState.providerMessage,
          style = MaterialTheme.typography.bodyMedium,
          color = if (uiState.providerError) MaterialTheme.colorScheme.error else StreamReadyEmerald
        )
      }

      if (uiState.isLoadingProviders) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          CircularProgressIndicator(
            color = ProjectorAmber,
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.dp
          )
          Text(
            text = "Contacting provider repositories...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      if (!uiState.isLoadingProviders && uiState.providers.isEmpty() && uiState.providerMessage == null) {
        Text(
          text = "No extension providers loaded yet. Tap Refresh to read the configured repositories.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun ExtensionSectionTitle(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp)
  )
}

/**
 * Search + count for the available list. The catalogue runs to several hundred
 * entries, so filtering is faster than scrolling, and a page counter keeps the
 * "Show more" affordance honest.
 */
@Composable
private fun ExtensionAvailableHeader(
  query: String,
  onQueryChange: (String) -> Unit,
  matchedCount: Int,
  totalCount: Int
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Text(
      text = if (query.isBlank()) "Available ($totalCount)" else "Available ($matchedCount of $totalCount)",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground
    )
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      placeholder = { Text("Filter providers by name, repo or language") },
      leadingIcon = {
        Icon(Icons.Filled.Search, contentDescription = null, tint = ProjectorAmber)
      },
      trailingIcon = {
        if (query.isNotEmpty()) {
          IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(40.dp)) {
            Icon(
              imageVector = Icons.Filled.Clear,
              contentDescription = "Clear filter",
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      },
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
        .testTag("provider_filter_input")
    )
  }
}

@Composable
private fun ShowMoreProvidersRow(
  shown: Int,
  total: Int,
  onShowMore: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    TvActionButton(
      label = "Show more (${total - shown} left)",
      icon = Icons.Filled.ExpandMore,
      onClick = onShowMore,
      primary = false,
      tag = "provider_show_more"
    )
    Text(
      text = "Showing $shown of $total. Install only the providers you want: each enabled one is queried every time you open the stream picker.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun ExtensionProviderRow(
  entry: ProviderEntry,
  busy: Boolean,
  onInstall: () -> Unit,
  onUninstall: () -> Unit,
  onToggle: (Boolean) -> Unit
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = CinemaSurfaceHigh,
    border = BorderStroke(1.dp, CinemaOutline.copy(alpha = 0.6f))
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Icon(
        imageVector = if (entry.installed) Icons.Filled.CheckCircle else Icons.Filled.Extension,
        contentDescription = null,
        tint = if (entry.installed) StreamReadyEmerald else ProjectorAmber,
        modifier = Modifier.size(24.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = entry.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
          )
          if (entry.updateAvailable) {
            Surface(shape = RoundedCornerShape(6.dp), color = ProjectorAmber.copy(alpha = 0.2f)) {
              Text(
                text = "UPDATE",
                style = MaterialTheme.typography.labelSmall,
                color = ProjectorAmber,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
        }
        Text(
          text = buildString {
            append(entry.repoName)
            entry.language?.takeIf { it.isNotBlank() }?.let { append(" • ").append(it.uppercase()) }
            if (entry.installed) append(" • v").append(entry.installedVersion ?: 0)
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      if (busy) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          modifier = Modifier.size(24.dp),
          strokeWidth = 2.dp
        )
      } else {
        if (entry.installed) {
          Switch(
            checked = entry.enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
              checkedThumbColor = CinemaObsidian,
              checkedTrackColor = ProjectorAmber
            )
          )
          IconButton(onClick = onUninstall, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Filled.Delete,
              contentDescription = "Remove ${entry.displayName}",
              tint = MaterialTheme.colorScheme.error
            )
          }
        } else {
          TvActionButton(
            label = "Install",
            icon = Icons.Filled.Add,
            onClick = onInstall,
            tag = "provider_install_${entry.internalName}"
          )
        }
      }
    }
  }
}

private fun extractMagnetDisplayName(magnet: String): String {
  val dnParam = magnet.substringAfter("dn=", "").substringBefore("&")
  return if (dnParam.isNotBlank()) {
    try {
      java.net.URLDecoder.decode(dnParam, "UTF-8")
    } catch (_: Throwable) {
      dnParam
    }
  } else {
    "Magnet Stream"
  }
}

/**
 * Limits that apply to every stream search, torrent addons in particular.
 * A single addon can return 250 releases for one film, and the picker becomes
 * a scroll wall; these settings trim the result set before it is rendered.
 */
@Composable
private fun StreamPreferencesCard(
  uiState: AddonsUiState,
  onToggleQuality: (String, Boolean) -> Unit,
  onMaxPerQuality: (Int) -> Unit,
  onSortOrder: (StreamSortOrder) -> Unit
) {
  // An empty set means "nothing restricted": show every chip as enabled so the
  // user is not confronted with six greyed-out toggles on first visit.
  val enabledQualities = uiState.allowedQualities.ifEmpty { StreamPrefs.ALL_QUALITIES.toSet() }

  Surface(
    modifier = Modifier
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
          text = "Stream List Limits",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground
        )
        Text(
          text = "Applies to every stream search, torrent addons especially. Trimming happens while sources are collected, so a 250-link addon never builds a 250-row list.",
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
        text = "Max links per quality: " +
          if (uiState.maxPerQuality == 0) "unlimited" else "${uiState.maxPerQuality}",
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
            selected = uiState.maxPerQuality == value,
            onClick = { onMaxPerQuality(value) },
            tag = "stream_max_$value",
            compact = true
          )
        }
      }
      Text(
        text = "Keeps the most-seeded link of each quality and drops the rest. Guide links (Netflix, Prime Video…) and direct files are never capped.",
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
            selected = uiState.streamSortOrder == order,
            onClick = { onSortOrder(order) },
            tag = "stream_sort_${order.name}",
            compact = true
          )
        }
      }
    }
  }
}
