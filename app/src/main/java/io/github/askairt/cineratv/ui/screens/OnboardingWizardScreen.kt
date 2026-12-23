@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.settings.AudioLanguageOption
import io.github.askairt.cineratv.data.settings.PlayerLanguageSettings
import io.github.askairt.cineratv.data.settings.PlayerPrefs
import io.github.askairt.cineratv.data.settings.SubtitleLanguageOption
import io.github.askairt.cineratv.data.settings.ThemeMode
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.data.settings.XRayDisplayMode
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.CineraDynamicLogoHeader
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.editorialDoubleRing
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.CineraPaletteId
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.OutfitFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel
import io.github.askairt.cineratv.ui.viewmodel.AddonsUiState

private const val STEP_COUNT = 5

private val PRESET_4K = setOf("4K", "1440p", "1080p")
private val PRESET_BALANCED = setOf("1080p", "720p", "480p", "HLS", "HD")
private val PRESET_DATA_SAVER = setOf("720p", "480p", "360p", "240p", "HD")
private val MAX_PER_QUALITY_OPTIONS = listOf(0, 3, 5, 10, 20)

/**
 * First-run editorial setup wizard: five steps, one decision per screen,
 * touch and D-pad friendly. Every choice writes straight to the existing
 * prefs ([StreamPrefs], [PlayerPrefs], [ThemePrefs]) so skipping or backing
 * out never loses a selection.
 */
@Composable
fun OnboardingWizardScreen(
  viewModel: AddonsAndMagnetViewModel,
  isWideLayout: Boolean,
  onComplete: () -> Unit,
  modifier: Modifier = Modifier
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
  val playerSettings by PlayerPrefs.settings.collectAsStateWithLifecycle()

  var step by rememberSaveable { mutableIntStateOf(0) }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CinemaObsidian)
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .testTag("onboarding_screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(
          horizontal = if (isWideLayout) 44.dp else 16.dp,
          vertical = 16.dp
        )
    ) {
      OnboardingTopBar(
        step = step,
        onSkip = onComplete
      )

      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
      ) {
        AnimatedContent(
          targetState = step,
          transitionSpec = {
            val forward = targetState > initialState
            val offset = if (forward) 36 else -36
            (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { offset }) togetherWith
              (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { -offset })
          },
          label = "onboarding_step"
        ) { currentStep ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 880.dp)
              .verticalScroll(rememberScrollState())
              .padding(top = 18.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            when (currentStep) {
              0 -> WelcomeStep()
              1 -> SourcesStep(
                uiState = uiState,
                installedAddons = installedAddons,
                viewModel = viewModel
              )
              2 -> QualityStep(
                uiState = uiState,
                viewModel = viewModel
              )
              3 -> LanguagesStep(playerSettings = playerSettings)
              else -> ReadyStep(
                uiState = uiState,
                installedAddons = installedAddons,
                playerSettings = playerSettings
              )
            }
          }
        }
      }

      OnboardingBottomBar(
        step = step,
        onBack = { if (step > 0) step -= 1 },
        onNext = {
          if (step < STEP_COUNT - 1) step += 1 else onComplete()
        },
        onComplete = onComplete
      )
    }
  }
}

@Composable
private fun OnboardingTopBar(
  step: Int,
  onSkip: () -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "STEP ${step + 1} OF $STEP_COUNT",
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.sp,
        letterSpacing = 1.4.sp,
        color = ProjectorAmber,
        modifier = Modifier.testTag("onboarding_step_indicator")
      )
      Spacer(Modifier.weight(1f))
      OnboardingTextAction(
        label = "Skip",
        onClick = onSkip,
        tag = "onboarding_skip"
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("onboarding_progress"),
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      repeat(STEP_COUNT) { index ->
        Box(
          modifier = Modifier
            .weight(1f)
            .height(3.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
              if (index <= step) ProjectorAmber else AlabasterText.copy(alpha = 0.12f)
            )
        )
      }
    }
  }
}

