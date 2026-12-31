package io.github.askairt.cineratv.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.di.AppContainer
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.data.settings.OnboardingPrefs
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.ui.components.AppUpdateDialog
import io.github.askairt.cineratv.ui.components.CineraDynamicLogoHeader
import io.github.askairt.cineratv.ui.components.ImmersiveSystemBars
import io.github.askairt.cineratv.ui.components.editorialDoubleRing
import io.github.askairt.cineratv.ui.components.LockLandscape
import io.github.askairt.cineratv.ui.screens.AddonsSettingsScreen
import io.github.askairt.cineratv.ui.screens.AppSettingsScreen
import io.github.askairt.cineratv.ui.screens.CastRemoteScreen
import io.github.askairt.cineratv.ui.screens.CastMiniBar
import io.github.askairt.cineratv.ui.screens.DetailScreen
import io.github.askairt.cineratv.ui.screens.DiscoverScreen
import io.github.askairt.cineratv.ui.screens.HomeScreen
import io.github.askairt.cineratv.ui.screens.LibraryScreen
import io.github.askairt.cineratv.ui.screens.MagnetLauncherScreen
import io.github.askairt.cineratv.ui.screens.OnboardingWizardScreen
import io.github.askairt.cineratv.ui.screens.PlayerScreen
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.LocalUiMetrics
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel
import io.github.askairt.cineratv.ui.viewmodel.CineraViewModelFactory
import io.github.askairt.cineratv.ui.viewmodel.DetailViewModel
import io.github.askairt.cineratv.ui.viewmodel.DiscoverViewModel
import io.github.askairt.cineratv.ui.viewmodel.HomeViewModel
import io.github.askairt.cineratv.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.first

const val ROUTE_HOME = "home"
const val ROUTE_DISCOVER = "discover"
const val ROUTE_LIBRARY = "library"
const val ROUTE_ADDONS = "addons"
const val ROUTE_SETTINGS = "settings"

/**
 * The magnet/direct-URL launcher keeps a route but no longer has a tab: it is a
 * tool you reach from a title page or from Settings, not a place you browse to.
 */
const val ROUTE_MAGNET = "magnet"
const val ROUTE_DETAIL = "detail/{type}/{id}"
const val ROUTE_PROVIDER_DETAIL = "provider/{provider}/{url}"
const val ROUTE_PLAYER = "player"
const val ROUTE_CAST = "cast"
const val ROUTE_ONBOARDING = "onboarding"

private data class NavDestinationItem(
  val route: String,
  val label: String,
  val icon: ImageVector,
  val tag: String
)

private val TopDestinations = listOf(
  NavDestinationItem(ROUTE_HOME, "Home", Icons.Filled.Home, "nav_home"),
  NavDestinationItem(ROUTE_DISCOVER, "Discover", Icons.Filled.Explore, "nav_discover"),
  NavDestinationItem(ROUTE_LIBRARY, "Library", Icons.Filled.Bookmarks, "nav_library"),
  NavDestinationItem(ROUTE_ADDONS, "Addons", Icons.Filled.Extension, "nav_addons"),
  NavDestinationItem(ROUTE_SETTINGS, "Settings", Icons.Filled.Settings, "nav_settings")
)

