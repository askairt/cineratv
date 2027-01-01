@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.BuildConfig
import io.github.askairt.cineratv.cast.CastUiState
import io.github.askairt.cineratv.data.backup.BackupImportPreview
import io.github.askairt.cineratv.data.backup.defaultBackupFileName
import io.github.askairt.cineratv.data.diagnostics.IssueReportBuilder
import io.github.askairt.cineratv.data.diagnostics.IssueReporter
import io.github.askairt.cineratv.data.provider.LinkCache
import io.github.askairt.cineratv.data.settings.HeroMode
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.settings.HomeSettings
import io.github.askairt.cineratv.data.settings.AudioLanguageOption
import io.github.askairt.cineratv.data.settings.PlayerLanguageSettings
import io.github.askairt.cineratv.data.settings.PlayerPrefs
import io.github.askairt.cineratv.data.settings.SimklPrefs
import io.github.askairt.cineratv.data.settings.SubtitleLanguageOption
import io.github.askairt.cineratv.data.settings.ThemeMode
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.data.settings.XRayDisplayMode
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.IssueReportDialog
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.editorialDoubleRing
import io.github.askairt.cineratv.ui.components.formatBytes
import io.github.askairt.cineratv.ui.player.SubtitleBackgroundOption
import io.github.askairt.cineratv.ui.player.SubtitleColorOption
import io.github.askairt.cineratv.ui.player.SubtitleSizeOption
import io.github.askairt.cineratv.ui.player.SubtitleStyle
import io.github.askairt.cineratv.ui.player.smoothmotion.ColorLookPreset
import io.github.askairt.cineratv.ui.player.smoothmotion.ComputeBackend
import io.github.askairt.cineratv.ui.player.smoothmotion.SvpProfile
import io.github.askairt.cineratv.ui.player.smoothmotion.TargetFpsMode
import io.github.askairt.cineratv.ui.player.smoothmotion.UpscalerMode
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.CineraPaletteId
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.OutfitFontFamily
import io.github.askairt.cineratv.ui.theme.PlusJakartaFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel
import io.github.askairt.cineratv.ui.viewmodel.AddonsUiState
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel

private enum class SettingsCategory(val label: String, val tag: String) {
  KIDS_MODE("Kids Mode", "settings_category_kids"),
  APPEARANCE_HOME("Appearance & Home", "settings_category_appearance"),
  STREAMLENS("StreamLens & Filters", "settings_category_streamlens"),
  PLAYER_SUBTITLES("Player & Subtitles", "settings_category_player"),
  CAST("Cast & Receivers", "settings_category_cast"),
  STORAGE_UPDATES("Storage & Updates", "settings_category_storage")
}

/**
 * Editorial settings shell: 2-pane master-detail on TV (240dp category rail)
 * and a horizontal category pill strip on phones. Every control here is state
 * the app already owns; a change persists immediately.
 */
