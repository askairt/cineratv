package io.github.askairt.cineratv.ui.viewmodel

import android.content.Context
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
import io.github.askairt.cineratv.player.TorrentStreamEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnlineAddonCatalogViewModelTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val testDispatcher = StandardTestDispatcher()
  private lateinit var server: MockWebServer

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    server = MockWebServer()
    server.start()
  }

  @After
  fun tearDown() {
    runCatching { server.shutdown() }
    Dispatchers.resetMain()
  }

  private fun createViewModel(catalogUrl: String): AddonsAndMagnetViewModel {
    val repository = CineraRepository(
      protocolClient = StremioProtocolClient(
        okHttpClient = OkHttpClient(),
        stremioAddonsCatalogUrl = catalogUrl
      ),
      libraryDao = EmptyLibraryDao,
      historyDao = EmptyHistoryDao,
      addonDao = EmptyAddonDao,
      recentStreamDao = EmptyRecentDao
    )
    return AddonsAndMagnetViewModel(
      repository = repository,
      torrentEngine = TorrentStreamEngine(context),
      appContext = context
    )
  }

  /**
   * The repository switches to Dispatchers.IO for the HTTP call, so virtual
   * time alone cannot know when the response landed. Pump the main dispatcher
   * while waiting for the load to settle.
   */
  private fun awaitCatalogSettled(
    vm: AddonsAndMagnetViewModel,
    timeoutMs: Long = 10_000L,
    condition: () -> Boolean
  ) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!condition() && System.currentTimeMillis() < deadline) {
      testDispatcher.scheduler.runCurrent()
      Thread.sleep(10)
    }
    testDispatcher.scheduler.runCurrent()
  }

  @Test
  fun `loadOnlineAddonCatalog populates items and exposes query and category controls`() = runTest {
    server.enqueue(
      MockResponse().setBody(
        """
        {"addons":[
          {"transportUrl":"https://a.example/manifest.json","manifest":{"name":"Alpha Streams","description":"Fast streams","resources":["stream"]}},
          {"transportUrl":"https://b.example/manifest.json","manifest":{"name":"Beta Subs","description":"Subtitles","resources":["subtitles"]}},
          {"transportUrl":"https://c.example/manifest.json","manifest":{"name":"Gamma Catalog","description":"Catalogs","resources":["catalog"]}}
        ]}
        """.trimIndent()
      )
    )
    val vm = createViewModel(server.url("/catalog.json").toString())
    assertTrue(vm.uiState.value.onlineCatalogItems.isEmpty())

    vm.loadOnlineAddonCatalog()
    awaitCatalogSettled(vm) { !vm.uiState.value.isLoadingOnlineCatalog && vm.uiState.value.onlineCatalogMessage != null }

    val loaded = vm.uiState.value
    assertFalse(loaded.isLoadingOnlineCatalog)
    assertEquals(3, loaded.onlineCatalogItems.size)
    assertEquals(
      listOf("Streams", "Subtitles", "Catalogs"),
      loaded.onlineCatalogItems.map { it.category }
    )
    assertEquals("Loaded 3 addon(s) from stremio-addons.net", loaded.onlineCatalogMessage)
    assertFalse(loaded.onlineCatalogError)

    vm.updateOnlineCatalogQuery("alpha")
    assertEquals("alpha", vm.uiState.value.onlineCatalogQuery)
    vm.setOnlineCatalogCategory("Subtitles")
    assertEquals("Subtitles", vm.uiState.value.onlineCatalogCategory)
    vm.setOnlineCatalogType("series")
    assertEquals("series", vm.uiState.value.onlineCatalogType)
  }

  @Test
  fun `a failed catalog fetch reports an error and keeps items empty`() = runTest {
    server.enqueue(MockResponse().setResponseCode(500))
    val vm = createViewModel(server.url("/catalog.json").toString())

    vm.loadOnlineAddonCatalog()
    awaitCatalogSettled(vm) { !vm.uiState.value.isLoadingOnlineCatalog && vm.uiState.value.onlineCatalogMessage != null }

    val state = vm.uiState.value
    assertFalse(state.isLoadingOnlineCatalog)
    assertTrue(state.onlineCatalogItems.isEmpty())
    assertTrue(state.onlineCatalogError)
    assertTrue(state.onlineCatalogMessage.orEmpty().startsWith("Could not load stremio-addons.net catalog"))
  }

  @Test
  fun `a second load without force reuses the already loaded catalogue`() = runTest {
    server.enqueue(
      MockResponse().setBody(
        """{"addons":[{"transportUrl":"https://a.example/manifest.json","manifest":{"name":"Alpha Streams"}}]}"""
      )
    )
    val vm = createViewModel(server.url("/catalog.json").toString())

    vm.loadOnlineAddonCatalog()
    awaitCatalogSettled(vm) { !vm.uiState.value.isLoadingOnlineCatalog && vm.uiState.value.onlineCatalogItems.isNotEmpty() }
    assertEquals(1, server.requestCount)

    vm.loadOnlineAddonCatalog()
    repeat(5) {
      testDispatcher.scheduler.runCurrent()
      Thread.sleep(10)
    }
    assertEquals(1, server.requestCount)

    server.enqueue(
      MockResponse().setBody(
        """{"addons":[{"transportUrl":"https://b.example/manifest.json","manifest":{"name":"Beta Streams"}}]}"""
      )
    )
    vm.loadOnlineAddonCatalog(force = true)
    awaitCatalogSettled(vm) {
      server.requestCount >= 2 &&
        !vm.uiState.value.isLoadingOnlineCatalog &&
        vm.uiState.value.onlineCatalogItems.isNotEmpty()
    }
    assertEquals(2, server.requestCount)
  }

  @Test
  fun `paging shows more items on demand`() = runTest {
    val entries = (1..60).joinToString(",") { i ->
      """{"transportUrl":"https://a$i.example/manifest.json","manifest":{"name":"Addon $i","resources":["stream"]}}"""
    }
    server.enqueue(MockResponse().setBody("""{"addons":[$entries]}"""))
    val vm = createViewModel(server.url("/catalog.json").toString())

    vm.loadOnlineAddonCatalog()
    advanceUntilIdle()
    assertEquals(40, vm.uiState.value.onlineCatalogPageSize)

    vm.showMoreOnlineCatalog()
    assertEquals(80, vm.uiState.value.onlineCatalogPageSize)

    vm.updateOnlineCatalogQuery("addon")
    // A new filter resets paging to the first window.
    assertEquals(40, vm.uiState.value.onlineCatalogPageSize)
  }
}