@Composable
fun CineraApp(
  container: AppContainer,
  incomingMagnetUri: String?,
  onIncomingMagnetConsumed: () -> Unit
) {
  val factory = remember(container) {
    CineraViewModelFactory(
      container.repository,
      container.torrentEngine,
      container.appContext,
      container.castController,
      container.simklClient,
      container.simklSyncManager
    )
  }
  val homeViewModel: HomeViewModel = viewModel(factory = factory)
  val discoverViewModel: DiscoverViewModel = viewModel(factory = factory)
  val detailViewModel: DetailViewModel = viewModel(factory = factory)
  val addonsViewModel: AddonsAndMagnetViewModel = viewModel(factory = factory)
  val playerViewModel: PlayerViewModel = viewModel(factory = factory)
  val castViewModel: CastViewModel = viewModel(factory = factory)
  val castState by castViewModel.uiState.collectAsStateWithLifecycle()
  val addonsState by addonsViewModel.uiState.collectAsStateWithLifecycle()
  val kidsSettings by KidsModePrefs.settings.collectAsStateWithLifecycle()
  val kidsMode = kidsSettings.enabled

  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

  fun openDetail(type: MediaType, id: String) {
    navController.navigate("detail/${type.apiValue}/${Uri.encode(id)}")
  }

  fun openProviderDetail(provider: String, url: String) {
    navController.navigate("provider/${Uri.encode(provider)}/${Uri.encode(url)}")
  }

  fun openPlayer(request: PlaybackRequest) {
    playerViewModel.startPlayback(request)
    navController.navigate(ROUTE_PLAYER)
  }

  fun navigateTopLevel(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  LaunchedEffect(kidsSettings.startInKidsMode, kidsSettings.hasPin) {
    if (kidsSettings.startInKidsMode && kidsSettings.hasPin && !kidsSettings.enabled) {
      KidsModePrefs.setEnabled(true)
    }
  }
  LaunchedEffect(kidsMode, currentRoute) {
    if (kidsMode && (currentRoute == ROUTE_LIBRARY || currentRoute == ROUTE_ADDONS)) {
      navigateTopLevel(ROUTE_HOME)
    }
  }
  val visibleDestinations = if (kidsMode) {
    TopDestinations.filter {
      it.route == ROUTE_HOME || it.route == ROUTE_DISCOVER || it.route == ROUTE_SETTINGS
    }
  } else {
    TopDestinations
  }

  // Handle external magnet:? intents directly into built-in player
  LaunchedEffect(incomingMagnetUri) {
    val magnet = incomingMagnetUri ?: return@LaunchedEffect
    if (magnet.startsWith("magnet:", ignoreCase = true)) {
      addonsViewModel.recordDirectStream("External Magnet Stream", magnet)
      openPlayer(
        PlaybackRequest(
          title = "Magnet Stream",
          subtitle = "Opened from Magnet Link",
          mediaId = "intent_${magnet.hashCode()}",
          mediaType = MediaType.MOVIE,
          magnetUri = magnet
        )
      )
      onIncomingMagnetConsumed()
    }
  }

  val isPlayerRoute = currentRoute == ROUTE_PLAYER || currentRoute == ROUTE_CAST
  // Onboarding also hides the bottom bar and left rail, but unlike the player it
  // keeps system bars and portrait orientation.
  val isFullscreenRoute = isPlayerRoute || currentRoute == ROUTE_ONBOARDING

  // Player owns the whole panel: status/navigation bars would otherwise eat a
  // fifth of a phone screen and are pointless on TV.
  ImmersiveSystemBars(enabled = isPlayerRoute)
  // The player is a wide layout; never render it in phone portrait.
  LockLandscape(enabled = isPlayerRoute)

  // First-run gate: wait for Room's first addon emission before choosing a
  // start destination, so upgrading users with existing addons never see a
  // flash of Home or the wizard.
  var startDestination by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(Unit) {
    if (startDestination != null) return@LaunchedEffect
    val existingAddons = runCatching {
      container.repository.installedAddons.first()
    }.getOrDefault(emptyList())
    val resolved = if (!OnboardingPrefs.isCompleted.value) {
      if (existingAddons.isNotEmpty()) {
        OnboardingPrefs.markCompleted()
        ROUTE_HOME
      } else {
        ROUTE_ONBOARDING
      }
    } else {
      ROUTE_HOME
    }
    startDestination = resolved
  }

  val resolvedStart = startDestination
  LaunchedEffect(resolvedStart) {
    if (resolvedStart != null) {
      addonsViewModel.checkForUpdatesIfNeeded()
    }
  }
  if (resolvedStart == null) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CinemaObsidian)
    )
    return
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian)
  ) {
    // Real screen width, not the scaled dp space: the theme shrinks dp on phones,
    // which would otherwise drag a 600dp tablet toward the 680dp breakpoint.
    val isWideLayout = LocalUiMetrics.current.widthDp >= 680
    val showBottomBar = !isFullscreenRoute && !isWideLayout && visibleDestinations.any { it.route == currentRoute }
    val showLeftRail = !isFullscreenRoute && isWideLayout
    val showMiniCastBar = !isFullscreenRoute && castState.session != null

    Scaffold(
      containerColor = CinemaObsidian,
      contentWindowInsets = if (isFullscreenRoute) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
      bottomBar = {
        Column {
          val session = castState.session
          if (showMiniCastBar && session != null) {
            CastMiniBar(
              session = session,
              onOpen = { navController.navigate(ROUTE_CAST) },
              onTogglePlay = { castViewModel.togglePlayPause() },
              onStop = { castViewModel.stop() }
            )
          }
          if (showBottomBar) {
            CineraBottomBar(
              currentRoute = currentRoute,
              destinations = visibleDestinations,
              onSelectRoute = ::navigateTopLevel
            )
          }
        }
      }
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(if (isFullscreenRoute) androidx.compose.foundation.layout.PaddingValues(0.dp) else innerPadding)
      ) {
        if (showLeftRail) {
          TvCinemaNavRail(
            currentRoute = currentRoute,
            destinations = visibleDestinations,
            onSelectRoute = ::navigateTopLevel
          )
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          CineraNavHost(
            navController = navController,
            startDestination = resolvedStart,
            isWideLayout = isWideLayout,
            homeViewModel = homeViewModel,
            discoverViewModel = discoverViewModel,
            detailViewModel = detailViewModel,
            addonsViewModel = addonsViewModel,
            playerViewModel = playerViewModel,
            castViewModel = castViewModel,
            onOpenDetail = ::openDetail,
            onOpenProviderDetail = ::openProviderDetail,
            onStartPlayback = ::openPlayer,
            onNavigateTopLevel = ::navigateTopLevel,
            onOnboardingComplete = {
              OnboardingPrefs.markCompleted()
              navController.navigate(ROUTE_HOME) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                launchSingleTop = true
              }
            }
          )
        }
      }
    }

    val pendingUpdate = addonsState.updateInfo
    if (
      addonsState.showUpdateDialog &&
      pendingUpdate != null &&
      (addonsState.updateForced || !isPlayerRoute)
    ) {
      AppUpdateDialog(
        info = pendingUpdate,
        currentVersion = addonsState.currentVersion,
        isForced = addonsState.updateForced,
        isDownloading = addonsState.isDownloadingUpdate,
        bytesDone = addonsState.updateBytesDone,
        bytesTotal = addonsState.updateBytesTotal,
        readyToInstall = addonsState.updateReadyToInstall,
        statusMessage = addonsState.updateMessage,
        isError = addonsState.updateError,
        onUpdateNow = addonsViewModel::downloadAndInstallUpdate,
        onInstallNow = addonsViewModel::installDownloadedUpdate,
        onLater = addonsViewModel::dismissUpdateDialog
      )
    }
  }
}

