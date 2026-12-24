package io.github.askairt.cineratv.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KidsModePrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Before
  fun setUp() {
    context.getSharedPreferences(KidsModePrefs.PREFS_NAME, Context.MODE_PRIVATE)
      .edit().clear().commit()
    KidsModePrefs.attach(context)
  }

  @Test
  fun `defaults are off with no pin`() {
    val settings = KidsModePrefs.settings.value
    assertFalse(settings.enabled)
    assertFalse(settings.hasPin)
    assertFalse(settings.startInKidsMode)
  }

  @Test
  fun `a pin must be four digits and verifies only when correct`() {
    assertFalse(KidsModePrefs.setPin("12"))
    assertFalse(KidsModePrefs.setPin("12ab"))
    assertTrue(KidsModePrefs.setPin("1234"))
    assertTrue(KidsModePrefs.hasPin)
    assertTrue(KidsModePrefs.verifyPin("1234"))
    assertFalse(KidsModePrefs.verifyPin("4321"))
  }

  @Test
  fun `kids mode cannot be enabled without a pin`() {
    assertFalse(KidsModePrefs.setEnabled(true))
    assertFalse(KidsModePrefs.isEnabled)
    assertTrue(KidsModePrefs.setPin("1234"))
    assertTrue(KidsModePrefs.setEnabled(true))
    assertTrue(KidsModePrefs.isEnabled)
    assertTrue(KidsModePrefs.setEnabled(false))
    assertFalse(KidsModePrefs.isEnabled)
  }

  @Test
  fun `enabled state and start option survive a restart`() {
    KidsModePrefs.setPin("1234")
    KidsModePrefs.setEnabled(true)
    KidsModePrefs.setStartInKidsMode(true)

    KidsModePrefs.attach(context)

    val settings = KidsModePrefs.settings.value
    assertTrue(settings.enabled)
    assertTrue(settings.hasPin)
    assertTrue(settings.startInKidsMode)
    assertTrue(KidsModePrefs.verifyPin("1234"))
  }

  @Test
  fun `start in kids mode cannot be enabled without a pin`() {
    assertFalse(KidsModePrefs.setStartInKidsMode(true))
    assertFalse(KidsModePrefs.settings.value.startInKidsMode)
  }
}