private object EmptyLibraryDao : LibraryDao {
  override fun observeLibrary(): Flow<List<LibraryItemEntity>> = flowOf(emptyList())
  override fun observeIsInLibrary(id: String): Flow<Boolean> = flowOf(false)
  override suspend fun getAll(): List<LibraryItemEntity> = emptyList()
  override suspend fun upsert(item: LibraryItemEntity) = Unit
  override suspend fun deleteById(id: String) = Unit
  override suspend fun insertAll(items: List<LibraryItemEntity>) = Unit
  override suspend fun clearAll() = Unit
}

private object EmptyHistoryDao : WatchHistoryDao {
  override fun observeContinueWatching(): Flow<List<WatchHistoryEntity>> = flowOf(emptyList())
  override suspend fun getByKey(key: String): WatchHistoryEntity? = null
  override suspend fun getAll(): List<WatchHistoryEntity> = emptyList()
  override suspend fun upsert(entry: WatchHistoryEntity) = Unit
  override suspend fun deleteByKey(key: String) = Unit
  override suspend fun insertAll(entries: List<WatchHistoryEntity>) = Unit
  override suspend fun clearAll() = Unit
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

private object EmptyRecentDao : RecentStreamDao {
  override fun observeRecentStreams(): Flow<List<RecentStreamEntity>> = flowOf(emptyList())
  override suspend fun insert(entry: RecentStreamEntity) = Unit
  override suspend fun deleteByUri(uri: String) = Unit
  override suspend fun deleteById(id: Long) = Unit
  override suspend fun getAll(): List<RecentStreamEntity> = emptyList()
  override suspend fun insertAll(entries: List<RecentStreamEntity>) = Unit
  override suspend fun clearAll() = Unit
}