@Composable
fun AppSettingsScreen(
  viewModel: AddonsAndMagnetViewModel,
  castViewModel: CastViewModel,
  isWideLayout: Boolean,
  onOpenMagnetLauncher: () -> Unit,
  onOpenCastControls: () -> Unit,
  onRunSetupWizard: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val castState by castViewModel.uiState.collectAsStateWithLifecycle()
  val homeSettings by HomePrefs.settings.collectAsStateWithLifecycle()
  val playerSettings by PlayerPrefs.settings.collectAsStateWithLifecycle()
  var showCastDialog by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val dark = ThemePrefs.isDark(context)

  val prefs = remember(context) {
    context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)
  }
  var subtitleStyle by remember { mutableStateOf(SubtitleStyle.load(prefs)) }

  var selectedName by rememberSaveable { mutableStateOf(SettingsCategory.APPEARANCE_HOME.name) }
  val selected = SettingsCategory.entries.firstOrNull { it.name == selectedName }
    ?: SettingsCategory.APPEARANCE_HOME

  // SAF document pickers: CreateDocument writes the export, OpenDocument reads
  // an import. Both return null when the user backs out of the system picker.
  val exportBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri == null) {
      viewModel.onBackupExportCancelled()
    } else {
      viewModel.exportBackup(uri)
    }
  }
  val importBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri == null) {
      viewModel.onBackupImportCancelled()
    } else {
      viewModel.prepareBackupImport(uri)
    }
  }

  // A restore rewrites cinera_prefs and the cast receiver file directly; reload
  // the Settings preview from disk and refresh the Cast state once it succeeds.
  LaunchedEffect(uiState.backupRestoreRevision) {
    if (uiState.backupRestoreRevision > 0) {
      subtitleStyle = SubtitleStyle.load(prefs)
      castViewModel.refreshReceivers()
    }
  }

  LaunchedEffect(Unit) {
    viewModel.refreshLinkCacheStats()
    viewModel.refreshCacheSize()
    viewModel.checkForUpdatesIfNeeded()
  }

  val content: @Composable (Modifier, Dp) -> Unit = { paneModifier, horizontalPad ->
    SettingsContentPane(
      category = selected,
      dark = dark,
      homeSettings = homeSettings,
      playerSettings = playerSettings,
      uiState = uiState,
      castState = castState,
      viewModel = viewModel,
      subtitleStyle = subtitleStyle,
      onSubtitleStyleChange = { next ->
        subtitleStyle = next
        next.save(prefs)
      },
      onOpenMagnetLauncher = onOpenMagnetLauncher,
      onOpenCastControls = onOpenCastControls,
      onOpenCastDialog = { showCastDialog = true },
      onRunSetupWizard = onRunSetupWizard,
      onExportBackup = { exportBackupLauncher.launch(defaultBackupFileName()) },
      onImportBackup = {
        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
      },
      horizontalPadding = horizontalPad,
      modifier = paneModifier
    )
  }

  Box(modifier = modifier.fillMaxSize()) {
    if (isWideLayout) {
      Row(modifier = Modifier.fillMaxSize()) {
        Column(
          modifier = Modifier
            .width(240.dp)
            .fillMaxHeight()
            .background(CinemaSurface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Text(
            text = "SETTINGS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
          )
          SettingsCategory.entries.forEach { category ->
            SettingsRailItem(
              category = category,
              selected = selected == category,
              onClick = { selectedName = category.name }
            )
          }
        }
        Box(
          modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(AlabasterText.copy(alpha = 0.07f))
        )
        content(Modifier.weight(1f).fillMaxHeight(), 28.dp)
      }
    } else {
      Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
          modifier = Modifier.fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(SettingsCategory.entries.toList(), key = { it.name }) { category ->
            CinemaChip(
              label = category.label,
              selected = selected == category,
              onClick = { selectedName = category.name },
              tag = category.tag,
              compact = true
            )
          }
        }
        content(Modifier.fillMaxSize(), 16.dp)
      }
    }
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

