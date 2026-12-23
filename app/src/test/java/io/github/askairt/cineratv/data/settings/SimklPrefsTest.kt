package io.github.askairt.cineratv.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
class SimklPrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Before
  fun setUp() {
    context.getSharedPreferences(SimklPrefs.PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
    SimklPrefs.attach(context)
  }

  @Test
  fun `defaults start disconnected with auto-sync enabled`() {
    val s = SimklPrefs.settings.value
    assertFalse(s.isConnected)
    assertTrue(s.autoSyncEnabled)
    assertEquals("", s.accessToken)
    assertEquals(0L, s.lastSyncedAtMs)
  }

  @Test
  fun `saveAuth, recordSync, and autoSync round-trip across attach`() {
    SimklPrefs.setClientId("  my-client-id  ")
    SimklPrefs.saveAuth("tok_abc", "ref_xyz", "cinephile")
    SimklPrefs.setAutoSync(false)
    SimklPrefs.recordSync("Pulled 2 watchlist, 1 watched")

    SimklPrefs.attach(context)
    val s = SimklPrefs.settings.value
    assertTrue(s.isConnected)
    assertEquals("my-client-id", s.clientId)
    assertEquals("tok_abc", s.accessToken)
    assertEquals("ref_xyz", s.refreshToken)
    assertEquals("cinephile", s.accountName)
    assertFalse(s.autoSyncEnabled)
    assertTrue(s.lastSyncedAtMs > 0L)
    assertEquals("Pulled 2 watchlist, 1 watched", s.lastSyncSummary)
  }

  @Test
  fun `disconnect clears tokens but preserves clientId and autoSync`() {
    SimklPrefs.setClientId("client-keep")
    SimklPrefs.saveAuth("tok_abc", "ref_xyz", "alice")
    SimklPrefs.setAutoSync(false)
    SimklPrefs.recordSync("Synced")

    SimklPrefs.disconnect()
    SimklPrefs.attach(context)

    val s = SimklPrefs.settings.value
    assertFalse(s.isConnected)
    assertEquals("client-keep", s.clientId)
    assertFalse(s.autoSyncEnabled)
    assertEquals("", s.accessToken)
    assertEquals("", s.refreshToken)
    assertEquals("", s.accountName)
    assertEquals(0L, s.lastSyncedAtMs)
    assertEquals("", s.lastSyncSummary)
  }
}
