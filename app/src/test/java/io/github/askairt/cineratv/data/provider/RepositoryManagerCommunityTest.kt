package io.github.askairt.cineratv.data.provider

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lagradost.cloudstream3.plugins.RepositoryManager
import kotlinx.coroutines.runBlocking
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

/**
 * Covers the host-side community repository import added so the Setup Wizard's
 * CloudStream Refresh does not depend on MegaProvider's async coroutine.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RepositoryManagerCommunityTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private lateinit var server: MockWebServer

  @Before
  fun setUp() {
    context.getSharedPreferences("bitstream_repo_store", Context.MODE_PRIVATE)
      .edit().clear().commit()
    RepositoryManager.init(context)
    RepositoryManager.resetCommunityImportStateForTest()
    server = MockWebServer()
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
    RepositoryManager.resetCommunityImportStateForTest()
  }

  @Test
  fun `repos db array with url objects and plain strings is parsed and deduped`() {
    val raw = """
      [
        {"url": "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json", "verified": true},
        "https://raw.githubusercontent.com/self-similarity/MegaRepo/builds/repo.json",
        {"url": "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json"},
        {"url": "not-a-url"},
        {"url": ""},
        {"verified": true}
      ]
    """.trimIndent()

    val urls = RepositoryManager.parseCommunityRepoUrls(raw).getOrThrow()

    assertEquals(
      listOf(
        "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json",
        "https://raw.githubusercontent.com/self-similarity/MegaRepo/builds/repo.json"
      ),
      urls
    )
  }

  @Test
  fun `non-http entries and blank payloads are rejected`() {
    assertTrue(
      RepositoryManager.parseCommunityRepoUrls("""[{"url":"ftp://example/repo.json"}]""").getOrThrow().isEmpty()
    )
    assertTrue(RepositoryManager.parseCommunityRepoUrls("").isFailure)
    assertTrue(RepositoryManager.parseCommunityRepoUrls("{}").isFailure)
  }

  @Test
  fun `ensureCommunityRepositories imports repos, reads metadata and is idempotent`() = runBlocking {
    val dbUrl = server.url("/repos-db.json").toString().trimEnd('/')
    val repoUrl = server.url("/repo-a.json").toString().trimEnd('/')
    val repoBUrl = server.url("/repo-b.json").toString().trimEnd('/')

    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        return when (path) {
          "/repos-db.json" -> MockResponse().setBody(
            """[{"url":"$repoUrl","verified":true},{"url":"$repoBUrl"}]"""
          )
          "/repo-a.json" -> MockResponse().setBody(
            """{"name":"Repo A","description":"First repo","iconUrl":"https://a.example/icon.png","pluginLists":[]}"""
          )
          "/repo-b.json" -> MockResponse().setBody(
            """{"name":"Repo B","pluginLists":[]}"""
          )
          else -> MockResponse().setResponseCode(404)
        }
      }
    }

    val added = RepositoryManager.ensureCommunityRepositories(dbUrl = dbUrl)

    assertEquals(2, added)
    val repos = RepositoryManager.getRepositories()
    assertTrue(repos.any { it.url == repoUrl && it.name == "Repo A" && it.iconUrl == "https://a.example/icon.png" })
    assertTrue(repos.any { it.url == repoBUrl && it.name == "Repo B" })
    // The prebuilt Mega repository is always present too.
    assertTrue(repos.any { it.url == RepositoryManager.PREBUILT_REPOSITORIES.first().url })

    // Second call uses the in-memory guard and does not hit the network again.
    val requestsBefore = server.requestCount
    val second = RepositoryManager.ensureCommunityRepositories(dbUrl = dbUrl)
    assertEquals(0, second)
    assertEquals(requestsBefore, server.requestCount)
  }

  @Test
  fun `a failing index leaves the prebuilt repository available`() = runBlocking {
    val dbUrl = server.url("/repos-db.json").toString().trimEnd('/')
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setResponseCode(500)
    }

    val added = RepositoryManager.ensureCommunityRepositories(dbUrl = dbUrl)

    assertEquals(0, added)
    val repos = RepositoryManager.getRepositories()
    assertEquals(1, repos.size)
    assertEquals("Mega repository", repos.first().name)
    assertFalse(repos.any { it.url == dbUrl })
  }
}
