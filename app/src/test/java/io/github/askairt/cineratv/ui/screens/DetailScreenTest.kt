package io.github.askairt.cineratv.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.askairt.cineratv.cast.CastController
import io.github.askairt.cineratv.data.local.AddonDao
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryDao
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamDao
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryDao
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.network.TlsSupport
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.ui.theme.CineraTheme
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel
import io.github.askairt.cineratv.ui.viewmodel.DetailUiState
import io.github.askairt.cineratv.ui.viewmodel.DetailViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric + Compose UI tests for the Detail screen.
 *
 * Two behaviours are covered here because they are purely composition-driven
 * and easy to regress:
 *  - the trailer hero scales with the viewport (52% TV / clamped landscape phone)
 *    instead of a fixed dp height;
 *  - the `PREVIEW · MUTED/SOUND` pill appears with playback, auto-hides after
 *    [TRAILER_PILL_AUTO_HIDE_MS] of inactivity, and comes back on mute toggle,
 *    D-pad focus or a hero tap.
 *
 * The screen is driven by [FakeDetailViewModel], so no network, database or
 * ExoPlayer instance is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DetailScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  // ---- Hero sizing in TV / landscape layouts -------------------------------

  @Test
  @Config(qualifiers = "w960dp-h540dp")
  fun `wide tv hero takes about 52 percent of the viewport and stays full-bleed`() {
    setDetailContent(isWideLayout = true)

    val root = composeRule.onNodeWithTag("detail_screen").fetchSemanticsNode().size
    val hero = composeRule.onNodeWithTag("detail_hero_backdrop").fetchSemanticsNode().size
    val ratio = hero.height.toFloat() / root.height.toFloat()

    assertTrue("expected hero ratio around 0.52 but was $ratio", ratio in 0.50f..0.54f)
    assertEquals("hero must span the full width", root.width, hero.width)
    composeRule.onNodeWithText("Editorial Test Film").assertExists()
  }

  @Test
  @Config(qualifiers = "w800dp-h360dp")
  fun `landscape phone hero is clamped to 200dp so it cannot swallow the screen`() {
    setDetailContent(isWideLayout = true)

    val root = composeRule.onNodeWithTag("detail_screen").fetchSemanticsNode().size
    val hero = composeRule.onNodeWithTag("detail_hero_backdrop").fetchSemanticsNode().size
    val expected = with(composeRule.density) { 200.dp.roundToPx() }

    assertEquals(expected, hero.height)
    assertTrue("hero should leave room for content", hero.height < root.height)
    assertEquals("hero must stay full-bleed in landscape", root.width, hero.width)
  }

  @Test
  @Config(qualifiers = "w400dp-h820dp")
  fun `portrait phone hero is capped below half of the viewport`() {
    setDetailContent(isWideLayout = false)

    val root = composeRule.onNodeWithTag("detail_screen").fetchSemanticsNode().size
    val hero = composeRule.onNodeWithTag("detail_hero_backdrop").fetchSemanticsNode().size
    val ratio = hero.height.toFloat() / root.height.toFloat()

    assertTrue("portrait hero ratio was $ratio", ratio in 0.30f..0.46f)
  }

  // ---- Trailer preview pill auto-hide --------------------------------------

  @Test
  fun `pill is absent when the trailer is not playing`() {
    setPillHost(isPlaying = false)

    composeRule.onNodeWithTag("trailer_preview_pill").assertDoesNotExist()
  }

  @Test
  fun `pill appears with playback and auto-hides after inactivity`() {
    setPillHost(isPlaying = true)

    composeRule.onNodeWithTag("trailer_preview_pill").assertExists()
    composeRule.onNodeWithText("PREVIEW · MUTED").assertExists()

    // Inside the inactivity window the pill is still there.
    composeRule.mainClock.advanceTimeBy(1_500L)
    composeRule.onNodeWithTag("trailer_preview_pill").assertExists()

    // Past the 3.8s window plus the 450ms exit fade.
    composeRule.mainClock.advanceTimeBy(TRAILER_PILL_AUTO_HIDE_MS)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("trailer_preview_pill").assertDoesNotExist()
  }

  @Test
  fun `toggling mute updates the label and restarts the auto-hide countdown`() {
    setPillHost(isPlaying = true)

    composeRule.mainClock.advanceTimeBy(3_000L)
    composeRule.onNodeWithTag("trailer_preview_pill").assertExists()

    composeRule.onNodeWithText("PREVIEW · MUTED").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("PREVIEW · SOUND").assertExists()

    // 3s into the restarted window: still visible.
    composeRule.mainClock.advanceTimeBy(3_000L)
    composeRule.onNodeWithTag("trailer_preview_pill").assertExists()

    // Past 3.8s + exit fade measured from the toggle: gone.
    composeRule.mainClock.advanceTimeBy(1_500L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("trailer_preview_pill").assertDoesNotExist()
  }

  @Test
  fun `pill stays visible while it holds D-pad focus`() {
    setPillHost(isPlaying = true)

    composeRule.onNode(
      hasClickAction() and hasAnyAncestor(hasTestTag("trailer_preview_pill"))
    ).performSemanticsAction(SemanticsActions.RequestFocus)
    composeRule.waitForIdle()

    composeRule.mainClock.advanceTimeBy(TRAILER_PILL_AUTO_HIDE_MS + 2_000L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("trailer_preview_pill").assertExists()
  }

  @Test
  fun `hero tap reveal key brings the pill back after it auto-hid`() {
    val revealKey = mutableStateOf(0)
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        TrailerPreviewPillHost(
          isPlaying = true,
          isMuted = true,
          onToggleMute = {},
          revealKey = revealKey.value
        )
      }
    }

    composeRule.mainClock.advanceTimeBy(TRAILER_PILL_AUTO_HIDE_MS + 1_500L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("trailer_preview_pill").assertDoesNotExist()

    composeRule.runOnUiThread { revealKey.value = 1 }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("trailer_preview_pill").assertExists()
  }

  @Test
  @Config(qualifiers = "w960dp-h540dp")
  fun `series episode shows watched icon and toggles via long-press menu`() {
    val ep = EpisodeItem(
      id = "tt999:1:1",
      season = 1,
      episode = 1,
      title = "Pilot",
      overview = "The beginning."
    )
    val seriesState = DetailUiState(
      isLoading = false,
      selectedSeason = 1,
      detail = MediaDetail(
        id = "tt999",
        type = MediaType.SERIES,
        title = "Watched Test Series",
        description = "Test series description.",
        episodes = listOf(ep)
      )
    )
    val context = ApplicationProvider.getApplicationContext<Context>()
    TlsSupport.init(context)
    val repository = emptyRepository()
    val viewModel = FakeDetailViewModel(seriesState)
    val castViewModel = CastViewModel(repository, CastController(context, repository))

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DetailScreen(
          mediaType = MediaType.SERIES,
          mediaId = "tt999",
          viewModel = viewModel,
          isWideLayout = true,
          castViewModel = castViewModel,
          onBack = {},
          onStartPlayback = {},
          onCastStarted = {},
          onOpenMagnetLauncher = {},
          onOpenAddons = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNode(
      hasScrollToKeyAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    ).performScrollToKey(ep.id)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("episode_watched_icon_${ep.id}", useUnmergedTree = true).assertDoesNotExist()

    composeRule.onNodeWithTag("episode_card_${ep.id}").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("episode_menu_mark_watched").assertIsEnabled()
    composeRule.onNodeWithTag("episode_menu_unset_watched").assertIsNotEnabled()
    composeRule.onNodeWithTag("episode_menu_mark_watched").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("episode_watched_icon_${ep.id}", useUnmergedTree = true).assertExists()

    composeRule.onNodeWithTag("episode_card_${ep.id}").performTouchInput { longClick() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("episode_menu_mark_watched").assertIsNotEnabled()
    composeRule.onNodeWithTag("episode_menu_unset_watched").assertIsEnabled()
    composeRule.onNodeWithTag("episode_menu_unset_watched").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("episode_watched_icon_${ep.id}", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "w960dp-h540dp")
  fun `detail screen hides Details tab and always shows full cast with director and producer names`() {
    val cast = (1..5).map { idx ->
      CastMember(name = "Actor $idx", character = "Role $idx")
    }
    val movieState = DetailUiState(
      isLoading = false,
      detail = MediaDetail(
        id = "tt1160419",
        type = MediaType.MOVIE,
        title = "Dune",
        description = "Feature adaptation.",
        directors = listOf("Denis Villeneuve"),
        producers = listOf("Mary Parent", "Thomas Tull"),
        cast = cast.map { it.name },
        castMembers = cast
      )
    )
    val context = ApplicationProvider.getApplicationContext<Context>()
    TlsSupport.init(context)
    val repository = emptyRepository()
    val viewModel = FakeDetailViewModel(movieState)
    val castViewModel = CastViewModel(repository, CastController(context, repository))

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DetailScreen(
          mediaType = MediaType.MOVIE,
          mediaId = "tt1160419",
          viewModel = viewModel,
          isWideLayout = true,
          castViewModel = castViewModel,
          onBack = {},
          onStartPlayback = {},
          onCastStarted = {},
          onOpenMagnetLauncher = {},
          onOpenAddons = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("detail_tab_details").assertDoesNotExist()
    composeRule.onNode(
      hasScrollToKeyAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    ).performScrollToKey("detail_cast")
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("detail_directors_row").assertExists()
    composeRule.onNodeWithText("Denis Villeneuve").assertExists()
    composeRule.onNodeWithTag("detail_producers_row").assertExists()
    composeRule.onNodeWithText("Mary Parent, Thomas Tull").assertExists()
    composeRule.onNodeWithTag("detail_cast_row").assertExists()
    composeRule.onNodeWithTag("cast_card_Actor 1").assertExists()
    composeRule.onNodeWithTag("cast_card_Actor 4").assertExists()
  }

  @Test
  @Config(qualifiers = "w960dp-h540dp")
  fun `series episode shows partial progress bar and similar titles row`() {
    val ep = EpisodeItem(
      id = "tt888:1:1",
      season = 1,
      episode = 1,
      title = "Opening",
      overview = "Partial progress test."
    )
    val similar = listOf(
      io.github.askairt.cineratv.model.MediaItem(
        id = "tt777",
        type = MediaType.SERIES,
        title = "Similar Show"
      )
    )
    val state = DetailUiState(
      isLoading = false,
      selectedSeason = 1,
      detail = MediaDetail(
        id = "tt888",
        type = MediaType.SERIES,
        title = "Progress Test Series",
        episodes = listOf(ep),
        genres = listOf("Drama")
      ),
      similarItems = similar
    )
    val context = ApplicationProvider.getApplicationContext<Context>()
    TlsSupport.init(context)
    val repository = emptyRepository()
    val viewModel = FakeDetailViewModel(state).apply {
      setEpisodeProgress(mapOf(ep.id to 0.45f))
    }
    val castViewModel = CastViewModel(repository, CastController(context, repository))

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DetailScreen(
          mediaType = MediaType.SERIES,
          mediaId = "tt888",
          viewModel = viewModel,
          isWideLayout = true,
          castViewModel = castViewModel,
          onBack = {},
          onStartPlayback = {},
          onCastStarted = {},
          onOpenMagnetLauncher = {},
          onOpenAddons = {},
          onOpenDetail = { _, _ -> }
        )
      }
    }
    composeRule.waitForIdle()

    val verticalList = hasScrollToKeyAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    composeRule.onNode(verticalList).performScrollToKey(ep.id)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("episode_progress_bar_${ep.id}", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("episode_watched_icon_${ep.id}", useUnmergedTree = true).assertDoesNotExist()

    composeRule.onNode(verticalList).performScrollToKey("detail_similar_titles")
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Similar Series").assertExists()
    composeRule.onNodeWithTag("detail_similar_row").assertExists()
  }

  // ---- Helpers -------------------------------------------------------------

  private fun setPillHost(isPlaying: Boolean) {
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        var isMuted by remember { mutableStateOf(true) }
        TrailerPreviewPillHost(
          isPlaying = isPlaying,
          isMuted = isMuted,
          onToggleMute = { isMuted = !isMuted }
        )
      }
    }
    composeRule.waitForIdle()
  }

  private fun setDetailContent(isWideLayout: Boolean) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    TlsSupport.init(context)
    val repository = emptyRepository()
    val viewModel = FakeDetailViewModel(testDetailState())
    val castViewModel = CastViewModel(repository, CastController(context, repository))

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DetailScreen(
          mediaType = MediaType.MOVIE,
          mediaId = "tt1234567",
          viewModel = viewModel,
          isWideLayout = isWideLayout,
          castViewModel = castViewModel,
          onBack = {},
          onStartPlayback = {},
          onCastStarted = {},
          onOpenMagnetLauncher = {},
          onOpenAddons = {}
        )
      }
    }
    composeRule.waitForIdle()
  }

  private fun testDetailState() = DetailUiState(
    isLoading = false,
    detail = MediaDetail(
      id = "tt1234567",
      type = MediaType.MOVIE,
      title = "Editorial Test Film",
      description = "A film that exists only to verify hero sizing and pill timing.",
      releaseInfo = "2025",
      imdbRating = "8.4",
      genres = listOf("Drama"),
      cast = listOf("Ada Lovelace", "Grace Hopper"),
      castMembers = listOf(
        CastMember("Ada Lovelace", character = "Mathematician"),
        CastMember("Grace Hopper", character = "Rear Admiral")
      )
    )
  )
}

