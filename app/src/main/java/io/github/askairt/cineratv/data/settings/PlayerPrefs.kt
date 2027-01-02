package io.github.askairt.cineratv.data.settings

import android.content.Context
import io.github.askairt.cineratv.ui.player.smoothmotion.ComputeBackend
import io.github.askairt.cineratv.ui.player.smoothmotion.SvpConfig
import io.github.askairt.cineratv.ui.player.smoothmotion.SvpProfile
import io.github.askairt.cineratv.ui.player.smoothmotion.TargetFpsMode
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoEnhanceConfig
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

enum class XRayDisplayMode(val label: String) {
  WITH_CONTROLS("With Player UI"),
  ON_PAUSE("When Paused");

  companion object {
    fun fromName(name: String?): XRayDisplayMode =
      entries.firstOrNull { it.name == name } ?: WITH_CONTROLS
  }
}

enum class DecoderMode(val label: String) {
  AUTO("Auto (HW preferred)"),
  SOFTWARE("Force Software (FFmpeg)");

  companion object {
    fun fromName(name: String?): DecoderMode =
      entries.firstOrNull { it.name == name } ?: AUTO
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
  val showBufferInfo: Boolean = true,
  /**
   * Controls when the inline X-Ray trivia snippet appears during playback:
   * alongside the player UI (pause, seek, tap, D-pad) or only when paused.
   */
  val xrayDisplayMode: String = XRayDisplayMode.WITH_CONTROLS.name,
  val decoderMode: String = DecoderMode.AUTO.name,
  val smoothMotionTargetFps: String = TargetFpsMode.OFF.name,
  val smoothMotionProfile: String = SvpProfile.ADAPTIVE_2M.name,
  val smoothMotionBackend: String = ComputeBackend.AUTO_HYBRID.name,
  val videoEnhanceEncoded: String = VideoEnhanceConfig().encode(),
  val showEnhanceHud: Boolean = false
) {
  val audioOption: AudioLanguageOption get() = AudioLanguageOption.fromName(audioLanguage)
  val subtitleOption: SubtitleLanguageOption get() = SubtitleLanguageOption.fromName(subtitleLanguage)
  val xrayMode: XRayDisplayMode get() = XRayDisplayMode.fromName(xrayDisplayMode)
  val activeDecoderMode: DecoderMode get() = DecoderMode.fromName(decoderMode)
  val targetFpsMode: TargetFpsMode get() = TargetFpsMode.fromName(smoothMotionTargetFps)
  val svpProfile: SvpProfile get() = SvpProfile.fromPersistedName(smoothMotionProfile)
  val computeBackend: ComputeBackend get() = ComputeBackend.fromName(smoothMotionBackend)
  val videoEnhance: VideoEnhanceConfig
    get() = VideoEnhanceConfig.decode(videoEnhanceEncoded) ?: VideoEnhanceConfig()
  val svpConfig: SvpConfig
    get() {
      val profile = svpProfile
      return SvpConfig(
        targetFpsMode = targetFpsMode,
        computeBackend = computeBackend,
        svpProfile = profile,
        vectorGrid = profile.defaultGrid,
        artifactMasking = profile.defaultMasking,
        motionSmoothness = profile.defaultSmoothness,
        filmShutterBlend = profile.defaultFilmShutterBlend,
        videoEnhance = videoEnhance,
        smartAnimeCadenceEnabled = profile == SvpProfile.ANIME
      )
    }

  val audioCode: String? get() = audioOption.code
  val subtitleCode: String? get() = subtitleOption.code
}

object PlayerPrefs {
  internal const val PREFS_NAME = "cinera_player_prefs"
  private const val KEY_AUDIO_LANGUAGE = "default_audio_language"
  private const val KEY_SUBTITLE_LANGUAGE = "default_subtitle_language"
  private const val KEY_SHOW_BUFFER_INFO = "show_buffer_info"
  private const val KEY_XRAY_DISPLAY_MODE = "xray_display_mode"
  private const val KEY_DECODER_MODE = "decoder_mode"
  private const val KEY_SMOOTH_TARGET_FPS = "smooth_motion_target_fps"
  private const val KEY_SMOOTH_PROFILE = "smooth_motion_profile"
  private const val KEY_SMOOTH_BACKEND = "smooth_motion_backend"
  private const val KEY_VIDEO_ENHANCE = "video_enhance_config"
  private const val KEY_SHOW_ENHANCE_HUD = "show_enhance_hud"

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
      showBufferInfo = store.getBoolean(KEY_SHOW_BUFFER_INFO, true),
      xrayDisplayMode = XRayDisplayMode.fromName(store.getString(KEY_XRAY_DISPLAY_MODE, null)).name,
      decoderMode = DecoderMode.fromName(store.getString(KEY_DECODER_MODE, null)).name,
      smoothMotionTargetFps = TargetFpsMode.fromName(store.getString(KEY_SMOOTH_TARGET_FPS, null)).name,
      smoothMotionProfile = SvpProfile.fromPersistedName(store.getString(KEY_SMOOTH_PROFILE, null)).name,
      smoothMotionBackend = ComputeBackend.fromName(store.getString(KEY_SMOOTH_BACKEND, null)).name,
      videoEnhanceEncoded = (VideoEnhanceConfig.decode(store.getString(KEY_VIDEO_ENHANCE, null))
        ?: VideoEnhanceConfig()).encode(),
      showEnhanceHud = store.getBoolean(KEY_SHOW_ENHANCE_HUD, false)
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

