package io.github.askairt.cineratv.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsPlaylistRewriterTest {

  private val base = "http://192.168.1.10:4567/c/token"

  @Test
  fun masterPlaylistUsesPhoneUrlsForVariantsAndSubtitles() {
    val store = HlsResourceStore()
    val rewriter = HlsPlaylistRewriter(base, store)
    val playlist = """
      #EXTM3U
      #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1280x720
      video/720.m3u8?token=a&b=c
      #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",URI="subs/en.m3u8"
    """.trimIndent()

    val rewritten = rewriter.rewrite(
      "https://cdn.example.com/show/master.m3u8",
      playlist
    )

    assertFalse(rewritten.contains("cdn.example.com"))
    val ids = ids(rewritten)
    assertEquals(2, ids.size)
    val resources = ids.map { store.get(it)!! }
    assertTrue(resources.any {
      it.url == "https://cdn.example.com/show/video/720.m3u8?token=a&b=c" &&
        it.kind == HlsResourceKind.PLAYLIST
    })
    assertTrue(resources.any {
      it.url == "https://cdn.example.com/show/subs/en.m3u8" &&
        it.kind == HlsResourceKind.PLAYLIST
    })
  }

  @Test
  fun mediaPlaylistRewritesSegmentsKeysAndInitMaps() {
    val store = HlsResourceStore()
    val rewriter = HlsPlaylistRewriter(base, store)
    val playlist = """
      #EXTM3U
      #EXT-X-VERSION:7
      #EXT-X-KEY:METHOD=AES-128,URI="keys/k1.key"
      #EXT-X-MAP:URI="init.mp4",BYTERANGE="100@0"
      #EXTINF:4.0,
      seg-1.m4s?x=1
      #EXTINF:4.0,
      /absolute/seg-2.m4s
      #EXT-X-ENDLIST
    """.trimIndent()

    val rewritten = rewriter.rewrite(
      "https://cdn.example.com/show/720/index.m3u8",
      playlist
    )

    assertFalse(rewritten.contains("cdn.example.com"))
    assertTrue(rewritten.contains("#EXT-X-KEY:METHOD=AES-128,URI=\"$base/hls/"))
    assertTrue(rewritten.contains("#EXT-X-MAP:URI=\"$base/hls/"))
    val resources = ids(rewritten).map { store.get(it)!! }
    assertTrue(resources.any {
      it.url == "https://cdn.example.com/show/720/keys/k1.key" &&
        it.kind == HlsResourceKind.KEY
    })
    assertTrue(resources.any {
      it.url == "https://cdn.example.com/show/720/init.mp4" &&
        it.kind == HlsResourceKind.INIT
    })
    assertTrue(resources.any {
      it.url == "https://cdn.example.com/show/720/seg-1.m4s?x=1" &&
        it.kind == HlsResourceKind.SEGMENT
    })
    assertTrue(resources.any {
      it.url == "https://cdn.example.com/absolute/seg-2.m4s" &&
        it.kind == HlsResourceKind.SEGMENT
    })
  }

  @Test
  fun dataUrisAreLeftAlone() {
    val store = HlsResourceStore()
    val rewriter = HlsPlaylistRewriter(base, store)
    val playlist = """
      #EXTM3U
      #EXT-X-KEY:METHOD=AES-128,URI="data:text/plain;base64,AAAA"
      #EXTINF:4.0,
      seg.ts
    """.trimIndent()

    val rewritten = rewriter.rewrite("https://cdn.example.com/index.m3u8", playlist)

    assertTrue(rewritten.contains("URI=\"data:text/plain;base64,AAAA\""))
    assertEquals(1, ids(rewritten).size)
  }

  private fun ids(text: String): List<String> =
    Regex("""${Regex.escape(base)}/hls/([0-9a-f]+)""")
      .findAll(text)
      .map { it.groupValues[1] }
      .toList()
}