/**
 * Fake state holder for Detail UI tests. Every method that would touch the
 * repository or network is a no-op; [uiState] is driven by the test directly.
 */
private class FakeDetailViewModel(initial: DetailUiState) :
  DetailViewModel(emptyRepository()) {

  private val state = MutableStateFlow(initial)
  private val watched = MutableStateFlow<Set<String>>(emptySet())
  private val progress = MutableStateFlow<Map<String, Float>>(emptyMap())
  override val uiState: StateFlow<DetailUiState> = state
  override val isInLibrary: StateFlow<Boolean> = MutableStateFlow(false)
  override val watchedEpisodeIds: StateFlow<Set<String>> = watched
  override val episodeProgress: StateFlow<Map<String, Float>> = progress

  fun setEpisodeProgress(map: Map<String, Float>) {
    progress.value = map
  }

  override fun load(type: MediaType, id: String) = Unit
  override fun loadProvider(provider: String, url: String) = Unit
  override fun selectSeason(season: Int) = Unit
  override fun toggleLibrary() = Unit
  override fun markEpisodeWatched(episode: EpisodeItem) {
    watched.value = watched.value + episode.id
  }
  override fun unmarkEpisodeWatched(episodeId: String) {
    watched.value = watched.value - episodeId
  }
  override fun openStreamPickerForMovie() = Unit
  override fun openStreamPickerForEpisode(episode: EpisodeItem) = Unit
  override fun dismissStreamPicker() = Unit
  override fun buildPlaybackRequest(stream: StreamSource): PlaybackRequest? = null
}