  fun setXRayDisplayMode(mode: XRayDisplayMode) {
    update { it.copy(xrayDisplayMode = mode.name) }
  }

  fun setDecoderMode(mode: DecoderMode) {
    update { it.copy(decoderMode = mode.name) }
  }

  fun setSmoothMotionTargetFps(mode: TargetFpsMode) {
    update { it.copy(smoothMotionTargetFps = mode.name) }
  }

  fun setSmoothMotionProfile(profile: SvpProfile) {
    update { it.copy(smoothMotionProfile = profile.name) }
  }

  fun setSmoothMotionBackend(backend: ComputeBackend) {
    update { it.copy(smoothMotionBackend = backend.name) }
  }

  fun setVideoEnhance(config: VideoEnhanceConfig) {
    update { it.copy(videoEnhanceEncoded = config.sanitized().encode()) }
  }

  fun setShowEnhanceHud(show: Boolean) {
    update { it.copy(showEnhanceHud = show) }
  }

  fun applyEnhancePreset(preset: io.github.askairt.cineratv.ui.player.smoothmotion.EnhancePreset) {
    update { current ->
      val nextEnhance = if (preset == io.github.askairt.cineratv.ui.player.smoothmotion.EnhancePreset.OFF) {
        VideoEnhanceConfig()
      } else {
        current.videoEnhance.copy(
          upscalerMode = preset.upscalerMode,
          colorLook = preset.colorLook,
          debandEnabled = preset.debandEnabled
        ).sanitized()
      }
      current.copy(
        smoothMotionTargetFps = preset.targetFpsMode.name,
        smoothMotionProfile = preset.profile.name,
        videoEnhanceEncoded = nextEnhance.encode()
      )
    }
  }

  private fun update(transform: (PlayerLanguageSettings) -> PlayerLanguageSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    prefs()?.edit()
      ?.putString(KEY_AUDIO_LANGUAGE, next.audioLanguage)
      ?.putString(KEY_SUBTITLE_LANGUAGE, next.subtitleLanguage)
      ?.putBoolean(KEY_SHOW_BUFFER_INFO, next.showBufferInfo)
      ?.putString(KEY_XRAY_DISPLAY_MODE, next.xrayDisplayMode)
      ?.putString(KEY_DECODER_MODE, next.decoderMode)
      ?.putString(KEY_SMOOTH_TARGET_FPS, next.smoothMotionTargetFps)
      ?.putString(KEY_SMOOTH_PROFILE, next.smoothMotionProfile)
      ?.putString(KEY_SMOOTH_BACKEND, next.smoothMotionBackend)
      ?.putString(KEY_VIDEO_ENHANCE, next.videoEnhanceEncoded)
      ?.putBoolean(KEY_SHOW_ENHANCE_HUD, next.showEnhanceHud)
      ?.apply()
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
