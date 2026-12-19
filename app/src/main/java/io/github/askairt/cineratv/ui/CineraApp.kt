package io.github.askairt.cineratv.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.ui.components.ImmersiveSystemBars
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
import io.github.askairt.cineratv.ui.screens.PlayerScreen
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
      container.castController
    )
  }
  val homeViewModel: HomeViewModel = viewModel(factory = factory)
  val discoverViewModel: DiscoverViewModel = viewModel(factory = factory)
  val detailViewModel: DetailViewModel = viewModel(factory = factory)
  val addonsViewModel: AddonsAndMagnetViewModel = viewModel(factory = factory)
  val playerViewModel: PlayerViewModel = viewModel(factory = factory)
  val castViewModel: CastViewModel = viewModel(factory = factory)
  val castState by castViewModel.uiState.collectAsStateWithLifecycle()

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

  val isFullscreenRoute = currentRoute == ROUTE_PLAYER || currentRoute == ROUTE_CAST

  // Player owns the whole panel: status/navigation bars would otherwise eat a
  // fifth of a phone screen and are pointless on TV.
  ImmersiveSystemBars(enabled = isFullscreenRoute)
  // The player is a wide layout; never render it in phone portrait.
  LockLandscape(enabled = isFullscreenRoute)

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian)
  ) {
    // Real screen width, not the scaled dp space: the theme shrinks dp on phones,
    // which would otherwise drag a 600dp tablet toward the 680dp breakpoint.
    val isWideLayout = LocalUiMetrics.current.widthDp >= 680
    val showBottomBar = !isFullscreenRoute && !isWideLayout && TopDestinations.any { it.route == currentRoute }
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
            NavigationBar(
              containerColor = CinemaSurface,
              windowInsets = WindowInsets.navigationBars
            ) {
              TopDestinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateTopLevel(dest.route) },
                  icon = { Icon(dest.icon, contentDescription = dest.label) },
                  label = { Text(dest.label, maxLines = 1) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CinemaObsidian,
                    selectedTextColor = ProjectorAmber,
                    indicatorColor = ProjectorAmber,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                  ),
                  modifier = Modifier.testTag(dest.tag)
                )
              }
            }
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
            onSelectRoute = ::navigateTopLevel
          )
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          CineraNavHost(
            navController = navController,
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
            onNavigateTopLevel = ::navigateTopLevel
          )
        }
      }
    }
  }
}

@Composable
private fun CineraNavHost(
  navController: androidx.navigation.NavHostController,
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
  onNavigateTopLevel: (String) -> Unit
) {
  NavHost(
    navController = navController,
    startDestination = ROUTE_HOME,
    modifier = Modifier.fillMaxSize()
  ) {
    composable(ROUTE_HOME) {
      HomeScreen(
        viewModel = homeViewModel,
        isWideLayout = isWideLayout,
        onOpenDetail = onOpenDetail,
        onResumePlayback = onStartPlayback
      )
    }
    composable(ROUTE_DISCOVER) {
      DiscoverScreen(
        viewModel = discoverViewModel,
        isWideLayout = isWideLayout,
        onOpenDetail = onOpenDetail,
        onOpenProviderDetail = onOpenProviderDetail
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
        onOpenCastControls = { navController.navigate(ROUTE_CAST) }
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
        onOpenAddons = { onNavigateTopLevel(ROUTE_ADDONS) }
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
        providerUrl = providerUrl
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
private fun TvCinemaNavRail(
  currentRoute: String,
  onSelectRoute: (String) -> Unit
) {
  Column(
    modifier = Modifier
      .width(104.dp)
      .fillMaxHeight()
      .background(CinemaSurface)
      .padding(vertical = 20.dp, horizontal = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // Brand Emblem
    Surface(
      modifier = Modifier.size(50.dp),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.5.dp, ProjectorAmber.copy(alpha = 0.6f))
    ) {
      Image(
        painter = painterResource(id = R.drawable.ic_cinera),
        contentDescription = "Cinera TV Logo",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }
    Text(
      text = "CINERA",
      style = MaterialTheme.typography.labelSmall,
      color = ProjectorAmber
    )

    Spacer(Modifier.height(10.dp))

    TopDestinations.forEach { dest ->
      val selected = currentRoute == dest.route
      val interactionSource = remember { MutableInteractionSource() }
      val isFocused by interactionSource.collectIsFocusedAsState()

      val bg = when {
        selected -> ProjectorAmber
        isFocused -> CinemaSurfaceElevated
        else -> Color.Transparent
      }
      val contentColor = when {
        selected -> CinemaObsidian
        isFocused -> ProjectorAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      }
      val border = when {
        isFocused -> BorderStroke(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else ProjectorAmber)
        selected -> BorderStroke(1.dp, ProjectorAmber)
        else -> BorderStroke(0.dp, Color.Transparent)
      }

      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .testTag(dest.tag)
          .clip(RoundedCornerShape(14.dp))
          .focusable(interactionSource = interactionSource)
          .clickable(interactionSource = interactionSource, indication = null) {
            onSelectRoute(dest.route)
          },
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = border
      ) {
        Column(
          modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = dest.icon,
            contentDescription = dest.label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
          )
          Text(
            text = dest.label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1
          )
        }
      }
    }
  }
}