@Composable
private fun SettingsRailItem(
  category: SettingsCategory,
  selected: Boolean,
  onClick: () -> Unit
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val shape = RoundedCornerShape(10.dp)
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(category.tag)
      .editorialDoubleRing(focused = isFocused, shape = shape, scaleOnFocus = 1.01f)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(
          if (selected) ProjectorAmber.copy(alpha = 0.14f) else Color.Transparent
        )
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .background(
            if (selected) ProjectorAmber else Color.Transparent,
            CircleShape
          )
      )
      Text(
        text = category.label,
        style = MaterialTheme.typography.titleSmall,
        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
private fun SettingsContentPane(
  category: SettingsCategory,
  dark: Boolean,
  homeSettings: HomeSettings,
  playerSettings: PlayerLanguageSettings,
  uiState: AddonsUiState,
  castState: CastUiState,
  viewModel: AddonsAndMagnetViewModel,
  subtitleStyle: SubtitleStyle,
  onSubtitleStyleChange: (SubtitleStyle) -> Unit,
  onOpenMagnetLauncher: () -> Unit,
  onOpenCastControls: () -> Unit,
  onOpenCastDialog: () -> Unit,
  onRunSetupWizard: (() -> Unit)?,
  onExportBackup: () -> Unit,
  onImportBackup: () -> Unit,
  horizontalPadding: Dp,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  var showIssueReportDialog by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .verticalScroll(rememberScrollState())
      .padding(horizontal = horizontalPadding, vertical = 16.dp)
      .testTag("app_settings_screen"),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Text(
      text = category.label,
      style = MaterialTheme.typography.headlineLarge,
      fontFamily = OutfitFontFamily,
      color = MaterialTheme.colorScheme.onBackground
    )

    when (category) {
      SettingsCategory.KIDS_MODE -> {
        KidsModeSettingsCard()
      }

      SettingsCategory.APPEARANCE_HOME -> {
        // Mode + 6 editorial palette swatch cards
        SettingsCard(title = "Appearance", tag = "settings_appearance_card") {
          Text(
            text = "Mode",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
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

          Spacer(Modifier.height(2.dp))
          Text(
            text = "Editorial palette",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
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
              text = "${ThemePrefs.palette.label} · ${if (dark) "Dark" else "Light"} · " +
                ThemePrefs.mode.label +
                (if (ThemePrefs.isDynamicColorActive) " · Material You" else ""),
              style = MaterialTheme.typography.labelMedium,
              color = ProjectorAmber,
              modifier = Modifier.testTag("settings_theme_summary")
            )
          }

          Spacer(Modifier.height(2.dp))
          Text(
            text = "Dynamic colour (Material You)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            HomeShelfToggle(
              label = if (ThemePrefs.dynamicColor) "Dynamic colour: On" else "Dynamic colour: Off",
              selected = ThemePrefs.dynamicColor,
              tag = "settings_dynamic_theme_toggle",
              onChange = { enabled ->
                if (ThemePrefs.isDynamicColorSupported) ThemePrefs.setDynamicColor(enabled)
              }
            )
          }
          Text(
            text = if (ThemePrefs.isDynamicColorSupported) {
              "Uses the Android 12+ wallpaper palette for Material 3 widgets and the editorial " +
                "accents. Turn it off to return to the selected palette."
            } else {
              "Material You dynamic colour needs Android 12 or newer. On this device the " +
                "selected editorial palette is used."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        // Home shelves, hero mode and Detail trailer auto-play
        SettingsCard(title = "Home & Trailers", tag = "settings_home_card") {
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
            HomeShelfToggle(
              label = "Personalized rows",
              selected = homeSettings.showPersonalized,
              tag = "settings_home_personalized",
              onChange = HomePrefs::setShowPersonalized
            )
            HomeShelfToggle(
              label = "Hide finished titles",
              selected = homeSettings.hideWatched,
              tag = "settings_home_hide_watched",
              onChange = HomePrefs::setHideWatched
            )
            HomeShelfToggle(
              label = "Addon catalogs",
              selected = homeSettings.showAddonCatalogs,
              tag = "settings_home_addon_catalogs",
              onChange = HomePrefs::setShowAddonCatalogs
            )
            HomeShelfToggle(
              label = "Replace Cinemeta with addons",
              selected = homeSettings.replaceCinemetaCatalogs,
              tag = "settings_home_replace_cinemeta",
              onChange = HomePrefs::setReplaceCinemetaCatalogs
            )
          }
          Spacer(Modifier.height(2.dp))
          Text(
            text = "Detail trailer preview",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            HomeShelfToggle(
              label = "Auto-play trailers on Detail screen",
              selected = homeSettings.autoPlayTrailers,
              tag = "settings_home_auto_play_trailers",
              onChange = HomePrefs::setAutoPlayTrailers
            )
          }
          Text(
            text = "When on, the Detail hero waits 1.5 seconds, then fades into a muted looping " +
              "preview after the first frame. It pauses when you scroll past the hero or open " +
              "the stream picker. Turn it off to keep the Ken Burns backdrop only.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      SettingsCategory.STREAMLENS -> {
        StreamPreferencesCard(
          allowedQualities = uiState.allowedQualities,
          maxPerQuality = uiState.maxPerQuality,
          sortOrder = uiState.streamSortOrder,
          onToggleQuality = viewModel::toggleQuality,
          onMaxPerQuality = viewModel::setMaxPerQuality,
          onSortOrder = viewModel::setStreamSortOrder,
          title = "StreamLens & Quality Filters",
          description = "Applies to every stream search: quality, HDR/codec variants, max links " +
            "per quality and the default sort order."
        )
        if (uiState.providerError && uiState.providerMessage != null) {
          Text(
            text = uiState.providerMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
      }

      SettingsCategory.PLAYER_SUBTITLES -> {
        SettingsCard(title = "Default Languages", tag = "settings_player_languages_card") {
          Text(
            text = "Applied automatically when playback starts. \"Auto\" follows the device " +
              "language; \"Off\" keeps embedded subtitles hidden unless you pick one manually.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(
            text = "Default audio language",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
              AudioLanguageOption.entries.toList(),
              key = { "audio_lang_${it.name}" }
            ) { option ->
              CinemaChip(
                label = option.label,
                selected = playerSettings.audioOption == option,
                onClick = { PlayerPrefs.setAudioLanguage(option) },
                tag = "settings_audio_language_${option.name.lowercase()}",
                compact = true
              )
            }
          }
          Text(
            text = "Default subtitle language",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
              SubtitleLanguageOption.entries.toList(),
              key = { "subtitle_lang_${it.name}" }
            ) { option ->
              CinemaChip(
                label = option.label,
                selected = playerSettings.subtitleOption == option,
                onClick = { PlayerPrefs.setSubtitleLanguage(option) },
                tag = "settings_subtitle_language_${option.name.lowercase()}",
                compact = true
              )
            }
          }
        }

        SettingsCard(title = "Buffering Loader", tag = "settings_buffering_card") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { PlayerPrefs.setShowBufferInfo(!playerSettings.showBufferInfo) }
              .testTag("settings_show_buffer_info_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              Text(
                text = "Show buffering details",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "Display peer count, download speed, and connection status under the loading logo. Turn off for a clean logo-only loader.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Switch(
              checked = playerSettings.showBufferInfo,
              onCheckedChange = PlayerPrefs::setShowBufferInfo,
              colors = SwitchDefaults.colors(
                checkedThumbColor = CinemaObsidian,
                checkedTrackColor = ProjectorAmber,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = CinemaSurfaceHigh
              ),
              modifier = Modifier.testTag("settings_show_buffer_info_toggle")
            )
          }
        }

        SettingsCard(title = "X-Ray", tag = "settings_xray_card") {
          Text(
            text = "Choose when the X-Ray trivia snippet appears during playback.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
              XRayDisplayMode.entries.toList(),
              key = { "xray_mode_${it.name}" }
            ) { mode ->
              CinemaChip(
                label = mode.label,
                selected = playerSettings.xrayMode == mode,
                onClick = { PlayerPrefs.setXRayDisplayMode(mode) },
                tag = "settings_xray_mode_${mode.name.lowercase()}",
                compact = true
              )
            }
          }
          Text(
            text = "\"With Player UI\" shows the snippet whenever playback controls are visible " +
              "(pause, seek, tap, or D-pad). \"When Paused\" shows it only while paused.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        SettingsCard(title = "Subtitle Appearance", tag = "settings_subtitle_preview_card") {
          Text(
            text = "Changes apply to the player immediately and are saved for every title.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          SubtitlePreviewBox(style = subtitleStyle)

          Text(
            text = "Colour",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SubtitleColorOption.entries.toList(), key = { "sub_color_${it.name}" }) { option ->
              CinemaChip(
                label = option.label,
                selected = subtitleStyle.color == option,
                onClick = { onSubtitleStyleChange(subtitleStyle.copy(color = option)) },
                tag = "settings_subtitle_color_${option.name.lowercase()}",
                compact = true
              )
            }
          }

          Text(
            text = "Size",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SubtitleSizeOption.entries.toList(), key = { "sub_size_${it.name}" }) { option ->
              CinemaChip(
                label = option.label,
                selected = subtitleStyle.size == option,
                onClick = { onSubtitleStyleChange(subtitleStyle.copy(size = option)) },
                tag = "settings_subtitle_size_${option.name.lowercase()}",
                compact = true
              )
            }
          }

          Text(
            text = "Background box",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SubtitleBackgroundOption.entries.toList(), key = { "sub_bg_${it.name}" }) { option ->
              CinemaChip(
                label = option.label,
                selected = subtitleStyle.background == option,
                onClick = { onSubtitleStyleChange(subtitleStyle.copy(background = option)) },
                tag = "settings_subtitle_bg_${option.name.lowercase()}",
                compact = true
              )
            }
          }
        }

        val enhance = playerSettings.videoEnhance
        SettingsCard(title = "SmoothMotion & GPU Video Enhance", tag = "settings_smooth_motion_card") {
          Text(
            text = "Real-time FlowSync optical flow interpolation and single-pass OpenGL ES " +
              "video enhancements. Keep Off for zero GPU overhead on low-power TV sticks.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )

          Text(
            text = "SmoothMotion Target FPS",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            listOf(
              TargetFpsMode.OFF,
              TargetFpsMode.MATCH_DISPLAY,
              TargetFpsMode.FPS_60,
              TargetFpsMode.FPS_90,
              TargetFpsMode.FPS_120,
              TargetFpsMode.MULTIPLIER_2X
            ).forEach { mode ->
              CinemaChip(
                label = mode.label,
                selected = playerSettings.targetFpsMode == mode,
                onClick = { PlayerPrefs.setSmoothMotionTargetFps(mode) },
                tag = "settings_smooth_fps_${mode.name.lowercase()}",
                compact = true
              )
            }
          }

          if (playerSettings.targetFpsMode != TargetFpsMode.OFF) {
            Text(
              text = "Motion Profile",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              SvpProfile.entries.forEach { profile ->
                CinemaChip(
                  label = profile.label,
                  selected = playerSettings.svpProfile == profile,
                  onClick = { PlayerPrefs.setSmoothMotionProfile(profile) },
                  tag = "settings_smooth_profile_${profile.name.lowercase()}",
                  compact = true
                )
              }
            }

            Text(
              text = "Compute Backend",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              ComputeBackend.entries.forEach { backend ->
                CinemaChip(
                  label = backend.label,
                  selected = playerSettings.computeBackend == backend,
                  onClick = { PlayerPrefs.setSmoothMotionBackend(backend) },
                  tag = "settings_smooth_backend_${backend.name.lowercase()}",
                  compact = true
                )
              }
            }
          }

          Text(
            text = "GPU Upscaler",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            UpscalerMode.entries.forEach { mode ->
              CinemaChip(
                label = mode.label,
                selected = enhance.upscalerMode == mode,
                onClick = { PlayerPrefs.setVideoEnhance(enhance.copy(upscalerMode = mode)) },
                tag = "settings_enhance_upscaler_${mode.name.lowercase()}",
                compact = true
              )
            }
          }

          Text(
            text = "Color Look",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            ColorLookPreset.entries.forEach { preset ->
              CinemaChip(
                label = preset.label,
                selected = enhance.colorLook == preset,
                onClick = { PlayerPrefs.setVideoEnhance(enhance.copy(colorLook = preset)) },
                tag = "settings_enhance_look_${preset.name.lowercase()}",
                compact = true
              )
            }
          }

          Text(
            text = "GPU Post-Processing",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CinemaChip(
              label = if (enhance.debandEnabled) "8-bit Deband: On" else "8-bit Deband: Off",
              selected = enhance.debandEnabled,
              onClick = {
                PlayerPrefs.setVideoEnhance(enhance.copy(debandEnabled = !enhance.debandEnabled))
              },
              tag = "settings_enhance_deband",
              compact = true
            )
            CinemaChip(
              label = if (enhance.hdrToneMapEnabled) "HDR Tone-Map: On" else "HDR Tone-Map: Off",
              selected = enhance.hdrToneMapEnabled,
              onClick = {
                PlayerPrefs.setVideoEnhance(enhance.copy(hdrToneMapEnabled = !enhance.hdrToneMapEnabled))
              },
              tag = "settings_enhance_hdr",
              compact = true
            )
            CinemaChip(
              label = if (enhance.ambientGlowEnabled) "Ambilight: On" else "Ambilight: Off",
              selected = enhance.ambientGlowEnabled,
              onClick = {
                PlayerPrefs.setVideoEnhance(enhance.copy(ambientGlowEnabled = !enhance.ambientGlowEnabled))
              },
              tag = "settings_enhance_ambilight",
              compact = true
            )
          }
        }
      }

      SettingsCategory.CAST -> {
        SettingsCard(title = "Cast & Receivers", tag = "settings_cast_card") {
          Text(
            text = "Resolve a title on this device and play it on an Android 6+ TV " +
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
              text = "Paired receivers",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            castState.receivers.forEach { receiver ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(7.dp)
                    .background(StreamReadyEmerald, RoundedCornerShape(999.dp))
                )
                Text(
                  text = receiver.name,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                  text = "${receiver.host}:${receiver.port}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          } else {
            Text(
              text = "No receivers paired yet. Add one with a pairing code or a manual IP address.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (castState.session != null) {
              TvActionButton(
                label = "Open controls",
                onClick = onOpenCastControls,
                tag = "settings_cast_controls"
              )
            }
            TvActionButton(
              label = "Pair / manage TVs",
              onClick = onOpenCastDialog,
              primary = castState.session == null,
              tag = "settings_cast_pair"
            )
          }
        }
      }

      SettingsCategory.STORAGE_UPDATES -> {
        SimklSyncSettingsCard(
          uiState = uiState,
          onClientIdChange = viewModel::updateSimklClientId,
          onStartPinLogin = viewModel::startSimklPinLogin,
          onCancelPinLogin = viewModel::cancelSimklPinLogin,
          onSyncNow = viewModel::syncSimklNow,
          onAutoSyncChange = viewModel::setSimklAutoSync,
          onDisconnect = viewModel::disconnectSimkl
        )

        BackupRestoreCard(
          uiState = uiState,
          viewModel = viewModel,
          onExport = onExportBackup,
          onImport = onImportBackup
        )

        if (onRunSetupWizard != null) {
          SettingsCard(title = "Setup Wizard", tag = "settings_setup_wizard_card") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = null,
                tint = ProjectorAmber,
                modifier = Modifier.size(26.dp)
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "First-run setup",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                  text = "Walk through sources, stream quality, default languages, X-Ray and " +
                    "theme again at any time.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              TvActionButton(
                label = "Run Setup Wizard",
                icon = Icons.Filled.Settings,
                onClick = onRunSetupWizard,
                primary = false,
                tag = "settings_run_setup_wizard"
              )
            }
          }
        }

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
              modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${uiState.linkCacheEntries} of ${LinkCache.MAX_ENTRIES} titles cached",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "Providers keep resolved links for ${LinkCache.TTL_MS / 60_000} minutes " +
                  "so re-opening a title does not re-run every extractor.",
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
              modifier = Modifier.size(26.dp)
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
                fontFamily = JetBrainsMonoFontFamily,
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
              color = if (uiState.isError) MaterialTheme.colorScheme.error else StreamReadyEmerald
            )
          }
        }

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
              modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Open a link directly",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = "Paste a magnet or direct video URL, or pick a recent one.",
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
              modifier = Modifier.size(26.dp)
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
                  info != null && uiState.updateAvailable && uiState.updateForced ->
                    "Required update ${info.version} is available" +
                      if (info.apkSizeBytes > 0L) " (${formatBytes(info.apkSizeBytes)})" else ""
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
                .heightIn(max = 200.dp)
                .testTag("settings_update_changelog"),
              shape = RoundedCornerShape(10.dp),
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

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              if (info.apkSizeBytes > 0L) {
                Text(
                  text = "APK size: ${formatBytes(info.apkSizeBytes)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Text(
                text = "• Package and signing certificate checked before install",
                style = MaterialTheme.typography.labelSmall,
                color = ProjectorAmber
              )
            }
            Text(
              text = "The previous APK is kept until the new download is verified.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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

        SettingsCard(title = "About", tag = "settings_about_card") {
          Text(
            text = "Cinera TV ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "Ships no media sources: install Stremio addons under Addons and enable " +
              "CloudStream extension providers under Sources. Licensed GPL-3.0.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          TvActionButton(
            label = "Report Issue on GitHub",
            icon = Icons.Filled.BugReport,
            onClick = { showIssueReportDialog = true },
            primary = false,
            tag = "settings_report_issue"
          )
        }
      }
    }
  }

  if (showIssueReportDialog) {
    IssueReportDialog(
      onDismiss = { showIssueReportDialog = false },
      collectReport = { IssueReporter.collectReport(context) },
      onOpenGitHub = { issueTitle, issueDesc, includeLogs, collected ->
        val resolvedTitle = issueTitle.trim().ifBlank {
          "Bug report (v${BuildConfig.VERSION_NAME})"
        }
        val env = collected?.environment ?: IssueReporter.environmentSummary()
        val body = IssueReportBuilder.buildIssueBody(
          description = issueDesc,
          environment = env,
          crashLog = collected?.crashLog,
          recentLogs = collected?.recentLogs,
          includeLogs = includeLogs
        )
        val url = IssueReportBuilder.buildGitHubIssueUrl(
          title = resolvedTitle,
          body = body
        )
        if (includeLogs && collected != null) {
          IssueReporter.copyToClipboard(context, collected.fullText)
          IssueReporter.saveLogFile(context, collected.fullText)
        }
        if (IssueReporter.openGitHubIssue(context, url)) {
          if (includeLogs) {
            "Opened GitHub issue page (full log also copied to clipboard)."
          } else {
            "Opened GitHub issue page."
          }
        } else {
          if (includeLogs && collected != null) {
            "No browser app found. Full log copied to clipboard & saved to app files/reports."
          } else {
            "No browser app found to open GitHub."
          }
        }
      },
      onCopyLog = { collected ->
        if (IssueReporter.copyToClipboard(context, collected.fullText)) {
          "Diagnostic log copied to clipboard."
        } else {
          "Could not copy diagnostic log to clipboard."
        }
      },
      onShareLog = { collected ->
        val saved = IssueReporter.saveLogFile(context, collected.fullText).getOrNull()
        if (saved != null && IssueReporter.shareLogFile(context, saved)) {
          "Opened share sheet for ${saved.name}."
        } else if (saved != null) {
          "Saved log to ${saved.absolutePath}."
        } else {
          "Could not save diagnostic log file."
        }
      }
    )
  }
}

