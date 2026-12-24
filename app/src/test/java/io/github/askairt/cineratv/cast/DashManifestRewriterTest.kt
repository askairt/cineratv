package io.github.askairt.cineratv.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashManifestRewriterTest {

  private val base = "http://192.168.1.10:4321/c/token"
  private val store = DashResourceStore()
  private val rewriter = DashManifestRewriter(base, store)

  @Test
  fun `relative urls are left for the media server path resolver`() {
    val manifest = """<MPD><BaseURL>video/</BaseURL><SegmentTemplate media="seg-${'$'}Number${'$'}.m4s"/></MPD>"""
    val rewritten = rewriter.rewrite(manifest)
    assertTrue(rewritten.contains("<BaseURL>video/</BaseURL>"))
    assertTrue(rewritten.contains("""media="seg-${'$'}Number${'$'}.m4s""""))
  }

  @Test
  fun `absolute directory and file urls are localized`() {
    val manifest = """
      <MPD>
        <BaseURL>https://cdn.example/root/</BaseURL>
        <Representation>
          <SegmentBase><Initialization sourceURL="https://cdn.example/root/init.mp4"/></SegmentBase>
        </Representation>
      </MPD>
    """.trimIndent()
    val rewritten = rewriter.rewrite(manifest)
    assertFalse(rewritten.contains("https://cdn.example"))
    assertTrue(rewritten.contains("/c/token/dash-abs/"))
    assertTrue(rewritten.contains("/c/token/dash-file/"))
  }

  @Test
  fun `absolute template is localized and reconstructs placeholders`() {
    val template = "https://cdn.example/root/abs-\$RepresentationID\$-\$Number\$.m4s?token=a&amp;b=1"
    val manifest = """<MPD><SegmentTemplate media="$template"/></MPD>"""
    val rewritten = rewriter.rewrite(manifest)
    assertFalse(rewritten.contains("https://cdn.example"))
    val localUrl = Regex("""http://192\.168\.1\.10:4321/c/token/dash-tpl/[0-9a-f]+/\S+""")
      .find(rewritten)?.value
      ?: error("no template URL rewritten")
    assertTrue(localUrl.contains("\$RepresentationID\$-"))
    assertTrue(localUrl.contains("\$Number\$.m4s?token=a&amp;b=1"))
    val id = localUrl.substringAfter("/dash-tpl/").substringBefore('/')
    val resource = store.get(id)
    assertEquals(
      "https://cdn.example/root/abs-1080-5.m4s?token=a&b=1",
      rewriter.resolveTemplate(resource!!.url, "1080-5.m4s?token=a&b=1")
    )
  }

  @Test
  fun `template tail that does not match returns null`() {
    val template = "https://cdn.example/root/abs-\$Number\$.m4s"
    assertEquals(null, rewriter.resolveTemplate(template, "nope.bin"))
  }
}
