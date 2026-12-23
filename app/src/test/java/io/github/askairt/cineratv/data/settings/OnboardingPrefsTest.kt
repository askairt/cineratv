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
class OnboardingPrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs() =
    context.getSharedPreferences(OnboardingPrefs.PREFS_NAME, Context.MODE_PRIVATE)

  @Before
  fun setUp() {
    prefs().edit().clear().commit()
    OnboardingPrefs.attach(context)
  }

  @Test
  fun `defaults to not completed`() {
    assertFalse(OnboardingPrefs.isCompleted.value)
    assertFalse(prefs().getBoolean(OnboardingPrefs.KEY_COMPLETED, false))
  }

  @Test
  fun `markCompleted flips the flow and round-trips through disk`() {
    OnboardingPrefs.markCompleted()
    assertTrue(OnboardingPrefs.isCompleted.value)

    // Simulate a process restart: only disk survives.
    OnboardingPrefs.attach(context)
    assertTrue(OnboardingPrefs.isCompleted.value)
    assertTrue(prefs().getBoolean(OnboardingPrefs.KEY_COMPLETED, false))
  }

  @Test
  fun `reset reopens onboarding and persists`() {
    OnboardingPrefs.markCompleted()
    OnboardingPrefs.reset()
    assertFalse(OnboardingPrefs.isCompleted.value)

    OnboardingPrefs.attach(context)
    assertFalse(OnboardingPrefs.isCompleted.value)
  }

  @Test
  fun `attach reads a value written directly to disk`() {
    prefs().edit().putBoolean(OnboardingPrefs.KEY_COMPLETED, true).commit()
    OnboardingPrefs.attach(context)
    assertTrue(OnboardingPrefs.isCompleted.value)
  }
}
