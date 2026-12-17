package io.github.askairt.cineratv.data.stream

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreamPrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs() =
    context.getSharedPreferences(StreamPrefs.PREFS_NAME, Context.MODE_PRIVATE)

  @Before
  fun setUp() {
    // Start each test from empty storage, including the one-shot migration flag.
    prefs().edit().clear().commit()
    StreamPrefs.attach(context)
    StreamPrefs.setAllowedQualities(emptySet())
    StreamPrefs.setMaxPerQuality(0)
  }

  @After
  fun tearDown() {
    StreamPrefs.setAllowedQualities(emptySet())
  }

  @Test
  fun `the unified allow-list defaults to no restriction`() {
    assertNull(StreamPrefs.allowedQualities())
    assertEquals(StreamPrefs.ALL_QUALITIES.toSet(), StreamPrefs.effectiveAllowedQualities())
  }

  @Test
  fun `the unified list covers quality labels from both source families`() {
    assertTrue("4K" in StreamPrefs.ALL_QUALITIES)
    assertTrue("HLS" in StreamPrefs.ALL_QUALITIES)
    assertTrue("1440p" in StreamPrefs.ALL_QUALITIES)
    assertTrue("144p" in StreamPrefs.ALL_QUALITIES)
  }

  @Test
  fun `toggling a quality round-trips through storage`() {
    StreamPrefs.setAllowedQualities(StreamPrefs.ALL_QUALITIES.toSet())
    StreamPrefs.toggleQuality("480p", enabled = false)
    StreamPrefs.toggleQuality("1440p", enabled = false)

    assertEquals(
      StreamPrefs.ALL_QUALITIES.toSet() - setOf("480p", "1440p"),
      StreamPrefs.allowedQualities()
    )

    StreamPrefs.toggleQuality("480p", enabled = true)
    assertEquals(
      StreamPrefs.ALL_QUALITIES.toSet() - setOf("1440p"),
      StreamPrefs.allowedQualities()
    )
  }

  @Test
  fun `the retired provider blacklist is folded into the unified allow-list`() {
    prefs().edit()
      .clear()
      .putStringSet(
        StreamPrefs.LEGACY_KEY_EXCLUDED_PROVIDER_QUALITIES,
        setOf("480p", "1080p")
      )
      .commit()

    StreamPrefs.attach(context)

    // No explicit allow-list used to mean "all"; removing the blacklisted entries
    // preserves exactly what the user had chosen to see.
    assertEquals(
      StreamPrefs.ALL_QUALITIES.toSet() - setOf("480p", "1080p"),
      StreamPrefs.allowedQualities()
    )
    assertNull(
      prefs().getStringSet(StreamPrefs.LEGACY_KEY_EXCLUDED_PROVIDER_QUALITIES, null)
    )
  }

  @Test
  fun `migration keeps old exclusions and adds the new provider-only labels`() {
    prefs().edit()
      .clear()
      .putStringSet(StreamPrefs.KEY_QUALITIES, setOf("4K", "1080p", "480p"))
      .putStringSet(StreamPrefs.LEGACY_KEY_EXCLUDED_PROVIDER_QUALITIES, setOf("480p"))
      .commit()

    StreamPrefs.attach(context)

    // The old build could not offer 1440p/360p/240p/144p, so those are added;
    // 720p/HLS/HD were available then and are still deliberately off.
    assertEquals(
      setOf("4K", "1080p", "1440p", "360p", "240p", "144p"),
      StreamPrefs.allowedQualities()
    )
  }

  @Test
  fun `migration runs once and does not re-enable a later choice`() {
    prefs().edit()
      .clear()
      .putStringSet(StreamPrefs.KEY_QUALITIES, setOf("4K", "1080p"))
      .commit()
    StreamPrefs.attach(context)

    // Simulate the user disabling a provider-only quality after upgrading.
    StreamPrefs.setAllowedQualities(StreamPrefs.ALL_QUALITIES.toSet() - "360p")
    StreamPrefs.attach(context)

    assertEquals(
      StreamPrefs.ALL_QUALITIES.toSet() - "360p",
      StreamPrefs.allowedQualities()
    )
  }
}