/**
 * Live interactive subtitle preview: the subtitle style chips below it update
 * this box in real time, exactly as the player would render them.
 */
@Composable
private fun SubtitlePreviewBox(style: SubtitleStyle) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(124.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(CinemaObsidian)
      .testTag("settings_subtitle_preview"),
    contentAlignment = Alignment.BottomCenter
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              CinemaSurfaceHigh.copy(alpha = 0.65f),
              CinemaObsidian
            )
          )
        )
    )
    Box(
      modifier = Modifier
        .padding(bottom = 20.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(
          if (style.background.alpha > 0f) Color.Black.copy(alpha = style.background.alpha)
          else Color.Transparent
        )
        .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
      Text(
        text = "The city never sleeps. Neither do we.",
        color = style.color.value,
        fontSize = style.size.fontSizeSp.sp,
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center
      )
    }
  }
}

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
internal fun SettingsCard(
  title: String,
  tag: String,
  content: @Composable () -> Unit
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 880.dp)
      .testTag(tag),
    shape = RoundedCornerShape(14.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = OutfitFontFamily,
        color = MaterialTheme.colorScheme.onBackground
      )
      content()
    }
  }
}

/**
 * One editorial palette choice: four swatches (accent, secondary, success,
 * canvas), the editorial palette name and a check mark when selected.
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
  val shape = RoundedCornerShape(12.dp)

  Box(
    modifier = Modifier
      .editorialDoubleRing(focused = isFocused, shape = shape, scaleOnFocus = 1.02f)
  ) {
    Surface(
      modifier = Modifier
        .widthIn(min = 168.dp)
        .testTag(tag)
        .clip(shape)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
      shape = shape,
      color = when {
        selected -> tokens.primaryContainer
        else -> CinemaSurfaceHigh
      },
      border = if (selected && !isFocused) BorderStroke(1.dp, tokens.primary) else null
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          swatches.forEachIndexed { index, color ->
            Box(
              modifier = Modifier
                .size(15.dp)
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
            color = if (selected) {
              tokens.onBackground
            } else {
              MaterialTheme.colorScheme.onSurface
            },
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
}

/**
 * Export/import card for settings, library, history, add-ons and recent streams.
 * Uses the system document picker (SAF), so the app never asks for storage
 * permissions. Kids Mode (PIN) and Simkl (tokens) stay out of the file and are
 * left untouched by a restore; the confirmation dialog spells out the replace
 * semantics before anything is written.
 */
