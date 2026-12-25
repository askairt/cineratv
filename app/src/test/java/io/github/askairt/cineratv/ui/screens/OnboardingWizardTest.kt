package io.github.askairt.cineratv.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.askairt.cineratv.data.local.AddonDao
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryDao
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamDao
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryDao
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.settings.OnboardingPrefs
import io.github.askairt.cineratv.data.settings.PlayerPrefs
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.player.TorrentStreamEngine
import io.github.askairt.cineratv.ui.theme.CineraTheme
import io.github.askairt.cineratv.ui.viewmodel.AddonsAndMagnetViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1000dp-h800dp")
class OnboardingWizardTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Before
  fun setUp() {
    listOf(
      StreamPrefs.PREFS_NAME,
      PlayerPrefs.PREFS_NAME,
      ThemePrefs.PREFS_NAME,
      OnboardingPrefs.PREFS_NAME
    ).forEach { name ->
      context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
    }
    StreamPrefs.attach(context)
    PlayerPrefs.attach(context)
    ThemePrefs.attach(context)
    OnboardingPrefs.attach(context)
  }

  @Test
  fun `step one shows the no built-in sources notice`() {
    setWizard()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_screen").assertExists()
    composeRule.onNodeWithTag("onboarding_no_builtin_sources").assertExists()
    composeRule.onNodeWithText("No Built-In Sources").assertExists()
    composeRule.onNodeWithText("Your screen. Your sources.").assertExists()
  }

  @Test
  fun `stepping through all five steps reaches the finish button and completes`() {
    var completed = false
    setWizard(onComplete = { completed = true })
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Add Your Sources").assertExists()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Stream Quality & Caps").assertExists()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Default Audio, Subtitles & X-Ray").assertExists()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Ready to Watch").assertExists()
    composeRule.onNodeWithTag("onboarding_summary").assertExists()

    composeRule.onNodeWithTag("onboarding_start_watching").assertIsDisplayed().performClick()
    composeRule.runOnIdle { assertTrue(completed) }
  }

  @Test
  fun `quick presets and caps write through to StreamPrefs`() {
    setWizard()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_preset_4k").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(setOf("4K", "1440p", "1080p"), StreamPrefs.allowedQualities())

    composeRule.onNodeWithTag("onboarding_max_5").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(5, StreamPrefs.maxPerQuality())

    composeRule.onNodeWithTag("onboarding_sort_seeders").performScrollTo().performClick()
    composeRule.waitForIdle()
    assertEquals(StreamSortOrder.SEEDERS, StreamPrefs.sortOrder())
  }

  @Test
  fun `language choices write through to PlayerPrefs`() {
    setWizard()
    composeRule.waitForIdle()

    repeat(3) {
      composeRule.onNodeWithTag("onboarding_next").performClick()
      composeRule.waitForIdle()
    }

    composeRule.onNodeWithTag("onboarding_xray_mode_on_pause")
      .performScrollTo()
      .performClick()
    composeRule.waitForIdle()

    assertEquals("ON_PAUSE", PlayerPrefs.settings.value.xrayDisplayMode)
  }

  @Test
  fun `step two exposes the CloudStream repository input`() {
    setWizard()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Add Your Sources").assertExists()
    composeRule.onNodeWithTag("onboarding_cs3_repo_input").assertExists()
    composeRule.onNodeWithTag("onboarding_cs3_add_repo").assertExists()
  }

  @Test
  fun `dynamic colour toggle updates ThemePrefs`() {
    setWizard()
    composeRule.waitForIdle()

    repeat(4) {
      composeRule.onNodeWithTag("onboarding_next").performClick()
      composeRule.waitForIdle()
    }

    composeRule.onNodeWithText("Ready to Watch").assertExists()
    composeRule.onNodeWithTag("onboarding_dynamic_theme_toggle")
      .performScrollTo()
      .performClick()
    composeRule.waitForIdle()

    assertTrue(ThemePrefs.dynamicColor)
  }

  @Test
  fun `skip invokes the completion callback`() {
    var completed = false
    setWizard(onComplete = { completed = true })
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_skip").performClick()
    composeRule.runOnIdle { assertTrue(completed) }
  }

  @Test
  fun `back returns to the previous step`() {
    setWizard()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("onboarding_next").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Add Your Sources").assertExists()

    composeRule.onNodeWithTag("onboarding_back").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Your screen. Your sources.").assertExists()
  }

  private fun setWizard(onComplete: () -> Unit = {}) {
    val repository = CineraRepository(
      protocolClient = StremioProtocolClient(),
      libraryDao = OnboardingEmptyLibraryDao,
      historyDao = OnboardingEmptyWatchHistoryDao,
      addonDao = OnboardingEmptyAddonDao,
      recentStreamDao = OnboardingEmptyRecentStreamDao
    )
    val viewModel = AddonsAndMagnetViewModel(
      repository = repository,
      torrentEngine = TorrentStreamEngine(context),
      appContext = context
    )
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        OnboardingWizardScreen(
          viewModel = viewModel,
          isWideLayout = true,
          onComplete = onComplete
        )
      }
    }
  }
}

private object OnboardingEmptyLibraryDao : LibraryDao {
  override fun observeLibrary(): Flow<List<LibraryItemEntity>> = flowOf(emptyList())
  override fun observeIsInLibrary(id: String): Flow<Boolean> = flowOf(false)
  override suspend fun getAll(): List<LibraryItemEntity> = emptyList()
  override suspend fun upsert(item: LibraryItemEntity) = Unit
  override suspend fun deleteById(id: String) = Unit
  override suspend fun insertAll(items: List<LibraryItemEntity>) = Unit
  override suspend fun clearAll() = Unit
}

private object OnboardingEmptyWatchHistoryDao : WatchHistoryDao {
  override fun observeContinueWatching(): Flow<List<WatchHistoryEntity>> = flowOf(emptyList())
  override suspend fun getByKey(key: String): WatchHistoryEntity? = null
  override suspend fun getAll(): List<WatchHistoryEntity> = emptyList()
  override suspend fun upsert(entry: WatchHistoryEntity) = Unit
  override suspend fun deleteByKey(key: String) = Unit
  override suspend fun clearAll() = Unit
  override suspend fun insertAll(entries: List<WatchHistoryEntity>) = Unit
}

private object OnboardingEmptyAddonDao : AddonDao {
  override fun observeAddons(): Flow<List<InstalledAddonEntity>> = flowOf(emptyList())
  override suspend fun getEnabledAddons(): List<InstalledAddonEntity> = emptyList()
  override suspend fun upsert(addon: InstalledAddonEntity) = Unit
  override suspend fun setEnabled(id: String, enabled: Boolean) = Unit
  override suspend fun deleteById(id: String) = Unit
  override suspend fun getAll(): List<InstalledAddonEntity> = emptyList()
  override suspend fun insertAll(addons: List<InstalledAddonEntity>) = Unit
  override suspend fun clearAll() = Unit
}

private object OnboardingEmptyRecentStreamDao : RecentStreamDao {
  override fun observeRecentStreams(): Flow<List<RecentStreamEntity>> = flowOf(emptyList())
  override suspend fun insert(entry: RecentStreamEntity) = Unit
  override suspend fun deleteByUri(uri: String) = Unit
  override suspend fun deleteById(id: Long) = Unit
  override suspend fun getAll(): List<RecentStreamEntity> = emptyList()
  override suspend fun insertAll(entries: List<RecentStreamEntity>) = Unit
  override suspend fun clearAll() = Unit
}