@Composable
private fun OnboardingBottomBar(
  step: Int,
  onBack: () -> Unit,
  onNext: () -> Unit,
  onComplete: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    if (step > 0) {
      TvActionButton(
        label = "Back",
        onClick = onBack,
        primary = false,
        tag = "onboarding_back"
      )
    }
    Spacer(Modifier.weight(1f))
    if (step < STEP_COUNT - 1) {
      TvActionButton(
        label = if (step == 0) "Get Started" else "Next",
        onClick = onNext,
        primary = true,
        tag = "onboarding_next"
      )
    } else {
      TvActionButton(
        label = "Start Watching",
        onClick = onComplete,
        primary = true,
        tag = "onboarding_start_watching"
      )
    }
  }
}

@Composable
private fun OnboardingTextAction(
  label: String,
  onClick: () -> Unit,
  tag: String
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val shape = RoundedCornerShape(10.dp)
  Box(
    modifier = Modifier
      .testTag(tag)
      .editorialDoubleRing(focused = isFocused, shape = shape, scaleOnFocus = 1.03f)
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = if (isFocused) AlabasterText else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier
        .clip(shape)
        .focusable(interactionSource = interactionSource)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp)
    )
  }
}

@Composable
private fun WelcomeStep() {
  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    CineraDynamicLogoHeader(expanded = true, badgeSize = 56.dp)

    Text(
      text = "Your screen. Your sources.",
      style = MaterialTheme.typography.headlineLarge,
      fontFamily = OutfitFontFamily,
      color = MaterialTheme.colorScheme.onBackground
    )
    Text(
      text = "Cinera TV is an editorial dark-room player for the films, series and sources " +
        "you choose. Setup takes about thirty seconds.",
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("onboarding_no_builtin_sources"),
      shape = RoundedCornerShape(16.dp),
      color = CinemaSurface,
      border = BorderStroke(1.dp, ProjectorAmber.copy(alpha = 0.45f))
    ) {
      Row(
        modifier = Modifier.padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
      ) {
        Icon(
          imageVector = Icons.Filled.Info,
          contentDescription = null,
          tint = ProjectorAmber,
          modifier = Modifier.size(24.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "No Built-In Sources",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = OutfitFontFamily,
            color = ProjectorAmber
          )
          Text(
            text = "Cinera TV ships only with metadata catalogs (Cinemeta / Open Cinema). " +
              "It does not bundle or host any streaming sites. You install your own " +
              "Stremio addons or CloudStream extensions to choose where to watch.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
        }
      }
    }

    Text(
      text = "Next: add a source, or skip and add one later from the Addons tab.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun SourcesStep(
  uiState: AddonsUiState,
  installedAddons: List<InstalledAddonEntity>,
  viewModel: AddonsAndMagnetViewModel
) {
  val installedUrls = remember(installedAddons) {
    installedAddons.map { it.manifestUrl.trimEnd('/').lowercase() }.toSet()
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(
      text = "Add Your Sources",
      style = MaterialTheme.typography.headlineLarge,
      fontFamily = OutfitFontFamily,
      color = MaterialTheme.colorScheme.onBackground
    )
    Text(
      text = if (installedAddons.size == 1) {
        "1 source installed"
      } else {
        "${installedAddons.size} sources installed"
      },
      style = MaterialTheme.typography.titleMedium,
      fontFamily = JetBrainsMonoFontFamily,
      color = if (installedAddons.isEmpty()) ProjectorAmber else StreamReadyEmerald,
      modifier = Modifier.testTag("onboarding_sources_count")
    )

    if (installedAddons.isEmpty()) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("onboarding_sources_warning"),
        shape = RoundedCornerShape(12.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, ProjectorAmber.copy(alpha = 0.35f))
      ) {
        Text(
          text = "No sources installed yet. The Stream Picker will stay empty until you " +
            "add at least one source.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(14.dp)
        )
      }
    }

    if (uiState.curatedDirectory.isNotEmpty()) {
      Text(
        text = "Curated Add-ons",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        uiState.curatedDirectory.forEach { item ->
          OnboardingAddonRow(
            item = item,
            isInstalled = installedUrls.contains(item.manifestUrl.trimEnd('/').lowercase()),
            onInstall = { viewModel.installAddon(item.manifestUrl) }
          )
        }
      }
    }

    Text(
      text = "Install by Stremio manifest.json URL",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    OutlinedTextField(
      value = uiState.manifestInput,
      onValueChange = viewModel::updateManifestInput,
      placeholder = { Text("https://addon.example/manifest.json") },
      leadingIcon = {
        Icon(
          imageVector = Icons.Filled.Extension,
          contentDescription = null,
          tint = ProjectorAmber
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
      keyboardActions = KeyboardActions(onDone = { viewModel.installAddon() }),
      shape = RoundedCornerShape(12.dp),
      colors = onboardingFieldColors(),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("onboarding_manifest_input")
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      TvActionButton(
        label = if (uiState.isInstalling) "Installing…" else "Install",
        onClick = { viewModel.installAddon() },
        primary = false,
        tag = "onboarding_install_button"
      )
      if (uiState.isInstalling) {
        CircularProgressIndicator(
          modifier = Modifier.size(22.dp),
          strokeWidth = 2.dp,
          color = ProjectorAmber
        )
      }
    }
    if (uiState.statusMessage != null) {
      Text(
        text = uiState.statusMessage.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = if (uiState.isError) MaterialTheme.colorScheme.error else StreamReadyEmerald,
        modifier = Modifier.testTag("onboarding_addon_status")
      )
    }

    Text(
      text = "CloudStream (.cs3) Extension Repositories",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    OutlinedTextField(
      value = uiState.repoInput,
      onValueChange = viewModel::updateRepoInput,
      placeholder = { Text("https://github.com/user/cloudstream-repo") },
      leadingIcon = {
        Icon(
          imageVector = Icons.Filled.Link,
          contentDescription = null,
          tint = ProjectorAmber
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
      keyboardActions = KeyboardActions(onDone = { viewModel.addRepository() }),
      shape = RoundedCornerShape(12.dp),
      colors = onboardingFieldColors(),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("onboarding_cs3_repo_input")
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      TvActionButton(
        label = if (uiState.isLoadingProviders) "Adding…" else "Add Repository",
        onClick = { viewModel.addRepository() },
        primary = false,
        tag = "onboarding_cs3_add_repo"
      )
      TvActionButton(
        label = "Refresh",
        onClick = viewModel::refreshProviders,
        primary = false,
        tag = "onboarding_cs3_refresh"
      )
      if (uiState.isLoadingProviders) {
        CircularProgressIndicator(
          modifier = Modifier.size(22.dp),
          strokeWidth = 2.dp,
          color = ProjectorAmber
        )
      }
    }
    if (uiState.repositories.isNotEmpty()) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        uiState.repositories.forEach { repo ->
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = CinemaSurfaceHigh,
            border = BorderStroke(1.dp, CinemaOutline.copy(alpha = 0.6f))
          ) {
            Text(
              text = repo.name,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
          }
        }
      }
    }
    if (uiState.providerMessage != null) {
      Text(
        text = uiState.providerMessage.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = if (uiState.providerError) MaterialTheme.colorScheme.error else StreamReadyEmerald,
        modifier = Modifier.testTag("onboarding_cs3_status")
      )
    }
    if (uiState.activeProviderCount > 0) {
      Text(
        text = "${uiState.activeProviderCount} CloudStream provider(s) active",
        style = MaterialTheme.typography.bodySmall,
        fontFamily = JetBrainsMonoFontFamily,
        color = StreamReadyEmerald,
        modifier = Modifier.testTag("onboarding_cs3_active_count")
      )
    }
    Text(
      text = "You can also install individual CloudStream extensions and manage repositories " +
        "later in the Addons tab → Sources.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun OnboardingAddonRow(
  item: AddonDirectoryItem,
  isInstalled: Boolean,
  onInstall: () -> Unit
) {
  val slug = remember(item.name) {
    item.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
  }
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = CinemaSurface,
    border = BorderStroke(
      1.dp,
      if (isInstalled) StreamReadyEmerald.copy(alpha = 0.45f) else CinemaOutline
    )
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (item.description.isNotBlank()) {
          Text(
            text = item.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      if (isInstalled) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = StreamReadyEmerald,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = "Installed",
            style = MaterialTheme.typography.labelMedium,
            color = StreamReadyEmerald
          )
        }
      } else {
        TvActionButton(
          label = "Install",
          onClick = onInstall,
          primary = false,
          tag = "onboarding_curated_$slug"
        )
      }
    }
  }
}

@Composable
private fun onboardingFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedBorderColor = ProjectorAmber,
  unfocusedBorderColor = CinemaOutline,
  focusedContainerColor = CinemaSurfaceHigh,
  unfocusedContainerColor = CinemaSurfaceHigh
)

@Composable
private fun QualityStep(
  uiState: AddonsUiState,
  viewModel: AddonsAndMagnetViewModel
) {
  val enabledQualities = uiState.allowedQualities.ifEmpty { StreamPrefs.ALL_QUALITIES.toSet() }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(
      text = "Stream Quality & Caps",
      style = MaterialTheme.typography.headlineLarge,
      fontFamily = OutfitFontFamily,
      color = MaterialTheme.colorScheme.onBackground
    )
    Text(
      text = "These limits apply to every stream search: torrent/Stremio addons and " +
        "CloudStream extension providers alike.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Text(
      text = "Quick presets",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      CinemaChip(
        label = "4K Best",
        selected = enabledQualities == PRESET_4K,
        onClick = { viewModel.setAllowedQualities(PRESET_4K) },
        tag = "onboarding_preset_4k",
        compact = true
      )
      CinemaChip(
        label = "1080p Balanced (Recommended)",
        selected = enabledQualities == PRESET_BALANCED,
        onClick = { viewModel.setAllowedQualities(PRESET_BALANCED) },
        tag = "onboarding_preset_balanced",
        compact = true
      )
      CinemaChip(
        label = "Data Saver 720p",
        selected = enabledQualities == PRESET_DATA_SAVER,
        onClick = { viewModel.setAllowedQualities(PRESET_DATA_SAVER) },
        tag = "onboarding_preset_saver",
        compact = true
      )
    }

    Text(
      text = "Qualities shown",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      StreamPrefs.ALL_QUALITIES.forEach { quality ->
        CinemaChip(
          label = quality,
          selected = quality in enabledQualities,
          onClick = { viewModel.toggleQuality(quality, quality !in enabledQualities) },
          tag = "onboarding_quality_$quality",
          compact = true
        )
      }
    }
    if (uiState.providerError && uiState.providerMessage != null) {
      Text(
        text = uiState.providerMessage.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error
      )
    }

    Text(
      text = "Max per quality",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      MAX_PER_QUALITY_OPTIONS.forEach { value ->
        CinemaChip(
          label = if (value == 0) "Unlimited (0)" else "$value",
          selected = uiState.maxPerQuality == value,
          onClick = { viewModel.setMaxPerQuality(value) },
          tag = "onboarding_max_$value",
          compact = true
        )
      }
    }

    Text(
      text = "Default sort order",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      StreamSortOrder.entries.forEach { order ->
        CinemaChip(
          label = order.label,
          selected = uiState.streamSortOrder == order,
          onClick = { viewModel.setStreamSortOrder(order) },
          tag = "onboarding_sort_${order.name.lowercase()}",
          compact = true
        )
      }
    }
  }
}

@Composable
private fun LanguagesStep(playerSettings: PlayerLanguageSettings) {
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(
      text = "Default Audio, Subtitles & X-Ray",
      style = MaterialTheme.typography.headlineLarge,
      fontFamily = OutfitFontFamily,
      color = MaterialTheme.colorScheme.onBackground
    )
    Text(
      text = "Applied automatically when playback starts. You can override any of these " +
        "per title in the player.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Text(
      text = "Default audio language",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      AudioLanguageOption.entries.forEach { option ->
        CinemaChip(
          label = option.label,
          selected = playerSettings.audioOption == option,
          onClick = { PlayerPrefs.setAudioLanguage(option) },
          tag = "onboarding_audio_${option.name.lowercase()}",
          compact = true
        )
      }
    }

    Text(
      text = "Default subtitle language",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      SubtitleLanguageOption.entries.forEach { option ->
        CinemaChip(
          label = option.label,
          selected = playerSettings.subtitleOption == option,
          onClick = { PlayerPrefs.setSubtitleLanguage(option) },
          tag = "onboarding_subtitle_${option.name.lowercase()}",
          compact = true
        )
      }
    }

    Text(
      text = "X-Ray display mode",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      XRayDisplayMode.entries.forEach { mode ->
        CinemaChip(
          label = mode.label,
          selected = playerSettings.xrayMode == mode,
          onClick = { PlayerPrefs.setXRayDisplayMode(mode) },
          tag = "onboarding_xray_mode_${mode.name.lowercase()}",
          compact = true
        )
      }
    }
    Text(
      text = "\"With Player UI\" shows the X-Ray trivia snippet with the playback controls. " +
        "\"When Paused\" shows it only while paused.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun ReadyStep(
  uiState: AddonsUiState,
  installedAddons: List<InstalledAddonEntity>,
  playerSettings: PlayerLanguageSettings
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val dark = ThemePrefs.isDark(context)
  val enabledQualities = uiState.allowedQualities.ifEmpty { StreamPrefs.ALL_QUALITIES.toSet() }
  val qualitySummary = StreamPrefs.ALL_QUALITIES
    .filter { it in enabledQualities }
    .joinToString(" · ")
    .ifBlank { "None" }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(
      text = "Ready to Watch",
      style = MaterialTheme.typography.headlineLarge,
      fontFamily = OutfitFontFamily,
      color = MaterialTheme.colorScheme.onBackground
    )

    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("onboarding_summary"),
      shape = RoundedCornerShape(14.dp),
      color = CinemaSurface,
      border = BorderStroke(1.dp, CinemaOutline)
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        SummaryRow(
          label = "SOURCES",
          value = if (installedAddons.size == 1) {
            "1 source installed"
          } else {
            "${installedAddons.size} sources installed"
          }
        )
        SummaryRow(label = "QUALITY", value = qualitySummary)
        SummaryRow(
          label = "CAP",
          value = if (uiState.maxPerQuality == 0) {
            "Unlimited per quality"
          } else {
            "${uiState.maxPerQuality} per quality"
          }
        )
        SummaryRow(label = "SORT", value = uiState.streamSortOrder.label)
        SummaryRow(label = "AUDIO", value = playerSettings.audioOption.label)
        SummaryRow(label = "SUBTITLES", value = playerSettings.subtitleOption.label)
        SummaryRow(label = "X-RAY", value = playerSettings.xrayMode.label)
      }
    }

    Text(
      text = "Theme",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      ThemeMode.entries.forEach { mode ->
        CinemaChip(
          label = mode.label,
          selected = ThemePrefs.mode == mode,
          onClick = { ThemePrefs.setMode(mode) },
          tag = "onboarding_theme_mode_${mode.name.lowercase()}",
          compact = true
        )
      }
    }
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      CineraPaletteId.entries.forEach { palette ->
        OnboardingPaletteChip(
          palette = palette,
          selected = ThemePrefs.palette == palette,
          dark = dark,
          onClick = { ThemePrefs.setPalette(palette) },
          tag = "onboarding_palette_${palette.name.lowercase()}"
        )
      }
    }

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
      CinemaChip(
        label = if (ThemePrefs.dynamicColor) "Dynamic colour: On" else "Dynamic colour: Off",
        selected = ThemePrefs.dynamicColor,
        onClick = {
          if (ThemePrefs.isDynamicColorSupported) {
            ThemePrefs.setDynamicColor(!ThemePrefs.dynamicColor)
          }
        },
        tag = "onboarding_dynamic_theme_toggle",
        compact = true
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

    Text(
      text = "You can re-run this wizard anytime in Settings → Storage & Updates → " +
        "Run Setup Wizard.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun SummaryRow(
  label: String,
  value: String
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontFamily = JetBrainsMonoFontFamily,
      color = ProjectorAmber,
      modifier = Modifier.width(84.dp)
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f)
    )
  }
}

@Composable
private fun OnboardingPaletteChip(
  palette: CineraPaletteId,
  selected: Boolean,
  dark: Boolean,
  onClick: () -> Unit,
  tag: String
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val swatches = remember(palette, dark) { palette.preview(dark) }
  val shape = RoundedCornerShape(12.dp)

  Box(
    modifier = Modifier
      .testTag(tag)
      .editorialDoubleRing(focused = isFocused, shape = shape, scaleOnFocus = 1.02f)
  ) {
    Surface(
      modifier = Modifier
        .clip(shape)
        .focusable(interactionSource = interactionSource)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
      shape = shape,
      color = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        CinemaSurfaceHigh
      },
      border = if (selected && !isFocused) BorderStroke(1.dp, ProjectorAmber) else null
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        swatches.take(3).forEach { color ->
          Box(
            modifier = Modifier
              .size(9.dp)
              .clip(CircleShape)
              .background(color)
          )
        }
        Text(
          text = palette.label,
          style = MaterialTheme.typography.labelMedium,
          color = if (selected) {
            MaterialTheme.colorScheme.onBackground
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}
