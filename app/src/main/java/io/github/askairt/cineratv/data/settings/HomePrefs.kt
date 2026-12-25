package io.github.askairt.cineratv.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HeroMode(val label: String) {
  TRENDING("Trending"),
  RANDOM("Random")
}

data class HomeSettings(
  val heroMode: HeroMode = HeroMode.TRENDING,
  val showTrending: Boolean = true,
  val showTopRated: Boolean = true,
  val showNewReleases: Boolean = true,
  val showGenreShelves: Boolean = true,
  val showKids: Boolean = true,
  val showOpenCinema: Boolean = true,
  val showPersonalized: Boolean = true,
  val hideWatched: Boolean = true,
  val autoPlayTrailers: Boolean = true,
  val showAddonCatalogs: Boolean = true,
  val replaceCinemetaCatalogs: Boolean = false
)

/**
 * Which Cinemeta shelves appear on Home and how the hero banner chooses its
 * title. Persisted and exposed as state so the Home screen reloads immediately
 * when Settings changes a toggle.
 */
object HomePrefs {
  internal const val PREFS_NAME = "cinera_home_prefs"
  private const val KEY_HERO_MODE = "hero_mode"
  private const val KEY_TRENDING = "show_trending"
  private const val KEY_TOP_RATED = "show_top_rated"
  private const val KEY_NEW_RELEASES = "show_new_releases"
  private const val KEY_GENRE_SHELVES = "show_genre_shelves"
  private const val KEY_KIDS = "show_kids"
  private const val KEY_OPEN_CINEMA = "show_open_cinema"
  private const val KEY_PERSONALIZED = "show_personalized"
  private const val KEY_HIDE_WATCHED = "hide_watched"
  private const val KEY_AUTO_PLAY_TRAILERS = "auto_play_trailers"
  private const val KEY_SHOW_ADDON_CATALOGS = "show_addon_catalogs"
  private const val KEY_REPLACE_CINEMETA = "replace_cinemeta_catalogs"

  private var appContext: Context? = null
  private val _settings = MutableStateFlow(HomeSettings())
  val settings: StateFlow<HomeSettings> = _settings.asStateFlow()

  fun attach(context: Context) {
    appContext = context.applicationContext
    val store = prefs() ?: return
    _settings.value = HomeSettings(
      heroMode = HeroMode.entries.firstOrNull {
        it.name == store.getString(KEY_HERO_MODE, null)
      } ?: HeroMode.TRENDING,
      showTrending = store.getBoolean(KEY_TRENDING, true),
      showTopRated = store.getBoolean(KEY_TOP_RATED, true),
      showNewReleases = store.getBoolean(KEY_NEW_RELEASES, true),
      showGenreShelves = store.getBoolean(KEY_GENRE_SHELVES, true),
      showKids = store.getBoolean(KEY_KIDS, true),
      showOpenCinema = store.getBoolean(KEY_OPEN_CINEMA, true),
      showPersonalized = store.getBoolean(KEY_PERSONALIZED, true),
      hideWatched = store.getBoolean(KEY_HIDE_WATCHED, true),
      autoPlayTrailers = store.getBoolean(KEY_AUTO_PLAY_TRAILERS, true),
      showAddonCatalogs = store.getBoolean(KEY_SHOW_ADDON_CATALOGS, true),
      replaceCinemetaCatalogs = store.getBoolean(KEY_REPLACE_CINEMETA, false)
    )
  }

  fun setHeroMode(mode: HeroMode) {
    update { it.copy(heroMode = mode) }
  }

  fun setShowTrending(show: Boolean) {
    update { it.copy(showTrending = show) }
  }

  fun setShowTopRated(show: Boolean) {
    update { it.copy(showTopRated = show) }
  }

  fun setShowNewReleases(show: Boolean) {
    update { it.copy(showNewReleases = show) }
  }

  fun setShowGenreShelves(show: Boolean) {
    update { it.copy(showGenreShelves = show) }
  }

  fun setShowKids(show: Boolean) {
    update { it.copy(showKids = show) }
  }

  fun setShowOpenCinema(show: Boolean) {
    update { it.copy(showOpenCinema = show) }
  }

  fun setShowPersonalized(show: Boolean) {
    update { it.copy(showPersonalized = show) }
  }

  fun setHideWatched(hide: Boolean) {
    update { it.copy(hideWatched = hide) }
  }

  fun setAutoPlayTrailers(enabled: Boolean) {
    update { it.copy(autoPlayTrailers = enabled) }
  }

  fun setShowAddonCatalogs(show: Boolean) {
    update { it.copy(showAddonCatalogs = show) }
  }

  fun setReplaceCinemetaCatalogs(replace: Boolean) {
    update { it.copy(replaceCinemetaCatalogs = replace) }
  }

  private fun update(transform: (HomeSettings) -> HomeSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    prefs()?.edit()
      ?.putString(KEY_HERO_MODE, next.heroMode.name)
      ?.putBoolean(KEY_TRENDING, next.showTrending)
      ?.putBoolean(KEY_TOP_RATED, next.showTopRated)
      ?.putBoolean(KEY_NEW_RELEASES, next.showNewReleases)
      ?.putBoolean(KEY_GENRE_SHELVES, next.showGenreShelves)
      ?.putBoolean(KEY_KIDS, next.showKids)
      ?.putBoolean(KEY_OPEN_CINEMA, next.showOpenCinema)
      ?.putBoolean(KEY_PERSONALIZED, next.showPersonalized)
      ?.putBoolean(KEY_HIDE_WATCHED, next.hideWatched)
      ?.putBoolean(KEY_AUTO_PLAY_TRAILERS, next.autoPlayTrailers)
      ?.putBoolean(KEY_SHOW_ADDON_CATALOGS, next.showAddonCatalogs)
      ?.putBoolean(KEY_REPLACE_CINEMETA, next.replaceCinemetaCatalogs)
      ?.apply()
  }

  private fun prefs() =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