@Composable
private fun BackupRestoreCard(
  uiState: AddonsUiState,
  viewModel: AddonsAndMagnetViewModel,
  onExport: () -> Unit,
  onImport: () -> Unit
) {
  val busy = uiState.isBackupBusy
  SettingsCard(title = "Backup & Restore", tag = "settings_backup_card") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.Backup,
        contentDescription = null,
        tint = ProjectorAmber,
        modifier = Modifier.size(26.dp)
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = "Keep a copy of your Cinera TV setup or move it to another device",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "The backup is a JSON file saved through Android's file picker, so no storage " +
            "permission is needed. It contains your settings, library, watch history, installed " +
            "add-ons, recent streams and paired cast receivers. Kids Mode (PIN lock) and Simkl " +
            "account tokens are excluded: they are never written to the backup and stay " +
            "untouched when you restore.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
          text = "Restoring replaces this device's current settings, library, watch history, " +
            "add-ons, recent streams and cast pairings with the backup's contents.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      TvActionButton(
        label = "Export Backup",
        icon = Icons.Filled.Backup,
        onClick = { if (!busy) onExport() },
        primary = false,
        tag = "settings_export_backup"
      )
      TvActionButton(
        label = "Import Backup",
        icon = Icons.Filled.Restore,
        onClick = { if (!busy) onImport() },
        primary = false,
        tag = "settings_import_backup"
      )
      if (busy) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          strokeWidth = 2.dp,
          modifier = Modifier
            .size(20.dp)
            .testTag("settings_backup_progress")
        )
        Text(
          text = "Working…",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    if (busy) {
      LinearProgressIndicator(
        color = ProjectorAmber,
        trackColor = CinemaSurfaceHigh,
        modifier = Modifier.fillMaxWidth()
      )
    }

    if (!uiState.backupMessage.isNullOrBlank()) {
      Text(
        text = uiState.backupMessage,
        style = MaterialTheme.typography.bodySmall,
        color = if (uiState.backupError) {
          MaterialTheme.colorScheme.error
        } else {
          StreamReadyEmerald
        },
        modifier = Modifier.testTag("settings_backup_message")
      )
    }
  }

  val pending = uiState.pendingBackupImport
  if (pending != null) {
    BackupImportConfirmDialog(
      preview = pending,
      busy = busy,
      onConfirm = viewModel::confirmBackupImport,
      onDismiss = viewModel::cancelBackupImport
    )
  }
}

