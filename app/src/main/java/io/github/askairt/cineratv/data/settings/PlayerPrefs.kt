package io.github.askairt.cineratv.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Preferred audio track language when a title starts playing.
 *
 * [AUTO] leaves the choice to ExoPlayer / the device locale; every other entry
 * carries the ISO-639 code passed to
 * `TrackSelectionParameters.Builder.setPreferredAudioLanguage`.
 */
enum class AudioLanguageOption(val label: String, val code: String?) {
  AUTO("Auto / Device Default", null),
  ENGLISH("English", "en"),
  INDONESIAN("Indonesian", "id"),
  JAPANESE("Japanese", "ja"),
  KOREAN("Korean", "ko"),
  SPANISH("Spanish", "es"),
  FRENCH("French", "fr"),
  GERMAN("German", "de"),
  CHINESE("Chinese", "zh"),
  HINDI("Hindi", "hi");

  companion object {
    fun fromName(name: String?): AudioLanguageOption =
      entries.firstOrNull { it.name == name } ?: AUTO
  }
}

/**
 * Preferred subtitle behaviour when a title starts playing.
 *
 * [OFF] keeps embedded container subtitles disabled (the long-standing Cinera
 * default) unless the user explicitly picks an online subtitle. [AUTO] lets
 * ExoPlayer choose from the device language. A concrete language sets
 * `preferredTextLanguage` so a matching embedded track is selected.
 */
enum class SubtitleLanguageOption(val label: String, val code: String?) {
  OFF("Off", "off"),
  AUTO("Auto / Device Default", null),
  ENGLISH("English", "en"),
  INDONESIAN("Indonesian", "id"),
  JAPANESE("Japanese", "ja"),
  KOREAN("Korean", "ko"),
  SPANISH("Spanish", "es"),
  FRENCH("French", "fr"),
  GERMAN("German", "de"),
  CHINESE("Chinese", "zh"),
  ARABIC("Arabic", "ar");

  companion object {
    fun fromName(name: String?): SubtitleLanguageOption =
      entries.firstOrNull { it.name == name } ?: OFF
  }
}

data class PlayerLanguageSettings(
  val audioLanguage: String = AudioLanguageOption.AUTO.name,
  val subtitleLanguage: String = SubtitleLanguageOption.OFF.name
) {
  val audioOption: AudioLanguageOption get() = AudioLanguageOption.fromName(audioLanguage)
  val subtitleOption: SubtitleLanguageOption get() = SubtitleLanguageOption.fromName(subtitleLanguage)

  /** ISO-639 code for ExoPlayer, or null for Auto (device default). */
  val audioCode: String? get() = audioOption.code

  /**
   * "off" disables text tracks, null lets ExoPlayer follow the device locale,
   * anything else is the ISO-639 code to prefer.
   */
  val subtitleCode: String? get() = subtitleOption.code
}

/**
 * Persisted default audio and subtitle language choices, exposed as state so
 * the Settings screen and the player stay in step without a restart.
 */
object PlayerPrefs {
  internal const val PREFS_NAME = "cinera_player_prefs"
  private const val KEY_AUDIO_LANGUAGE = "default_audio_language"
  private const val KEY_SUBTITLE_LANGUAGE = "default_subtitle_language"

  const val SUBTITLE_OFF_CODE = "off"

  private var appContext: Context? = null
  private val _settings = MutableStateFlow(PlayerLanguageSettings())
  val settings: StateFlow<PlayerLanguageSettings> = _settings.asStateFlow()

  fun attach(context: Context) {
    appContext = context.applicationContext
    val store = prefs() ?: return
    _settings.value = PlayerLanguageSettings(
      audioLanguage = AudioLanguageOption.fromName(store.getString(KEY_AUDIO_LANGUAGE, null)).name,
      subtitleLanguage = SubtitleLanguageOption.fromName(
        store.getString(KEY_SUBTITLE_LANGUAGE, null)
      ).name
    )
  }

  fun setAudioLanguage(option: AudioLanguageOption) {
    update { it.copy(audioLanguage = option.name) }
  }

  fun setSubtitleLanguage(option: SubtitleLanguageOption) {
    update { it.copy(subtitleLanguage = option.name) }
  }

  private fun update(transform: (PlayerLanguageSettings) -> PlayerLanguageSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    prefs()?.edit()
      ?.putString(KEY_AUDIO_LANGUAGE, next.audioLanguage)
      ?.putString(KEY_SUBTITLE_LANGUAGE, next.subtitleLanguage)
      ?.apply()
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