@Composable
private fun CineraNavHost(
  navController: androidx.navigation.NavHostController,
  startDestination: String,
  isWideLayout: Boolean,
  homeViewModel: HomeViewModel,
  discoverViewModel: DiscoverViewModel,
  detailViewModel: DetailViewModel,
  addonsViewModel: AddonsAndMagnetViewModel,
  playerViewModel: PlayerViewModel,
  castViewModel: CastViewModel,
  onOpenDetail: (MediaType, String) -> Unit,
  onOpenProviderDetail: (String, String) -> Unit,
  onStartPlayback: (PlaybackRequest) -> Unit,
  onNavigateTopLevel: (String) -> Unit,
  onOnboardingComplete: () -> Unit
) {
  NavHost(
    navController = navController,
    startDestination = startDestination,
    modifier = Modifier.fillMaxSize()
  ) {
    composable(ROUTE_ONBOARDING) {
      OnboardingWizardScreen(
        viewModel = addonsViewModel,
        isWideLayout = isWideLayout,
        onComplete = onOnboardingComplete
      )
    }
    composable(ROUTE_HOME) {
      HomeScreen(
        viewModel = homeViewModel,
        isWideLayout = isWideLayout,
        onOpenDetail = onOpenDetail,
        onResumePlayback = onStartPlayback
      )
    }
    composable(ROUTE_DISCOVER) {
      val libraryItems by homeViewModel.libraryItems.collectAsStateWithLifecycle()
      val libraryIds = remember(libraryItems) { libraryItems.map { it.id }.toSet() }
      DiscoverScreen(
        viewModel = discoverViewModel,
        isWideLayout = isWideLayout,
        onOpenDetail = onOpenDetail,
        onOpenProviderDetail = onOpenProviderDetail,
        libraryIds = libraryIds,
        onToggleLibrary = { homeViewModel.toggleLibrary(it) }
      )
    }
    composable(ROUTE_LIBRARY) {
      LibraryScreen(
        homeViewModel = homeViewModel,
        isWideLayout = isWideLayout,
        onOpenDetail = onOpenDetail,
        onResumePlayback = onStartPlayback,
        onGoDiscover = { onNavigateTopLevel(ROUTE_DISCOVER) }
      )
    }
    composable(ROUTE_MAGNET) {
      MagnetLauncherScreen(
        viewModel = addonsViewModel,
        isWideLayout = isWideLayout,
        onStartPlayback = onStartPlayback
      )
    }
    composable(ROUTE_ADDONS) {
      AddonsSettingsScreen(
        viewModel = addonsViewModel,
        isWideLayout = isWideLayout
      )
    }
    composable(ROUTE_SETTINGS) {
      AppSettingsScreen(
        viewModel = addonsViewModel,
        castViewModel = castViewModel,
        isWideLayout = isWideLayout,
        onOpenMagnetLauncher = { navController.navigate(ROUTE_MAGNET) },
        onOpenCastControls = { navController.navigate(ROUTE_CAST) },
        onRunSetupWizard = { navController.navigate(ROUTE_ONBOARDING) }
      )
    }
    composable(
      route = ROUTE_DETAIL,
      arguments = listOf(
        navArgument("type") { type = NavType.StringType },
        navArgument("id") { type = NavType.StringType }
      )
    ) { entry ->
      val type = MediaType.fromApi(entry.arguments?.getString("type"))
      val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
      DetailScreen(
        mediaType = type,
        mediaId = id,
        viewModel = detailViewModel,
        isWideLayout = isWideLayout,
        castViewModel = castViewModel,
        onBack = { navController.popBackStack() },
        onStartPlayback = onStartPlayback,
        onCastStarted = { navController.navigate(ROUTE_CAST) },
        onOpenMagnetLauncher = { navController.navigate(ROUTE_MAGNET) },
        onOpenAddons = { onNavigateTopLevel(ROUTE_ADDONS) },
        onOpenDetail = onOpenDetail
      )
    }
    composable(
      route = ROUTE_PROVIDER_DETAIL,
      arguments = listOf(
        navArgument("provider") { type = NavType.StringType },
        navArgument("url") { type = NavType.StringType }
      )
    ) { entry ->
      val provider = Uri.decode(entry.arguments?.getString("provider").orEmpty())
      val providerUrl = Uri.decode(entry.arguments?.getString("url").orEmpty())
      DetailScreen(
        mediaType = MediaType.MOVIE,
        mediaId = "provider:$provider:${providerUrl.hashCode()}",
        viewModel = detailViewModel,
        isWideLayout = isWideLayout,
        castViewModel = castViewModel,
        onBack = { navController.popBackStack() },
        onStartPlayback = onStartPlayback,
        onCastStarted = { navController.navigate(ROUTE_CAST) },
        onOpenMagnetLauncher = { navController.navigate(ROUTE_MAGNET) },
        onOpenAddons = { onNavigateTopLevel(ROUTE_ADDONS) },
        providerName = provider,
        providerUrl = providerUrl,
        onOpenDetail = onOpenDetail
      )
    }
    composable(ROUTE_PLAYER) {
      PlayerScreen(
        viewModel = playerViewModel,
        castViewModel = castViewModel,
        onExit = { navController.popBackStack() },
        onCastStarted = {
          navController.navigate(ROUTE_CAST) {
            popUpTo(ROUTE_PLAYER) { inclusive = true }
          }
        }
      )
    }
    composable(ROUTE_CAST) {
      CastRemoteScreen(
        viewModel = castViewModel,
        onBack = { navController.popBackStack() }
      )
    }
  }
}