@Composable
private fun BackupImportConfirmDialog(
  preview: BackupImportPreview,
  busy: Boolean,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = { if (!busy) onDismiss() },
    modifier = Modifier.testTag("settings_backup_confirm_dialog"),
    containerColor = CinemaSurface,
    title = {
      Text(
        text = "Restore this backup?",
        style = MaterialTheme.typography.titleLarge,
        fontFamily = OutfitFontFamily,
        color = MaterialTheme.colorScheme.onBackground
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "This overwrites your current library, watch history, installed add-ons, " +
            "recent streams, cast pairings and settings with the contents of this backup. " +
            "Anything added after the backup was made will be lost.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(10.dp),
          color = CinemaSurfaceHigh
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = preview.fileName ?: "Selected backup file",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "Cinera TV ${preview.appVersion} · exported " +
                preview.exportedAt.ifBlank { "at an unknown time" },
              style = MaterialTheme.typography.labelSmall,
              fontFamily = JetBrainsMonoFontFamily,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = "${preview.libraryCount} library items · ${preview.historyCount} history " +
                "entries · ${preview.addonCount} add-ons · ${preview.recentStreamCount} recent " +
                "streams · ${preview.prefFileCount} settings files",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Text(
          text = "Kids Mode and the Simkl account are not in the backup and will not change.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
          text = "This cannot be undone.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error
        )
      }
    },
    confirmButton = {
      TvActionButton(
        label = if (busy) "Restoring…" else "Replace & Restore",
        icon = Icons.Filled.Restore,
        onClick = { if (!busy) onConfirm() },
        primary = true,
        tag = "settings_backup_confirm"
      )
    },
    dismissButton = {
      TvActionButton(
        label = "Cancel",
        onClick = { if (!busy) onDismiss() },
        primary = false,
        tag = "settings_backup_cancel"
      )
    }
  )
}

