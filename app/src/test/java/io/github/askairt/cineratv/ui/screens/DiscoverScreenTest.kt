package io.github.askairt.cineratv.ui.screens

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import io.github.askairt.cineratv.data.local.AddonDao
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryDao
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamDao
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryDao
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.local.encodeCatalogDefsJson
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.model.AddonCatalogDef
import io.github.askairt.cineratv.model.DiscoverSources
import io.github.askairt.cineratv.ui.theme.CineraTheme
import io.github.askairt.cineratv.ui.viewmodel.DiscoverViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1000dp-h800dp")
class DiscoverScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val testDispatcher = StandardTestDispatcher()
  private lateinit var server: MockWebServer
  private val addedProviders = mutableListOf<MainAPI>()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    val context = ApplicationProvider.getApplicationContext<Context>()
    ProviderPrefs.attach(context)
    KidsModePrefs.attach(context)
    server = MockWebServer()
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        return when {
          path.startsWith("/catalog/series/imdbRating/genre=Drama") -> MockResponse().setBody(
            """
            {
              "metas": [
                { "id": "tt10919420", "type": "series", "name": "Squid Game", "releaseInfo": "2021", "imdbRating": "8.0", "genres": ["Drama", "Thriller"], "country": "South Korea" },
                { "id": "tt1190634", "type": "series", "name": "The Boys", "releaseInfo": "2019", "imdbRating": "8.7", "genres": ["Drama"], "country": "United States" }
              ]
            }
            """.trimIndent()
          )
          path.startsWith("/catalog/series/top") -> MockResponse().setBody(
            """
            {
              "metas": [
                { "id": "tt0133093", "type": "series", "name": "Matrix", "releaseInfo": "1999", "imdbRating": "8.7", "genres": ["Sci-Fi"] }
              ]
            }
            """.trimIndent()
          )
          path == "/catalog/series/addon_top.json" -> MockResponse().setBody(
            """
            {
              "metas": [
                { "id": "tt35685457", "type": "series", "name": "Tantara" }
              ]
            }
            """.trimIndent()
          )
          else -> MockResponse().setBody("""{"metas":[]}""")
        }
      }
    }
    server.start()
  }

  @After
  fun tearDown() {
    addedProviders.forEach { APIHolder.removePluginMapping(it) }
    addedProviders.clear()
    ProviderPrefs.setEnabled("MegaProvider", true)
    runCatching { server.shutdown() }
    Dispatchers.resetMain()
  }

  private fun createViewModel(): DiscoverViewModel {
    val baseUrl = server.url("").toString().trimEnd('/')
    val provider = FakeProvider("MegaProvider")
    APIHolder.addPluginMapping(provider)
    addedProviders.add(provider)
    val addon = InstalledAddonEntity(
      id = "org.kdrama.test",
      manifestUrl = "$baseUrl/manifest.json",
      baseUrl = baseUrl,
      name = "K-Drama Crush",
      description = "Test addon",
      version = "1.0.0",
      logoUrl = null,
      resourcesCsv = "catalog,meta",
      typesCsv = "series",
      enabled = true,
      catalogsJson = encodeCatalogDefsJson(
        listOf(AddonCatalogDef(type = "series", id = "addon_top", name = "K-Dramas"))
      )
    )
    val repository = CineraRepository(
      protocolClient = StremioProtocolClient(OkHttpClient()),
      libraryDao = NoopLibraryDao,
      historyDao = NoopHistoryDao,
      addonDao = FakeAddonDao(listOf(addon)),
      recentStreamDao = NoopRecentDao,
      cinemetaBaseUrl = baseUrl
    )
    return DiscoverViewModel(repository, ApplicationProvider.getApplicationContext())
  }

  private fun awaitSettled(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!condition() && System.currentTimeMillis() < deadline) {
      runCatching { composeRule.waitForIdle() }
      testDispatcher.scheduler.runCurrent()
      Thread.sleep(20)
    }
    testDispatcher.scheduler.runCurrent()
  }

  @Test
  fun `source dropdown lists installed stremio addons and cs3 providers`() {
    val vm = createViewModel()
    awaitSettled { vm.uiState.value.sources.size == 3 && !vm.uiState.value.isLoading }

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DiscoverScreen(
          viewModel = vm,
          isWideLayout = true,
          onOpenDetail = { _, _ -> },
          onOpenProviderDetail = { _, _ -> }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("discover_provider_dropdown").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Stremio (Cinemeta + OpenCinema)").assertExists()
    composeRule.onNodeWithText("Stremio · K-Drama Crush").assertExists()
    composeRule.onNodeWithText("CS3 · MegaProvider").assertExists()
  }

  @Test
  fun `selecting an installed addon loads its catalog`() {
    val vm = createViewModel()
    awaitSettled { vm.uiState.value.sources.size == 3 && !vm.uiState.value.isLoading }

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DiscoverScreen(
          viewModel = vm,
          isWideLayout = true,
          onOpenDetail = { _, _ -> },
          onOpenProviderDetail = { _, _ -> }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("discover_type_series").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("discover_provider_dropdown").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Stremio · K-Drama Crush").performClick()
    composeRule.waitForIdle()
    awaitSettled {
      vm.uiState.value.selectedSource == DiscoverSources.addonKey("org.kdrama.test") &&
        !vm.uiState.value.isLoading &&
        vm.uiState.value.items.any { it.title == "Tantara" }
    }

    val state = vm.uiState.value
    assertEquals(DiscoverSources.addonKey("org.kdrama.test"), state.selectedSource)
    assertTrue(state.items.map { it.title }.contains("Tantara"))
  }

  @Test
  fun `asian drama chip is shown and loads asian titles`() {
    val vm = createViewModel()
    awaitSettled { vm.uiState.value.sources.size == 3 && !vm.uiState.value.isLoading }

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        DiscoverScreen(
          viewModel = vm,
          isWideLayout = true,
          onOpenDetail = { _, _ -> },
          onOpenProviderDetail = { _, _ -> }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("discover_type_series").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Asian Drama").assertIsDisplayed()
    composeRule.onNodeWithText("Asian Drama").performClick()
    composeRule.waitForIdle()
    awaitSettled {
      vm.uiState.value.selectedGenre == "Asian Drama" &&
        !vm.uiState.value.isLoading &&
        vm.uiState.value.items.any { it.title == "Squid Game" }
    }

    val state = vm.uiState.value
    assertEquals("Asian Drama", state.selectedGenre)
    assertEquals(listOf("Squid Game"), state.items.map { it.title })
  }

  private class FakeProvider(providerName: String) : MainAPI() {
    init {
      name = providerName
    }

    override suspend fun search(query: String, page: Int): SearchResponseList? {
      val hit = newTvSeriesSearchResponse(
        name = "Provider Hit",
        url = "https://provider.example/watch/$query"
      )
      return newSearchResponseList(listOf<SearchResponse>(hit))
    }
  }

  private class FakeAddonDao(initial: List<InstalledAddonEntity>) : AddonDao {
    val items = MutableStateFlow(initial)
    override fun observeAddons(): Flow<List<InstalledAddonEntity>> = items
    override suspend fun getEnabledAddons(): List<InstalledAddonEntity> = items.value.filter { it.enabled }
    override suspend fun upsert(addon: InstalledAddonEntity) {
      items.value = items.value.filterNot { it.id == addon.id } + addon
    }
    override suspend fun setEnabled(id: String, enabled: Boolean) = Unit
    override suspend fun deleteById(id: String) = Unit
    override suspend fun getAll(): List<InstalledAddonEntity> = items.value
    override suspend fun insertAll(addons: List<InstalledAddonEntity>) { items.value = addons }
    override suspend fun clearAll() { items.value = emptyList() }
  }

  private object NoopLibraryDao : LibraryDao {
    override fun observeLibrary(): Flow<List<LibraryItemEntity>> = flowOf(emptyList())
    override fun observeIsInLibrary(id: String): Flow<Boolean> = flowOf(false)
    override suspend fun getAll(): List<LibraryItemEntity> = emptyList()
    override suspend fun upsert(item: LibraryItemEntity) = Unit
    override suspend fun deleteById(id: String) = Unit
    override suspend fun insertAll(items: List<LibraryItemEntity>) = Unit
    override suspend fun clearAll() = Unit
  }

  private object NoopHistoryDao : WatchHistoryDao {
    override fun observeContinueWatching(): Flow<List<WatchHistoryEntity>> = flowOf(emptyList())
    override suspend fun getByKey(key: String): WatchHistoryEntity? = null
    override suspend fun getAll(): List<WatchHistoryEntity> = emptyList()
    override suspend fun upsert(entry: WatchHistoryEntity) = Unit
    override suspend fun deleteByKey(key: String) = Unit
    override suspend fun insertAll(entries: List<WatchHistoryEntity>) = Unit
    override suspend fun clearAll() = Unit
  }

  private object NoopRecentDao : RecentStreamDao {
    override fun observeRecentStreams(): Flow<List<RecentStreamEntity>> = flowOf(emptyList())
    override suspend fun insert(entry: RecentStreamEntity) = Unit
    override suspend fun deleteByUri(uri: String) = Unit
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun getAll(): List<RecentStreamEntity> = emptyList()
    override suspend fun insertAll(entries: List<RecentStreamEntity>) = Unit
    override suspend fun clearAll() = Unit
  }
}
