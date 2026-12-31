package io.github.askairt.cineratv.data.repository

import io.github.askairt.cineratv.data.local.AddonDao
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryDao
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamDao
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryDao
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.local.decodeCatalogDefsJson
import io.github.askairt.cineratv.data.local.encodeCatalogDefsJson
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.model.AddonCatalogDef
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AddonCatalogsTest {

  private lateinit var server: MockWebServer

  @Before
  fun setUp() {
    server = MockWebServer()
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        return when {
          path.endsWith("/manifest.json") -> MockResponse().setBody(
            """
            {
              "id": "org.aiometadata.test",
              "name": "AIOmetadata",
              "version": "1.0.0",
              "resources": ["catalog", "meta"],
              "types": ["movie", "series"],
              "catalogs": [
                { "type": "movie", "id": "trending_movies", "name": "Trending Now" },
                { "type": "movie", "id": "search_only", "name": "Search", "extra": [{ "name": "search", "isRequired": true }] }
              ]
            }
            """.trimIndent()
          )
          path == "/catalog/movie/trending_movies.json" -> MockResponse().setBody(
            """
            {
              "metas": [
                { "id": "tt1160419", "type": "movie", "name": "Dune", "poster": "https://example.com/dune.jpg" },
                { "id": "tt1160419", "type": "movie", "name": "Dune (duplicate)", "poster": "https://example.com/dune2.jpg" }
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
    server.shutdown()
  }

  @Test
  fun `encode and decode catalog defs round-trip`() {
    val defs = listOf(
      AddonCatalogDef(type = "movie", id = "top", name = "Top Picks", hasRequiredExtra = false),
      AddonCatalogDef(type = "series", id = "search", name = "Search", hasRequiredExtra = true)
    )
    val encoded = encodeCatalogDefsJson(defs)
    assertNotNull(encoded)
    assertEquals(defs, decodeCatalogDefsJson(encoded))
  }

  @Test
  fun `loadHomeShelves backfills catalogsJson skips required extras and replaces Cinemeta`() = runBlocking {
    val baseUrl = server.url("").toString().trimEnd('/')
    val fakeAddonDao = FakeAddonDao(
      listOf(
        InstalledAddonEntity(
          id = "org.aiometadata.test",
          manifestUrl = "$baseUrl/manifest.json",
          baseUrl = baseUrl,
          name = "AIOmetadata",
          description = "Test metadata addon",
          version = "1.0.0",
          logoUrl = null,
          resourcesCsv = "catalog,meta",
          typesCsv = "movie,series",
          enabled = true,
          catalogsJson = null
        )
      )
    )
    val repo = CineraRepository(
      protocolClient = StremioProtocolClient(OkHttpClient()),
      libraryDao = NoopLibraryDao,
      historyDao = NoopHistoryDao,
      addonDao = fakeAddonDao,
      recentStreamDao = NoopRecentDao
    )

    HomePrefs.setShowAddonCatalogs(true)
    HomePrefs.setReplaceCinemetaCatalogs(true)
    HomePrefs.setShowOpenCinema(false)

    val shelves = repo.loadHomeShelves()
    assertEquals(1, shelves.size)
    assertEquals("Trending Now", shelves[0].title)
    assertEquals("AIOmetadata", shelves[0].subtitle)
    assertEquals("Dune", shelves[0].items.first().title)
    assertEquals(1, shelves[0].items.size)

    // Backfilled catalogsJson should preserve the required-extra flag so search-only stays skipped.
    val stored = fakeAddonDao.items.value.first()
    val decoded = decodeCatalogDefsJson(stored.catalogsJson)
    assertEquals(2, decoded.size)
    assertTrue(decoded.first { it.id == "search_only" }.hasRequiredExtra)

    // Reset prefs so other tests stay clean.
    HomePrefs.setReplaceCinemetaCatalogs(false)
    HomePrefs.setShowOpenCinema(true)
  }

  @Test
  fun `duplicate catalog definitions produce uniquely keyed shelves`() = runBlocking {
    val baseUrl = server.url("").toString().trimEnd('/')
    val duplicateDefs = encodeCatalogDefsJson(
      listOf(
        AddonCatalogDef(type = "movie", id = "trending_movies", name = "Trending Now"),
        AddonCatalogDef(type = "movie", id = "trending_movies", name = "Trending Now (dup)")
      )
    )
    val fakeAddonDao = FakeAddonDao(
      listOf(
        InstalledAddonEntity(
          id = "org.aiometadata.test",
          manifestUrl = "$baseUrl/manifest.json",
          baseUrl = baseUrl,
          name = "AIOmetadata",
          description = "Test metadata addon",
          version = "1.0.0",
          logoUrl = null,
          resourcesCsv = "catalog,meta",
          typesCsv = "movie,series",
          enabled = true,
          catalogsJson = duplicateDefs
        )
      )
    )
    val repo = CineraRepository(
      protocolClient = StremioProtocolClient(OkHttpClient()),
      libraryDao = NoopLibraryDao,
      historyDao = NoopHistoryDao,
      addonDao = fakeAddonDao,
      recentStreamDao = NoopRecentDao
    )

    HomePrefs.setShowAddonCatalogs(true)
    HomePrefs.setReplaceCinemetaCatalogs(true)
    HomePrefs.setShowOpenCinema(false)

    val shelves = repo.loadHomeShelves()
    assertEquals(1, shelves.size)
    assertEquals(1, shelves.map { it.id }.distinct().size)

    HomePrefs.setReplaceCinemetaCatalogs(false)
    HomePrefs.setShowOpenCinema(true)
  }

  @Test
  fun `loadDetail routes non-IMDb catalog item id to source addon instead of Cinemeta`() = runBlocking {
    val cncId = "cnc:UGxheUZ5SG==test"
    val encodedCncId = "cnc:UGxheUZ5SG%3D%3Dtest"
    val cinemetaRequests = mutableListOf<String>()
    val addonRequests = mutableListOf<String>()

    val cinemetaServer = MockWebServer()
    cinemetaServer.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        cinemetaRequests.add(request.path.orEmpty())
        return MockResponse().setResponseCode(404)
      }
    }
    val addonServer = MockWebServer()
    addonServer.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        addonRequests.add(path)
        return when {
          path == "/catalog/movie/cs_latest.json" -> MockResponse().setBody(
            """
            {
              "metas": [
                { "id": "$cncId", "type": "movie", "name": "CloudStream Movie" }
              ]
            }
            """.trimIndent()
          )
          path == "/meta/movie/$encodedCncId.json" -> MockResponse().setBody(
            """
            {
              "meta": {
                "id": "$cncId",
                "type": "movie",
                "name": "CloudStream Movie",
                "description": "Resolved from addon meta"
              }
            }
            """.trimIndent()
          )
          else -> MockResponse().setResponseCode(404)
        }
      }
    }

    cinemetaServer.start()
    addonServer.start()
    try {
      val cinemetaUrl = cinemetaServer.url("").toString().trimEnd('/')
      val addonUrl = addonServer.url("").toString().trimEnd('/')
      val defs = encodeCatalogDefsJson(
        listOf(AddonCatalogDef(type = "movie", id = "cs_latest", name = "Latest"))
      )
      val fakeAddonDao = FakeAddonDao(
        listOf(
          InstalledAddonEntity(
            id = "org.cloudstream.bridge",
            manifestUrl = "$addonUrl/manifest.json",
            baseUrl = addonUrl,
            name = "CS Bridge",
            description = "Catalog + Meta",
            version = "1.0.0",
            logoUrl = null,
            resourcesCsv = "catalog,meta,stream",
            typesCsv = "movie,series",
            enabled = true,
            catalogsJson = defs
          )
        )
      )
      val repo = CineraRepository(
        protocolClient = StremioProtocolClient(OkHttpClient()),
        libraryDao = NoopLibraryDao,
        historyDao = NoopHistoryDao,
        addonDao = fakeAddonDao,
        recentStreamDao = NoopRecentDao,
        cinemetaBaseUrl = cinemetaUrl
      )

      val catalog = repo.discoverCatalog(
        type = MediaType.MOVIE,
        source = DiscoverSources.addonKey("org.cloudstream.bridge")
      ).getOrThrow()
      assertEquals(1, catalog.size)

      val detail = repo.loadDetail(MediaType.MOVIE, cncId).getOrThrow()
      assertEquals("CloudStream Movie", detail.title)
      assertEquals("Resolved from addon meta", detail.description)
      assertTrue(addonRequests.contains("/meta/movie/$encodedCncId.json"))
      assertFalse(cinemetaRequests.any { it.startsWith("/meta/") })
    } finally {
      cinemetaServer.shutdown()
      addonServer.shutdown()
    }
  }

  @Test
  fun `loadDetail resolves non-IMDb id via enabled meta addons even with cold catalog cache`() = runBlocking {
    val cncId = "cnc:Q29sZENhY2hl=="
    val encodedCncId = "cnc:Q29sZENhY2hl%3D%3D"
    val cinemetaRequests = mutableListOf<String>()

    val cinemetaServer = MockWebServer()
    cinemetaServer.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        cinemetaRequests.add(request.path.orEmpty())
        return MockResponse().setResponseCode(404)
      }
    }
    val addonServer = MockWebServer()
    addonServer.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        return if (path == "/meta/movie/$encodedCncId.json") {
          MockResponse().setBody(
            """
            {
              "meta": {
                "id": "$cncId",
                "type": "movie",
                "name": "Cold Cache Title",
                "description": "Loaded directly from meta addon"
              }
            }
            """.trimIndent()
          )
        } else {
          MockResponse().setResponseCode(404)
        }
      }
    }

    cinemetaServer.start()
    addonServer.start()
    try {
      val cinemetaUrl = cinemetaServer.url("").toString().trimEnd('/')
      val addonUrl = addonServer.url("").toString().trimEnd('/')
      val fakeAddonDao = FakeAddonDao(
        listOf(
          InstalledAddonEntity(
            id = "org.cloudstream.bridge",
            manifestUrl = "$addonUrl/manifest.json",
            baseUrl = addonUrl,
            name = "CS Bridge",
            description = "Catalog + Meta",
            version = "1.0.0",
            logoUrl = null,
            resourcesCsv = "catalog,meta",
            typesCsv = "movie",
            enabled = true,
            catalogsJson = null
          )
        )
      )
      val repo = CineraRepository(
        protocolClient = StremioProtocolClient(OkHttpClient()),
        libraryDao = NoopLibraryDao,
        historyDao = NoopHistoryDao,
        addonDao = fakeAddonDao,
        recentStreamDao = NoopRecentDao,
        cinemetaBaseUrl = cinemetaUrl
      )

      val detail = repo.loadDetail(MediaType.MOVIE, cncId).getOrThrow()
      assertEquals("Cold Cache Title", detail.title)
      assertTrue(cinemetaRequests.isEmpty())
    } finally {
      cinemetaServer.shutdown()
      addonServer.shutdown()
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
    override suspend fun insertAll(addons: List<InstalledAddonEntity>) {
      items.value = addons
    }
    override suspend fun clearAll() {
      items.value = emptyList()
    }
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
