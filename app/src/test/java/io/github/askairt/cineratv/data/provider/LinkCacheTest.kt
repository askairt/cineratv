package io.github.askairt.cineratv.data.provider

import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LinkCacheTest {

  private val now = 1_000_000L

  private fun key(
    provider: String = "VidCloud",
    title: String = "Dune",
    year: String = "2021",
    season: Int? = null,
    episode: Int? = null
  ) = LinkCache.key(provider, title, year, season, episode)

  private fun stream(url: String, provider: String = "VidCloud"): StreamSource = StreamSource(
    id = "$provider:$url",
    title = "1080p",
    description = "Extractor",
    addonName = provider,
    kind = StreamKind.DIRECT_HTTP,
    url = url,
    qualityBadge = "1080p",
    providerName = provider
  )

  @Before
  fun setUp() = LinkCache.clear()

  @After
  fun tearDown() = LinkCache.clear()

  @Test
  fun `a cached set is returned within the ttl`() {
    LinkCache.put(key(), "VidCloud", listOf(stream("https://cdn.example/a.mp4")), now = now)

    val entry = LinkCache.get(key(), now = now + LinkCache.TTL_MS - 1)

    assertNotNull(entry)
    assertEquals(1, entry!!.links.size)
    assertEquals("VidCloud", entry.providerName)
  }

  @Test
  fun `an entry expires after the ttl and is dropped`() {
    LinkCache.put(key(), "VidCloud", listOf(stream("https://cdn.example/a.mp4")), now = now)

    assertNull(LinkCache.get(key(), now = now + LinkCache.TTL_MS + 1))
    assertEquals(0, LinkCache.size())
  }

  @Test
  fun `keys normalise the title and separate episodes`() {
    assertEquals(
      LinkCache.key("VidCloud", "  DUNE  ", "2021-10-22", null, null),
      LinkCache.key("vidcloud", "dune", "2021", null, null)
    )
    assertNotEquals(key(season = 1, episode = 1), key(season = 1, episode = 2))
    assertNotEquals(key(provider = "A"), key(provider = "B"))
    assertNotEquals(key(year = "2021"), key(year = "1984"))
  }

  @Test
  fun `duplicate urls are collapsed when storing`() {
    LinkCache.put(
      key(),
      "VidCloud",
      listOf(
        stream("https://cdn.example/a.mp4"),
        stream("https://cdn.example/a.mp4"),
        stream("https://cdn.example/b.mp4")
      ),
      now = now
    )

    val links = LinkCache.get(key(), now = now)!!.links
    assertEquals(2, links.size)
    assertEquals(links.distinctBy { it.url }.size, links.size)
  }

  @Test
  fun `an empty result is not cached`() {
    LinkCache.put(key(), "VidCloud", emptyList(), now = now)

    assertNull(LinkCache.get(key(), now = now))
    assertEquals(0, LinkCache.size())
  }

  @Test
  fun `the cache is bounded and evicts the oldest entry`() {
    repeat(LinkCache.MAX_ENTRIES) { index ->
      LinkCache.put(
        key(title = "Title $index"),
        "VidCloud",
        listOf(stream("https://cdn.example/$index.mp4")),
        now = now + index
      )
    }
    assertEquals(LinkCache.MAX_ENTRIES, LinkCache.size())

    LinkCache.put(
      key(title = "Overflow"),
      "VidCloud",
      listOf(stream("https://cdn.example/overflow.mp4")),
      now = now + LinkCache.MAX_ENTRIES
    )

    assertTrue(LinkCache.size() <= LinkCache.MAX_ENTRIES)
    // The oldest title went first; the newest entries survived.
    assertNull(LinkCache.get(key(title = "Title 0"), now = now + LinkCache.MAX_ENTRIES))
    assertNotNull(LinkCache.get(key(title = "Overflow"), now = now + LinkCache.MAX_ENTRIES))
  }

  @Test
  fun `expired entries are pruned before evicting fresh ones`() {
    repeat(3) { index ->
      LinkCache.put(
        key(title = "Stale $index"),
        "VidCloud",
        listOf(stream("https://cdn.example/stale$index.mp4")),
        now = now
      )
    }
    // Fill the rest of the cache with fresh entries.
    repeat(LinkCache.MAX_ENTRIES - 3) { index ->
      LinkCache.put(
        key(title = "Fresh $index"),
        "VidCloud",
        listOf(stream("https://cdn.example/fresh$index.mp4")),
        now = now + LinkCache.TTL_MS
      )
    }

    LinkCache.put(
      key(title = "Newest"),
      "VidCloud",
      listOf(stream("https://cdn.example/newest.mp4")),
      now = now + LinkCache.TTL_MS + 1
    )

    // Pruning first removed the three stale entries, so every fresh entry is
    // still cached and nothing fresh was evicted to make room.
    assertNotNull(LinkCache.get(key(title = "Fresh 0"), now = now + LinkCache.TTL_MS + 1))
    assertNotNull(LinkCache.get(key(title = "Fresh ${LinkCache.MAX_ENTRIES - 4}"), now = now + LinkCache.TTL_MS + 1))
    assertNull(LinkCache.get(key(title = "Stale 0"), now = now + LinkCache.TTL_MS + 1))
  }

  @Test
  fun `invalidate drops one key and clear drops all`() {
    LinkCache.put(key(title = "Dune"), "VidCloud", listOf(stream("https://cdn.example/a.mp4")), now = now)
    LinkCache.put(key(title = "Alien"), "VidCloud", listOf(stream("https://cdn.example/b.mp4")), now = now)

    LinkCache.invalidate(key(title = "Dune"))

    assertNull(LinkCache.get(key(title = "Dune"), now = now))
    assertNotNull(LinkCache.get(key(title = "Alien"), now = now))

    LinkCache.clear()
    assertEquals(0, LinkCache.size())
  }

  @Test
  fun `concurrent writes leave one coherent entry per key`() {
    val threads = 8
    val pool = Executors.newFixedThreadPool(threads)
    val ready = CountDownLatch(threads)
    val start = CountDownLatch(1)
    val links = listOf(stream("https://cdn.example/a.mp4"), stream("https://cdn.example/b.mp4"))

    repeat(threads) {
      pool.execute {
        ready.countDown()
        start.await(5, TimeUnit.SECONDS)
        repeat(25) {
          LinkCache.put(key(), "VidCloud", links, now = now)
        }
      }
    }
    ready.await(5, TimeUnit.SECONDS)
    start.countDown()
    pool.shutdown()
    assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS))

    assertEquals(1, LinkCache.size())
    val entry = LinkCache.get(key(), now = now)
    assertNotNull(entry)
    // Dedupe happened under concurrency, so the entry never accumulated copies.
    assertEquals(2, entry!!.links.size)
  }
}