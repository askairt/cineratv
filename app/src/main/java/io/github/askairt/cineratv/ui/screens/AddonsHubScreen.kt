@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.provider.ProviderEntry
import io.github.askairt.cineratv.data.provider.ProviderHealth
import io.github.askairt.cineratv.model.ProviderOutcome
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.formatBytes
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
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel
import io.github.askairt.cineratv.ui.viewmodel.AddonsUiState

private enum class AddonsTab(val label: String, val tag: String) {
  SOURCES("Sources", "addons_tab_sources"),
  ADDONS("Add-ons", "addons_tab_addons"),
  IMPORT("Import", "addons_tab_import"),
  ADVANCED("Advanced", "addons_tab_advanced")
}

/**
 * Add-ons are grouped by what the user is trying to do instead of being one
 * continuous wall of cards: sources for streaming extensions, add-ons for
 * Stremio manifests, import for pasted/collection configs, and advanced for
 * limits and caches.
 */
@Composable
fun AddonsSettingsScreen(
  viewModel: AddonsAndMagnetViewModel,
  isWideLayout: Boolean,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
  val providerHealth by viewModel.providerHealth.collectAsStateWithLifecycle()
  val pad = if (isWideLayout) 28.dp else 16.dp
  val installedUrls = installedAddons.map { it.manifestUrl.trimEnd('/').lowercase() }.toSet()
  var selectedTabName by rememberSaveable { mutableStateOf(AddonsTab.SOURCES.name) }
  val selectedTab = AddonsTab.entries.firstOrNull { it.name == selectedTabName } ?: AddonsTab.SOURCES
  var showQuickInstall by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.refreshCacheSize()
  }
  LaunchedEffect(selectedTab) {
    if (selectedTab == AddonsTab.SOURCES &&
      uiState.providers.isEmpty() &&
      !uiState.isLoadingProviders
    ) {
      viewModel.refreshProviders()
    }
    if (selectedTab == AddonsTab.ADDONS &&
      uiState.onlineCatalogItems.isEmpty() &&
      !uiState.isLoadingOnlineCatalog
    ) {
      viewModel.loadOnlineAddonCatalog()
    }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("addons_settings_screen"),
    contentPadding = PaddingValues(horizontal = pad, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp)
  ) {
    item(key = "addons_header") {
      Column(modifier = Modifier.widthIn(max = 900.dp)) {
        Text(
          text = "Add-ons & Sources",
          style = MaterialTheme.typography.headlineLarge,
          fontFamily = OutfitFontFamily,
          color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "Install streaming extensions, manage Stremio add-ons, and tune how sources are resolved.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    item(key = "addons_telemetry") {
      AddonsTelemetryStrip(
        installedAddons = installedAddons,
        activeProviderCount = uiState.activeProviderCount,
        onInstall = { showQuickInstall = true }
      )
    }

    item(key = "addons_tabs") {
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
      ) {
        items(AddonsTab.entries, key = { it.name }) { tab ->
          CinemaChip(
            label = tab.label,
            selected = selectedTab == tab,
            onClick = { selectedTabName = tab.name },
            tag = tab.tag,
            compact = true
          )
        }
      }
    }

    when (selectedTab) {
      AddonsTab.SOURCES -> sourcesTab(uiState, viewModel, providerHealth)
      AddonsTab.ADDONS -> addonsTab(uiState, viewModel, installedAddons, installedUrls)
      AddonsTab.IMPORT -> importTab(uiState, viewModel, installedUrls)
      AddonsTab.ADVANCED -> advancedTab(uiState, viewModel)
    }
  }

  if (showQuickInstall) {
    QuickInstallDialog(
      viewModel = viewModel,
      uiState = uiState,
      onDismiss = { showQuickInstall = false }
    )
  }
}

@Composable
private fun AddonsTelemetryStrip(
  installedAddons: List<InstalledAddonEntity>,
  activeProviderCount: Int,
  onInstall: () -> Unit
) {
  val enabledAddons = installedAddons.count { it.enabled }
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 900.dp)
      .testTag("addons_telemetry"),
    shape = RoundedCornerShape(12.dp),
    color = CinemaSurfaceHigh,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
      TelemetryStat(
        value = "$enabledAddons/${installedAddons.size}",
        label = "STREMIO",
        ok = enabledAddons > 0,
        tag = "addons_telemetry_stremio"
      )
      TelemetryStat(
        value = "$activeProviderCount",
        label = "CS3 PLUGINS",
        ok = activeProviderCount > 0,
        tag = "addons_telemetry_cs3"
      )
      Spacer(Modifier.weight(1f))
      TvActionButton(
        label = "+ Install",
        icon = Icons.Filled.Add,
        onClick = onInstall,
        tag = "addons_quick_install"
      )
    }
  }
}