@Composable
private fun CineraBottomBar(
  currentRoute: String,
  destinations: List<NavDestinationItem>,
  onSelectRoute: (String) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(CinemaSurface)
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(1.dp)
        .background(AlabasterText.copy(alpha = 0.07f))
    )
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .height(58.dp)
        .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      destinations.forEach { dest ->
        val selected = currentRoute == dest.route
        val itemShape = RoundedCornerShape(14.dp)
        val interactionSource = remember { MutableInteractionSource() }
        val isFocused by interactionSource.collectIsFocusedAsState()
        Box(
          modifier = Modifier
            .weight(1f)
            .testTag(dest.tag)
            .editorialDoubleRing(
              focused = isFocused,
              shape = itemShape,
              scaleOnFocus = 1.02f,
              unfocusedHairline = false
            )
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(itemShape)
              .clickable(interactionSource = interactionSource, indication = null) {
                onSelectRoute(dest.route)
              }
              .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(
                  when {
                    selected -> ProjectorAmber.copy(alpha = 0.16f)
                    isFocused -> AlabasterText.copy(alpha = 0.08f)
                    else -> Color.Transparent
                  }
                )
                .padding(horizontal = 12.dp, vertical = 3.dp)
            ) {
              Icon(
                imageVector = dest.icon,
                contentDescription = dest.label,
                tint = if (selected) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
              )
            }
            Spacer(Modifier.height(2.dp))
            Text(
              text = dest.label,
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TvCinemaNavRail(
  currentRoute: String,
  destinations: List<NavDestinationItem>,
  onSelectRoute: (String) -> Unit
) {
  var expanded by remember { mutableStateOf(false) }
  val railWidth by animateDpAsState(
    targetValue = if (expanded) 208.dp else 64.dp,
    animationSpec = tween(durationMillis = 220),
    label = "tv_nav_rail_width"
  )

  Row(
    modifier = Modifier
      .fillMaxHeight()
  ) {
    Column(
      modifier = Modifier
        .width(railWidth)
        .fillMaxHeight()
        .background(CinemaSurface)
        .onFocusChanged { if (!it.hasFocus) expanded = false }
        .padding(vertical = 16.dp, horizontal = 8.dp),
      horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      CineraDynamicLogoHeader(expanded = expanded)

      Spacer(Modifier.height(8.dp))

      destinations.forEach { dest ->
        val selected = currentRoute == dest.route
        val interactionSource = remember { MutableInteractionSource() }
        val isFocused by interactionSource.collectIsFocusedAsState()
        LaunchedEffect(isFocused) {
          if (isFocused) expanded = true
        }

        val contentColor = when {
          selected -> ProjectorAmber
          isFocused -> AlabasterText
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val itemShape = RoundedCornerShape(10.dp)

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .testTag(dest.tag)
            .editorialDoubleRing(
              focused = isFocused,
              shape = itemShape,
              scaleOnFocus = 1.02f,
              unfocusedHairline = false
            )
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(itemShape)
              .background(
                when {
                  selected -> ProjectorAmber.copy(alpha = 0.14f)
                  isFocused -> AlabasterText.copy(alpha = 0.08f)
                  else -> Color.Transparent
                }
              )
              .clickable(interactionSource = interactionSource, indication = null) {
                onSelectRoute(dest.route)
              }
              .padding(
                horizontal = if (expanded) 12.dp else 0.dp,
                vertical = 12.dp
              ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
          ) {
            Icon(
              imageVector = dest.icon,
              contentDescription = dest.label,
              tint = contentColor,
              modifier = Modifier.size(20.dp)
            )
            if (expanded) {
              Spacer(Modifier.width(12.dp))
              Text(
                text = dest.label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }
    Box(
      modifier = Modifier
        .width(1.dp)
        .fillMaxHeight()
        .background(AlabasterText.copy(alpha = 0.07f))
    )
  }
}
