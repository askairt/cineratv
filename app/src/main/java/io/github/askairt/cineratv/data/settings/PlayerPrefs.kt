package io.github.askairt.cineratv.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
  val subtitleLanguage: String = SubtitleLanguageOption.OFF.name,
  /**
   * When true, the initial Logo-Fill buffering overlay displays technical stream
   * telemetry (percentage, peer count, speed, filename/status). When false, only
   * the clean animated Movie/Series Logo is shown.
   */
  val showBufferInfo: Boolean = true
) {
  val audioOption: AudioLanguageOption get() = AudioLanguageOption.fromName(audioLanguage)
  val subtitleOption: SubtitleLanguageOption get() = SubtitleLanguageOption.fromName(subtitleLanguage)

  val audioCode: String? get() = audioOption.code
  val subtitleCode: String? get() = subtitleOption.code
}

object PlayerPrefs {
  internal const val PREFS_NAME = "cinera_player_prefs"
  private const val KEY_AUDIO_LANGUAGE = "default_audio_language"
  private const val KEY_SUBTITLE_LANGUAGE = "default_subtitle_language"
  private const val KEY_SHOW_BUFFER_INFO = "show_buffer_info"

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
      ).name,
      showBufferInfo = store.getBoolean(KEY_SHOW_BUFFER_INFO, true)
    )
  }

  fun setAudioLanguage(option: AudioLanguageOption) {
    update { it.copy(audioLanguage = option.name) }
  }

  fun setSubtitleLanguage(option: SubtitleLanguageOption) {
    update { it.copy(subtitleLanguage = option.name) }
  }

  fun setShowBufferInfo(show: Boolean) {
    update { it.copy(showBufferInfo = show) }
  }

  private fun update(transform: (PlayerLanguageSettings) -> PlayerLanguageSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    prefs()?.edit()
      ?.putString(KEY_AUDIO_LANGUAGE, next.audioLanguage)
      ?.putString(KEY_SUBTITLE_LANGUAGE, next.subtitleLanguage)
      ?.putBoolean(KEY_SHOW_BUFFER_INFO, next.showBufferInfo)
      ?.apply()
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