@Composable
private fun SimklSyncSettingsCard(
  uiState: AddonsUiState,
  onClientIdChange: (String) -> Unit,
  onStartPinLogin: () -> Unit,
  onCancelPinLogin: () -> Unit,
  onSyncNow: () -> Unit,
  onAutoSyncChange: (Boolean) -> Unit,
  onDisconnect: () -> Unit
) {
  val simklSettings by SimklPrefs.settings.collectAsStateWithLifecycle()

  SettingsCard(title = "Simkl Sync", tag = "settings_simkl_card") {
    if (!simklSettings.isConnected) {
      Text(
        text = "Connect a free Simkl account using the Device / PIN flow (no password, no VIP needed, 500 req/day on Free tier). Get a client_id at simkl.com/settings/developer/.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      OutlinedTextField(
        value = uiState.simklClientIdInput,
        onValueChange = onClientIdChange,
        label = { Text("Simkl client_id") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = ProjectorAmber,
          unfocusedBorderColor = CinemaOutline,
          focusedLabelColor = ProjectorAmber,
          cursorColor = ProjectorAmber
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_simkl_client_id_input")
      )

      val pin = uiState.simklPin
      if (pin != null) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = CinemaSurfaceHigh,
          border = BorderStroke(1.dp, ProjectorAmber.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Open ${pin.verificationUrl} and enter:",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
              text = pin.userCode,
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 28.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 4.sp,
              color = ProjectorAmber,
              modifier = Modifier.testTag("settings_simkl_pin_code")
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              if (uiState.simklPolling) {
                CircularProgressIndicator(
                  color = ProjectorAmber,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(16.dp)
                )
              }
              Text(
                text = "Waiting for approval…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (uiState.simklPolling) {
          TvActionButton(
            label = "Cancel",
            onClick = onCancelPinLogin,
            primary = false,
            tag = "settings_simkl_cancel"
          )
        } else {
          TvActionButton(
            label = "Connect with Simkl",
            icon = Icons.Filled.Link,
            onClick = onStartPinLogin,
            tag = "settings_simkl_connect"
          )
        }
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = null,
          tint = StreamReadyEmerald,
          modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Connected as ${simklSettings.accountName.ifBlank { "Simkl account" }}",
            style = MaterialTheme.typography.titleMedium,
            color = StreamReadyEmerald
          )
          if (simklSettings.lastSyncSummary.isNotBlank()) {
            Text(
              text = simklSettings.lastSyncSummary,
              style = MaterialTheme.typography.bodySmall,
              fontFamily = JetBrainsMonoFontFamily,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onAutoSyncChange(!simklSettings.autoSyncEnabled) }
          .testTag("settings_simkl_auto_sync_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Auto-sync watched titles",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "Push IMDb titles to Simkl history when you mark them watched.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Switch(
          checked = simklSettings.autoSyncEnabled,
          onCheckedChange = onAutoSyncChange,
          colors = SwitchDefaults.colors(
            checkedThumbColor = CinemaObsidian,
            checkedTrackColor = ProjectorAmber,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = CinemaSurfaceHigh
          ),
          modifier = Modifier.testTag("settings_simkl_auto_sync_toggle")
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvActionButton(
          label = if (uiState.simklSyncing) "Syncing…" else "Sync Now",
          icon = Icons.Filled.Refresh,
          onClick = onSyncNow,
          tag = "settings_simkl_sync_now"
        )
        TvActionButton(
          label = "Disconnect",
          onClick = onDisconnect,
          primary = false,
          tag = "settings_simkl_disconnect"
        )
      }
      if (uiState.simklSyncing) {
        LinearProgressIndicator(
          color = ProjectorAmber,
          trackColor = CinemaSurfaceHigh,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }

    if (!uiState.simklMessage.isNullOrBlank()) {
      Text(
        text = uiState.simklMessage,
        style = MaterialTheme.typography.bodySmall,
        color = if (uiState.simklError) {
          MaterialTheme.colorScheme.error
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.testTag("settings_simkl_status")
      )
    }
  }
}
