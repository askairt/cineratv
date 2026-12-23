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
class HomePrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs() =
    context.getSharedPreferences(HomePrefs.PREFS_NAME, Context.MODE_PRIVATE)

  @Before
  fun setUp() {
    prefs().edit().clear().commit()
    HomePrefs.attach(context)
  }

  @Test
  fun `defaults enable every shelf and trending hero`() {
    val settings = HomePrefs.settings.value
    assertEquals(HeroMode.TRENDING, settings.heroMode)
    assertTrue(settings.showTrending)
    assertTrue(settings.showTopRated)
    assertTrue(settings.showNewReleases)
    assertTrue(settings.showGenreShelves)
    assertTrue(settings.showKids)
    assertTrue(settings.showOpenCinema)
    assertTrue(settings.showPersonalized)
    assertTrue(settings.hideWatched)
    assertTrue(settings.autoPlayTrailers)
  }

  @Test
  fun `shelf toggles and hero mode round-trip through shared preferences`() {
    HomePrefs.setHeroMode(HeroMode.RANDOM)
    HomePrefs.setShowTrending(false)
    HomePrefs.setShowTopRated(false)
    HomePrefs.setShowNewReleases(false)
    HomePrefs.setShowGenreShelves(false)
    HomePrefs.setShowKids(false)
    HomePrefs.setShowOpenCinema(false)
    HomePrefs.setShowPersonalized(false)
    HomePrefs.setHideWatched(false)
    HomePrefs.setAutoPlayTrailers(false)

    // Simulate a process restart: only disk survives.
    HomePrefs.attach(context)

    val settings = HomePrefs.settings.value
    assertEquals(HeroMode.RANDOM, settings.heroMode)
    assertFalse(settings.showTrending)
    assertFalse(settings.showTopRated)
    assertFalse(settings.showNewReleases)
    assertFalse(settings.showGenreShelves)
    assertFalse(settings.showKids)
    assertFalse(settings.showOpenCinema)
    assertFalse(settings.showPersonalized)
    assertFalse(settings.hideWatched)
    assertFalse(settings.autoPlayTrailers)
  }

  @Test
  fun `auto-play trailers round-trips through shared preferences`() {
    HomePrefs.setAutoPlayTrailers(false)
    HomePrefs.attach(context)
    assertFalse(HomePrefs.settings.value.autoPlayTrailers)

    HomePrefs.setAutoPlayTrailers(true)
    HomePrefs.attach(context)
    assertTrue(HomePrefs.settings.value.autoPlayTrailers)
  }

  @Test
  fun `unknown stored hero mode falls back to trending`() {
    prefs().edit().putString("hero_mode", "SHUFFLED").commit()
    HomePrefs.attach(context)
    assertEquals(HeroMode.TRENDING, HomePrefs.settings.value.heroMode)
  }
}