@Composable
private fun TelemetryStat(
  value: String,
  label: String,
  ok: Boolean,
  tag: String
) {
  Row(
    modifier = Modifier.testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    Box(
      modifier = Modifier
        .size(7.dp)
        .background(if (ok) StreamReadyEmerald else AlertCrimson, RoundedCornerShape(999.dp))
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      fontFamily = JetBrainsMonoFontFamily,
      color = MaterialTheme.colorScheme.onSurface
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

private enum class QuickInstallMode(val label: String) {
  STREMIO("Stremio"),
  CS3("CS3 Repo"),
  MAGNET("Magnet")
}

@Composable
private fun QuickInstallDialog(
  viewModel: AddonsAndMagnetViewModel,
  uiState: AddonsUiState,
  onDismiss: () -> Unit
) {
  var modeName by rememberSaveable { mutableStateOf(QuickInstallMode.STREMIO.name) }
  val mode = QuickInstallMode.entries.firstOrNull { it.name == modeName } ?: QuickInstallMode.STREMIO
  var magnetInput by remember { mutableStateOf("") }
  val busy = uiState.isInstalling || uiState.isLoadingProviders

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = CinemaSurface,
    title = {
      Text(
        text = "Install",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          QuickInstallMode.entries.forEach { item ->
            CinemaChip(
              label = item.label,
              selected = mode == item,
              onClick = { modeName = item.name },
              tag = "quick_install_mode_${item.name.lowercase()}",
              compact = true,
              dense = true
            )
          }
        }
        Text(
          text = when (mode) {
            QuickInstallMode.STREMIO -> "Paste a Stremio-compatible add-on manifest URL."
            QuickInstallMode.CS3 -> "Add a CloudStream extension repository URL."
            QuickInstallMode.MAGNET -> "Save a magnet link for one-tap playback from Library."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when (mode) {
          QuickInstallMode.STREMIO -> OutlinedTextField(
            value = uiState.manifestInput,
            onValueChange = viewModel::updateManifestInput,
            placeholder = { Text("https://addon.example/manifest.json") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = addonFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("quick_install_input")
          )
          QuickInstallMode.CS3 -> OutlinedTextField(
            value = uiState.repoInput,
            onValueChange = viewModel::updateRepoInput,
            placeholder = { Text("https://repo.example/provider.json") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = addonFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("quick_install_input")
          )
          QuickInstallMode.MAGNET -> OutlinedTextField(
            value = magnetInput,
            onValueChange = { magnetInput = it },
            placeholder = { Text("magnet:?xt=urn:btih:…") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = addonFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("quick_install_input")
          )
        }
        if (busy) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(
              color = ProjectorAmber,
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp
            )
            Text(
              text = "Working…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        StatusLine(
          uiState.statusMessage ?: uiState.providerMessage,
          uiState.isError || uiState.providerError
        )
      }
    },
    confirmButton = {
      TvActionButton(
        label = when (mode) {
          QuickInstallMode.STREMIO -> "Install Add-on"
          QuickInstallMode.CS3 -> "Add Repository"
          QuickInstallMode.MAGNET -> "Save Magnet"
        },
        icon = Icons.Filled.Add,
        onClick = {
          when (mode) {
            QuickInstallMode.STREMIO -> viewModel.installAddon()
            QuickInstallMode.CS3 -> viewModel.addRepository()
            QuickInstallMode.MAGNET -> {
              val uri = magnetInput.trim()
              if (uri.startsWith("magnet:", ignoreCase = true)) {
                viewModel.recordDirectStream("Magnet Link", uri)
                onDismiss()
              }
            }
          }
        },
        tag = "quick_install_confirm"
      )
    },
    dismissButton = {
      TvActionButton(
        label = "Cancel",
        onClick = onDismiss,
        primary = false,
        tag = "quick_install_cancel"
      )
    }
  )
}

private fun androidx.compose.foundation.lazy.LazyListScope.sourcesTab(
  uiState: AddonsUiState,
  viewModel: AddonsAndMagnetViewModel,
  providerHealth: Map<String, ProviderHealth>
) {
  val installedProviders = uiState.providers.filter { it.installed }
  if (installedProviders.isNotEmpty()) {
    item(key = "provider_health_panel") {
      ProviderHealthPanel(
        providers = installedProviders,
        health = providerHealth,
        testingName = uiState.providerTestingName,
        onTest = viewModel::testProvider
      )
    }
  }

  item(key = "extension_sources_header") {
    ExtensionSourcesHeader(
      uiState = uiState,
      onRefresh = viewModel::refreshProviders,
      onRepoInputChange = viewModel::updateRepoInput,
      onAddRepository = viewModel::addRepository,
      onRemoveRepository = viewModel::removeRepository
    )
  }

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

}

/**
 * Per-provider health from real searches. Each row shows when that plugin last
 * answered, its average response time, how many links it returned and the last
 * failure reason. The Test button runs an actual provider search for "Home".
 */
@Composable
private fun ProviderHealthPanel(
  providers: List<ProviderEntry>,
  health: Map<String, ProviderHealth>,
  testingName: String?,
  onTest: (String) -> Unit
) {
  HubPanel(tag = "provider_health_panel") {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = "Source Health",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      Text(
        text = "Real search results from your installed plugins. Use Test to verify a source quickly.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    providers.forEach { entry ->
      val item = health[entry.displayName]
      val outcome = item?.lastOutcome
      val outcomeColor = when (outcome) {
        ProviderOutcome.SUCCESS -> StreamReadyEmerald
        ProviderOutcome.NO_SEARCH_RESULTS, ProviderOutcome.NO_MATCH -> ProjectorAmber
        ProviderOutcome.LOAD_FAILED, ProviderOutcome.NO_LINKS, ProviderOutcome.TIMEOUT,
        ProviderOutcome.ERROR -> AlertCrimson
        null -> MaterialTheme.colorScheme.onSurfaceVariant
      }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("provider_health_${entry.internalName}"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = entry.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          Text(
            text = outcome?.label ?: "Never tested",
            style = MaterialTheme.typography.labelSmall,
            color = outcomeColor
          )
          if (testingName == entry.displayName) {
            CircularProgressIndicator(
              color = ProjectorAmber,
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp
            )
          } else {
            TvActionButton(
              label = "Test",
              icon = Icons.Filled.Refresh,
              onClick = { onTest(entry.displayName) },
              primary = false,
              tag = "provider_health_test_${entry.internalName}"
            )
          }
        }
        if (item != null) {
          Text(
            text = buildString {
              append("Last query: ${formatHealthTime(item.lastQueryAtMs)}")
              if (item.lastDurationMs > 0L) append(" · ${item.lastDurationMs} ms")
              if (item.averageDurationMs > 0L) append(" · avg ${item.averageDurationMs} ms")
              if (item.queryCount > 0) append(" · ${item.successCount}/${item.queryCount} ok")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          if (item.lastMatchedTitle != null || item.lastResultCount > 0) {
            Text(
              text = buildString {
                item.lastMatchedTitle?.takeIf { it.isNotBlank() }?.let { append("Matched: $it") }
                item.lastMatchedYear?.let { year ->
                  if (isNotEmpty()) append(" ")
                  append("($year)")
                }
                if (item.lastResultCount > 0) {
                  if (isNotEmpty()) append(" · ")
                  append("${item.lastResultCount} link(s)")
                }
              },
              style = MaterialTheme.typography.labelSmall,
              color = StreamReadyEmerald
            )
          }
          if (item.lastMessage.isNotBlank()) {
            Text(
              text = item.lastMessage,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          if (item.lastSuccessAtMs > 0L) {
            Text(
              text = "Last success: ${formatHealthTime(item.lastSuccessAtMs)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        } else {
          Text(
            text = "No search recorded yet. Tap Test to run one.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }
  }
}

private fun formatHealthTime(ms: Long): String {
  if (ms <= 0L) return "never"
  return java.text.DateFormat
    .getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
    .format(java.util.Date(ms))
}

private fun androidx.compose.foundation.lazy.LazyListScope.addonsTab(
  uiState: AddonsUiState,
  viewModel: AddonsAndMagnetViewModel,
  installedAddons: List<InstalledAddonEntity>,
  installedUrls: Set<String>
) {
  item(key = "addons_installed_title") {
    SectionHeading(
      title = "Installed Add-ons",
      subtitle = "Stremio-compatible manifests used for streams, subtitles and watch links."
    )
  }
  val installed = installedAddons
  if (installed.isEmpty()) {
    item(key = "no_custom_addons") {
      EmptyPanel("No add-ons installed yet. Browse the curated directory below or import one.")
    }
  } else {
    items(installed, key = { it.id }) { addon ->
      InstalledAddonRow(addon, viewModel)
    }
  }

  item(key = "curated_directory_header") {
    SectionHeading(
      title = "Curated Directory",
      subtitle = "Verified legal metadata, public-domain, guide and subtitle add-ons."
    )
  }
  items(uiState.curatedDirectory, key = { "curated_${it.manifestUrl}" }) { item ->
    AddonDirectoryRow(
      item = item,
      isInstalled = installedUrls.contains(item.manifestUrl.trimEnd('/').lowercase()),
      onInstall = { viewModel.installAddon(item.manifestUrl) }
    )
  }

  val onlineQuery = uiState.onlineCatalogQuery.trim()
  val onlineCategories = buildList {
    add("All")
    addAll(uiState.onlineCatalogItems.map { it.category }.distinct().sorted())
  }
  val onlineTypes = buildList {
    add("All")
    addAll(uiState.onlineCatalogItems.flatMap { it.types }.map { it.lowercase() }.distinct().sorted())
  }
  val filteredOnline = uiState.onlineCatalogItems.filter { item ->
    (uiState.onlineCatalogCategory == "All" || item.category == uiState.onlineCatalogCategory) &&
      (uiState.onlineCatalogType == "All" ||
        item.types.any { it.equals(uiState.onlineCatalogType, ignoreCase = true) }) &&
      (onlineQuery.isEmpty() ||
        item.name.contains(onlineQuery, ignoreCase = true) ||
        item.description.contains(onlineQuery, ignoreCase = true) ||
        item.manifestUrl.contains(onlineQuery, ignoreCase = true))
  }
  val visibleOnline = filteredOnline.take(uiState.onlineCatalogPageSize)

  item(key = "online_catalog_header") {
    SectionHeading(
      title = "Online Add-on Library",
      subtitle = "Community catalogue from stremio-addons.net (${uiState.onlineCatalogItems.size} add-ons). Install any manifest directly."
    )
  }
  item(key = "online_catalog_controls") {
    OnlineCatalogControls(
      uiState = uiState,
      categories = onlineCategories,
      types = onlineTypes,
      totalCount = uiState.onlineCatalogItems.size,
      matchedCount = filteredOnline.size,
      onLoad = { viewModel.loadOnlineAddonCatalog(force = true) },
      onQueryChange = viewModel::updateOnlineCatalogQuery,
      onCategorySelected = viewModel::setOnlineCatalogCategory,
      onTypeSelected = viewModel::setOnlineCatalogType
    )
  }
  if (uiState.isLoadingOnlineCatalog && uiState.onlineCatalogItems.isEmpty()) {
    item(key = "online_catalog_loading") {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 900.dp)
          .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          modifier = Modifier.size(22.dp),
          strokeWidth = 2.dp
        )
        Text(
          text = "Loading stremio-addons.net catalog...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
  if (uiState.onlineCatalogMessage != null) {
    item(key = "online_catalog_status") {
      StatusLine(uiState.onlineCatalogMessage, uiState.onlineCatalogError)
    }
  }
  if (uiState.onlineCatalogItems.isNotEmpty() && visibleOnline.isEmpty()) {
    item(key = "online_catalog_empty") {
      EmptyPanel("No add-ons match the current filter.")
    }
  }
  items(visibleOnline, key = { "online_${it.manifestUrl}" }) { item ->
    AddonDirectoryRow(
      item = item,
      isInstalled = installedUrls.contains(item.manifestUrl.trimEnd('/').lowercase()),
      onInstall = { viewModel.installAddon(item.manifestUrl) }
    )
  }
  if (visibleOnline.size < filteredOnline.size) {
    item(key = "online_catalog_show_more") {
      TvActionButton(
        label = "Show more (${filteredOnline.size - visibleOnline.size} left)",
        icon = Icons.Filled.ExpandMore,
        onClick = viewModel::showMoreOnlineCatalog,
        primary = false,
        tag = "online_catalog_show_more"
      )
    }
  }
}

@Composable
internal fun OnlineCatalogControls(
  uiState: AddonsUiState,
  categories: List<String>,
  types: List<String>,
  totalCount: Int,
  matchedCount: Int,
  onLoad: () -> Unit,
  onQueryChange: (String) -> Unit,
  onCategorySelected: (String) -> Unit,
  onTypeSelected: (String) -> Unit
) {
  HubPanel(tag = "online_catalog_controls") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      OutlinedTextField(
        value = uiState.onlineCatalogQuery,
        onValueChange = onQueryChange,
        placeholder = { Text("Search stremio-addons.net library") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ProjectorAmber) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = addonFieldColors(),
        modifier = Modifier
          .weight(1f)
          .testTag("online_catalog_search")
      )
      if (uiState.isLoadingOnlineCatalog) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          modifier = Modifier.size(28.dp),
          strokeWidth = 3.dp
        )
      } else {
        TvActionButton(
          label = if (uiState.onlineCatalogItems.isEmpty()) "Load Catalog" else "Refresh Catalog",
          icon = Icons.Filled.CloudDownload,
          onClick = onLoad,
          tag = "online_catalog_load"
        )
      }
    }
    if (totalCount > 0) {
      Text(
        text = if (uiState.onlineCatalogQuery.isBlank() && uiState.onlineCatalogCategory == "All") {
          "$totalCount add-ons available"
        } else {
          "$matchedCount of $totalCount add-ons match"
        },
        style = MaterialTheme.typography.labelSmall,
        fontFamily = JetBrainsMonoFontFamily,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    if (totalCount > 0) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(categories, key = { "online_cat_$it" }) { category ->
          CinemaChip(
            label = category,
            selected = uiState.onlineCatalogCategory == category,
            onClick = { onCategorySelected(category) },
            tag = "online_catalog_category_${category.lowercase()}",
            compact = true
          )
        }
      }
      if (types.size > 1) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.testTag("online_catalog_type_row")
        ) {
          items(types, key = { "online_type_$it" }) { type ->
            CinemaChip(
              label = if (type == "All") "All types" else type.replaceFirstChar { it.uppercase() },
              selected = uiState.onlineCatalogType == type,
              onClick = { onTypeSelected(type) },
              tag = "online_catalog_type_${type.lowercase()}",
              compact = true
            )
          }
        }
      }
    }
  }
}

private fun androidx.compose.foundation.lazy.LazyListScope.importTab(
  uiState: AddonsUiState,
  viewModel: AddonsAndMagnetViewModel,
  installedUrls: Set<String>
) {
  item(key = "addon_install_card") {
    HubPanel(tag = "addon_install_card") {
      Text(
        text = "Install Add-on by Manifest URL",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      Text(
        text = "Paste a Stremio-compatible manifest URL.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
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
          colors = addonFieldColors(),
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
      StatusLine(uiState.statusMessage, uiState.isError)
    }
  }

  item(key = "json_collection_card") {
    HubPanel(tag = "json_collection_card") {
      Text(
        text = "Import Add-on Collection",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      Text(
        text = "Fetch a remote collection JSON, or paste one directly. " +
          "Cinera templates, Stremio transportUrl arrays and plain URL lists are accepted.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        OutlinedTextField(
          value = uiState.collectionUrlInput,
          onValueChange = viewModel::updateCollectionUrlInput,
          placeholder = { Text("https://example.com/addons.json") },
          leadingIcon = {
            Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = ProjectorAmber)
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { viewModel.fetchCollectionFromUrl() }),
          shape = RoundedCornerShape(12.dp),
          colors = addonFieldColors(),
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
        colors = addonFieldColors(),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("collection_json_editor")
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        TvActionButton(
          label = "Parse JSON List",
          icon = Icons.Filled.UploadFile,
          onClick = viewModel::parsePastedJsonCollection,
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

  if (uiState.importedCollection.isNotEmpty()) {
    item(key = "imported_collection_header") {
      Row(
        modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Loaded Collection",
            style = MaterialTheme.typography.titleLarge,
            color = ProjectorAmber
          )
          Text(
            text = "${uiState.importedCollection.size} add-on(s) ready to install",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        TvActionButton(
          label = "Install All",
          icon = Icons.Filled.Add,
          onClick = viewModel::installAllFromImportedCollection,
          tag = "collection_install_all_button"
        )
      }
    }
    items(uiState.importedCollection, key = { "imported_${it.manifestUrl}" }) { item ->
      AddonDirectoryRow(
        item = item,
        isInstalled = installedUrls.contains(item.manifestUrl.trimEnd('/').lowercase()),
        onInstall = { viewModel.installAddon(item.manifestUrl) }
      )
    }
  }
}

private fun androidx.compose.foundation.lazy.LazyListScope.advancedTab(
  uiState: AddonsUiState,
  viewModel: AddonsAndMagnetViewModel
) {
  item(key = "stream_prefs_card") {
    StreamPreferencesCard(
      allowedQualities = uiState.allowedQualities,
      maxPerQuality = uiState.maxPerQuality,
      sortOrder = uiState.streamSortOrder,
      onToggleQuality = viewModel::toggleQuality,
      onMaxPerQuality = viewModel::setMaxPerQuality,
      onSortOrder = viewModel::setStreamSortOrder
    )
  }

  item(key = "builtin_providers") {
    HubPanel {
      Text(
        text = "Built-In Providers",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground
      )
      BuiltInProviderRow(
        name = "Cinemeta Catalog & Metadata",
        description = "Movies, TV series, cast, release dates & episode guides (v3-cinemeta.strem.io).",
        badge = "CATALOG • META"
      )
      BuiltInProviderRow(
        name = "OpenSubtitles v3",
        description = "Multi-language online subtitles by IMDb/episode ID, no API key required.",
        badge = "SUBTITLES"
      )
      BuiltInProviderRow(
        name = "Open Cinema",
        description = "Public-domain and Creative Commons films with direct playback.",
        badge = "CATALOG • STREAM"
      )
    }
  }

  item(key = "cache_management") {
    HubPanel(tag = "cache_management") {
      Row(
        modifier = Modifier.fillMaxWidth(),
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
              text = "Torrent Stream Cache",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "App-private storage • ${formatBytes(uiState.cacheSizeBytes)} used",
              style = MaterialTheme.typography.bodySmall,
              fontFamily = JetBrainsMonoFontFamily,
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

@Composable
private fun HubPanel(
  tag: String? = null,
  content: @Composable () -> Unit
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 900.dp)
      .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    shape = RoundedCornerShape(18.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) { content() }
  }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
  Column(
    modifier = Modifier.widthIn(max = 900.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun EmptyPanel(text: String) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 900.dp),
    shape = RoundedCornerShape(14.dp),
    color = CinemaSurfaceHigh
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(16.dp)
    )
  }
}

@Composable
private fun StatusLine(message: String?, isError: Boolean) {
  if (message != null) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = if (isError) MaterialTheme.colorScheme.error else StreamReadyEmerald
    )
  }
}

@Composable
private fun addonFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedBorderColor = ProjectorAmber,
  unfocusedBorderColor = CinemaOutline,
  focusedContainerColor = CinemaSurfaceHigh,
  unfocusedContainerColor = CinemaSurfaceHigh
)

@Composable
private fun InstalledAddonRow(
  addon: InstalledAddonEntity,
  viewModel: AddonsAndMagnetViewModel
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 900.dp)
      .testTag("addon_row_${addon.id}"),
    shape = RoundedCornerShape(12.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Box(
        modifier = Modifier
          .size(8.dp)
          .background(
            if (addon.enabled) StreamReadyEmerald else AlertCrimson,
            RoundedCornerShape(999.dp)
          )
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = addon.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Text(
          text = "v${addon.version} · ${addon.manifestUrl}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMonoFontFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (addon.description.isNotBlank()) {
          Text(
            text = addon.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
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
        onClick = { viewModel.installAddon(addon.manifestUrl) },
        modifier = Modifier.size(40.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Refresh,
          contentDescription = "Refresh ${addon.name}",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp)
        )
      }
      IconButton(
        onClick = { viewModel.removeAddon(addon.id) },
        modifier = Modifier.size(40.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Delete,
          contentDescription = "Remove ${addon.name}",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}
