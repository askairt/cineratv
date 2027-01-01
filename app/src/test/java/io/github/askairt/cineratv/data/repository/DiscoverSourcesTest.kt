package io.github.askairt.cineratv.data.repository

import android.content.Context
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
import io.github.askairt.cineratv.data.provider.CloudStreamResolver
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.model.AddonCatalogDef
import io.github.askairt.cineratv.model.DiscoverSourceKind
import io.github.askairt.cineratv.model.DiscoverSources
import io.github.askairt.cineratv.model.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiscoverSourcesTest {

  private lateinit var server: MockWebServer
  private val addedProviders = mutableListOf<MainAPI>()

  @Before
  fun setUp() {
    val appContext = ApplicationProvider.getApplicationContext<Context>()
    ProviderPrefs.attach(appContext)
    KidsModePrefs.attach(appContext)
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
                { "id": "tt1190634", "type": "series", "name": "The Boys", "releaseInfo": "2019", "imdbRating": "8.7", "genres": ["Drama"], "country": "United States" },
                { "id": "tt0409591", "type": "series", "name": "Naruto", "releaseInfo": "2002", "imdbRating": "8.4", "genres": ["Drama", "Animation"], "country": "Japan" }
              ]
            }
            """.trimIndent()
          )
          path == "/catalog/series/addon_top.json" -> MockResponse().setBody(
            """
            {
              "metas": [
                { "id": "tt35685457", "type": "series", "name": "Tantara", "poster": "https://example.com/tantara.jpg" },
                { "id": "tt15398776", "type": "series", "name": "Oppenheimer", "poster": "https://example.com/opp.jpg" }
              ]
            }
            """.trimIndent()
          )
          else -> MockResponse().setResponseCode(404)
        }
      }
    }
    server.start()
  }

  @After
  fun tearDown() {
    addedProviders.forEach { APIHolder.removePluginMapping(it) }
    addedProviders.clear()
    CloudStreamResolverTestCleanup.resetPrefs()
    server.shutdown()
  }

  private fun addProvider(provider: MainAPI) {
    APIHolder.addPluginMapping(provider)
    addedProviders.add(provider)
  }

  private fun addon(baseUrl: String, id: String = "org.test.addon") = InstalledAddonEntity(
    id = id,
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

  private fun repository(
    addons: List<InstalledAddonEntity>,
    cinemetaBaseUrl: String
  ): CineraRepository = CineraRepository(
    protocolClient = StremioProtocolClient(OkHttpClient()),
    libraryDao = NoopLibraryDao,
    historyDao = NoopHistoryDao,
    addonDao = FakeAddonDao(addons),
    recentStreamDao = NoopRecentDao,
    cinemetaBaseUrl = cinemetaBaseUrl
  )

  @Test
  fun `discover sources list stremio addons and cs3 providers`() = runBlocking {
    val baseUrl = server.url("").toString().trimEnd('/')
    addProvider(FakeProvider("MegaProvider"))
    addProvider(FakeProvider("DramaProvider"))
    ProviderPrefs.setEnabled("DramaProvider", false)

    val repo = repository(listOf(addon(baseUrl)), cinemetaBaseUrl = baseUrl)
    val sources = repo.discoverSources()

    // Lightweight drift check that the dropdown's STREMIO option is still the
    // first, built-in entry and that custom options keep their encoded keys.
    assertEquals(DiscoverSources.STREMIO_KEY, sources.first().key)
    assertEquals(
      listOf(
        DiscoverSources.STREMIO_KEY,
        DiscoverSources.addonKey("org.test.addon"),
        DiscoverSources.providerKey("MegaProvider")
      ),
      sources.map { it.key }
    )
    assertEquals(DiscoverSourceKind.STREMIO, sources[0].kind)
    assertEquals(DiscoverSourceKind.STREMIO_ADDON, sources[1].kind)
    assertEquals("K-Drama Crush", sources[1].label)
    assertEquals("Series", sources[1].subtitle)
    assertEquals(DiscoverSourceKind.CS3_PROVIDER, sources[2].kind)
    assertEquals("MegaProvider", sources[2].label)
    assertTrue(sources.none { it.label == "DramaProvider" })
  }

  @Test
  fun `discover catalog reads installed stremio addon and filters by query`() = runBlocking {
    val baseUrl = server.url("").toString().trimEnd('/')
    val repo = repository(listOf(addon(baseUrl)), cinemetaBaseUrl = baseUrl)

    val all = repo.discoverCatalog(
      type = MediaType.SERIES,
      source = DiscoverSources.addonKey("org.test.addon")
    ).getOrThrow()
    assertEquals(listOf("Tantara", "Oppenheimer"), all.map { it.title })

    val filtered = repo.discoverCatalog(
      type = MediaType.SERIES,
      query = "tanta",
      source = DiscoverSources.addonKey("org.test.addon")
    ).getOrThrow()
    assertEquals(listOf("Tantara"), filtered.map { it.title })
  }

  @Test
  fun `discover catalog reads installed cs3 provider`() = runBlocking {
    val baseUrl = server.url("").toString().trimEnd('/')
    val provider = FakeProvider("MegaProvider")
    addProvider(provider)
    val repo = repository(emptyList(), cinemetaBaseUrl = baseUrl)

    val items = repo.discoverCatalog(
      type = MediaType.SERIES,
      query = "drama",
      source = DiscoverSources.providerKey("MegaProvider")
    ).getOrThrow()

    assertEquals(listOf("Provider Drama Hit"), items.map { it.title })
    assertEquals("MegaProvider", items.first().providerName)
    assertEquals(1, provider.paginatedCalls)
    assertFalse(items.first().providerUrl.isNullOrBlank())
  }

  @Test
  fun `disabled provider is not routable even with a stale source key`() = runBlocking {
    val baseUrl = server.url("").toString().trimEnd('/')
    addProvider(FakeProvider("MegaProvider"))
    ProviderPrefs.setEnabled("MegaProvider", false)
    val repo = repository(emptyList(), cinemetaBaseUrl = baseUrl)

    val result = repo.discoverCatalog(
      type = MediaType.SERIES,
      source = DiscoverSources.providerKey("MegaProvider")
    )
    assertTrue(result.isFailure)
    assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("not installed or is disabled"))
  }

  @Test
  fun `asian drama genre scans cinemeta drama pages and keeps asian non-animation titles`() =
    runBlocking {
      val baseUrl = server.url("").toString().trimEnd('/')
      val repo = repository(emptyList(), cinemetaBaseUrl = baseUrl)

      val items = repo.discoverCatalog(
        type = MediaType.SERIES,
        genre = "Asian Drama"
      ).getOrThrow()

      assertEquals(listOf("Squid Game"), items.map { it.title })
      assertEquals("South Korea", items.first().country)
    }

  @Test
  fun `asian drama genre returns empty error when cinemeta has no asian titles`() =
    runBlocking {
      server.dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse =
          MockResponse().setBody("""{"metas":[]}""")
      }
      val baseUrl = server.url("").toString().trimEnd('/')
      val repo = repository(emptyList(), cinemetaBaseUrl = baseUrl)

      val result = repo.discoverCatalog(type = MediaType.SERIES, genre = "Asian Drama")
      assertTrue(result.isFailure)
      assertEquals("No Asian Drama titles found", result.exceptionOrNull()?.message)
    }

  @Test
  fun `asian drama genre paginates across cinemeta skip batches`() = runBlocking {
    val requestedPaths = mutableListOf<String>()
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        requestedPaths.add(path)
        return when (path) {
          "/catalog/series/imdbRating/genre=Drama.json",
          "/catalog/series/imdbRating/genre=Drama&skip=50.json",
          "/catalog/series/imdbRating/genre=Drama&skip=100.json",
          "/catalog/series/imdbRating/genre=Drama&skip=150.json" -> MockResponse().setBody(
            """{"metas":[{"id":"tt10919420","type":"series","name":"Squid Game","genres":["Drama"],"country":"South Korea"}]}"""
          )
          "/catalog/series/imdbRating/genre=Drama&skip=200.json" -> MockResponse().setBody(
            """{"metas":[{"id":"tt1312222","type":"series","name":"My Mister","genres":["Drama"],"country":"South Korea"}]}"""
          )
          "/catalog/series/imdbRating/genre=Drama&skip=250.json",
          "/catalog/series/imdbRating/genre=Drama&skip=300.json",
          "/catalog/series/imdbRating/genre=Drama&skip=350.json" -> MockResponse().setBody(
            """{"metas":[]}"""
          )
          else -> MockResponse().setBody("""{"metas":[]}""")
        }
      }
    }
    val baseUrl = server.url("").toString().trimEnd('/')
    val repo = repository(emptyList(), cinemetaBaseUrl = baseUrl)

    val page1 = repo.discoverCatalog(type = MediaType.SERIES, genre = "Asian Drama", providerPage = 1).getOrThrow()
    assertEquals(listOf("Squid Game"), page1.map { it.title })

    val page2 = repo.discoverCatalog(type = MediaType.SERIES, genre = "Asian Drama", providerPage = 2).getOrThrow()
    assertEquals(listOf("My Mister"), page2.map { it.title })
    assertTrue(requestedPaths.contains("/catalog/series/imdbRating/genre=Drama&skip=200.json"))
    assertTrue(requestedPaths.contains("/catalog/series/imdbRating/genre=Drama&skip=350.json"))

    val page3 = repo.discoverCatalog(type = MediaType.SERIES, genre = "Asian Drama", providerPage = 3).getOrThrow()
    assertTrue(page3.isEmpty())
  }

  private class FakeProvider(
    providerName: String
  ) : MainAPI() {
    init {
      name = providerName
    }

    var paginatedCalls = 0
      private set

    override suspend fun search(query: String, page: Int): SearchResponseList? {
      paginatedCalls++
      val hit = newTvSeriesSearchResponse(
        name = if (query.isBlank()) "Provider Hit" else "Provider Drama Hit",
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

private object CloudStreamResolverTestCleanup {
  fun resetPrefs() {
    ProviderPrefs.setEnabled("MegaProvider", true)
    ProviderPrefs.setEnabled("DramaProvider", true)
  }
}