private fun emptyRepository(): CineraRepository = CineraRepository(
  protocolClient = StremioProtocolClient(),
  libraryDao = EmptyLibraryDao,
  historyDao = EmptyWatchHistoryDao,
  addonDao = EmptyAddonDao,
  recentStreamDao = EmptyRecentStreamDao
)

private object EmptyLibraryDao : LibraryDao {
  override fun observeLibrary(): Flow<List<LibraryItemEntity>> = flowOf(emptyList())
  override fun observeIsInLibrary(id: String): Flow<Boolean> = flowOf(false)
  override suspend fun getAll(): List<LibraryItemEntity> = emptyList()
  override suspend fun upsert(item: LibraryItemEntity) = Unit
  override suspend fun deleteById(id: String) = Unit
  override suspend fun insertAll(items: List<LibraryItemEntity>) = Unit
  override suspend fun clearAll() = Unit
}

private object EmptyWatchHistoryDao : WatchHistoryDao {
  override fun observeContinueWatching(): Flow<List<WatchHistoryEntity>> = flowOf(emptyList())
  override suspend fun getByKey(key: String): WatchHistoryEntity? = null
  override suspend fun getAll(): List<WatchHistoryEntity> = emptyList()
  override suspend fun upsert(entry: WatchHistoryEntity) = Unit
  override suspend fun deleteByKey(key: String) = Unit
  override suspend fun clearAll() = Unit
  override suspend fun insertAll(entries: List<WatchHistoryEntity>) = Unit
}

private object EmptyAddonDao : AddonDao {
  override fun observeAddons(): Flow<List<InstalledAddonEntity>> = flowOf(emptyList())
  override suspend fun getEnabledAddons(): List<InstalledAddonEntity> = emptyList()
  override suspend fun upsert(addon: InstalledAddonEntity) = Unit
  override suspend fun setEnabled(id: String, enabled: Boolean) = Unit
  override suspend fun deleteById(id: String) = Unit
  override suspend fun getAll(): List<InstalledAddonEntity> = emptyList()
  override suspend fun insertAll(addons: List<InstalledAddonEntity>) = Unit
  override suspend fun clearAll() = Unit
}

private object EmptyRecentStreamDao : RecentStreamDao {
  override fun observeRecentStreams(): Flow<List<RecentStreamEntity>> = flowOf(emptyList())
  override suspend fun insert(entry: RecentStreamEntity) = Unit
  override suspend fun deleteByUri(uri: String) = Unit
  override suspend fun deleteById(id: Long) = Unit
  override suspend fun getAll(): List<RecentStreamEntity> = emptyList()
  override suspend fun insertAll(entries: List<RecentStreamEntity>) = Unit
  override suspend fun clearAll() = Unit
}
