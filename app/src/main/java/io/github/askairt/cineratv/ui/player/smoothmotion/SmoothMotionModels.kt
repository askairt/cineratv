package io.github.askairt.cineratv.ui.player.smoothmotion

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

enum class TargetFpsMode(
  val label: String,
  val shortLabel: String,
  val fixedFps: Float?,
  val multiplier: Float?
) {
  OFF("Off", "Off", 0f, null),
  MATCH_DISPLAY("Auto Hz", "Auto", null, null),
  FPS_60("60 FPS", "60", 60f, null),
  FPS_90("90 FPS", "90", 90f, null),
  FPS_120("120 FPS", "120", 120f, null),
  FPS_144("144 FPS", "144", 144f, null),
  MULTIPLIER_2X("2× Source", "2×", null, 2f),
  MULTIPLIER_3X("3× Source", "3×", null, 3f);

  fun resolveTargetFps(sourceFps: Float, displayHz: Float): Float {
    val safeSource = sourceFps.coerceIn(12f, 120f)
    val safeDisplay = displayHz.coerceIn(60f, 165f)
    return when (this) {
      MATCH_DISPLAY -> safeDisplay
      OFF -> safeSource
      else -> fixedFps?.coerceAtMost(safeDisplay)
        ?: (safeSource * (multiplier ?: 2f)).coerceAtMost(safeDisplay)
    }
  }

  companion object {
    fun fromName(name: String?): TargetFpsMode =
      entries.firstOrNull { it.name == name } ?: OFF

    fun selectBestDisplayHz(desiredFps: Float, supportedRates: List<Float>): Float {
      val sorted = supportedRates.filter { it >= 24f }.distinct().sorted()
      if (sorted.isEmpty()) return 60f
      val clamped = desiredFps.coerceAtLeast(24f)

      val exact = sorted.minByOrNull { abs(it - clamped) }
      if (exact != null && abs(exact - clamped) <= 2.5f) {
        return exact
      }
      return sorted.firstOrNull { it >= clamped - 1f } ?: sorted.last()
    }
  }
}

enum class ComputeBackend(val label: String, val shortLabel: String, val description: String) {
  AUTO_HYBRID(
    "Auto",
    "AUTO",
    "Uses GLES 3.0 optical flow on capable GPUs, or multi-core CPU block matching."
  ),
  GPU_GLES3_ADRENO(
    "GPU",
    "GPU",
    "2-level coarse-to-fine dense diamond-search block matching in OpenGL ES."
  ),
  CPU_MULTICORE(
    "CPU",
    "CPU",
    "Multi-core Diamond-Search block matching on CPU with GPU frame warping."
  );

  companion object {
    fun fromName(name: String?): ComputeBackend =
      entries.firstOrNull { it.name == name } ?: AUTO_HYBRID
  }
}

enum class SvpProfile(
  val label: String,
  val badge: String,
  val description: String,
  val defaultMasking: ArtifactMasking,
  val defaultGrid: MotionVectorGrid,
  val defaultSmoothness: Float,
  val defaultFilmShutterBlend: Boolean
) {
  ADAPTIVE_2M(
    label = "Adaptive",
    badge = "2m • 90%",
    description = "Balances silky continuous motion with crisp fast-action recovery.",
    defaultMasking = ArtifactMasking.WEAK,
    defaultGrid = MotionVectorGrid.FINE_8PX,
    defaultSmoothness = 0.90f,
    defaultFilmShutterBlend = false
  ),
  CINEMA_FILM(
    label = "Cinema Film",
    badge = "FILM • 75%",
    description = "75% cadence smoothing with 180° film shutter blur for 24fps movies.",
    defaultMasking = ArtifactMasking.STRONG,
    defaultGrid = MotionVectorGrid.BALANCED_12PX,
    defaultSmoothness = 0.75f,
    defaultFilmShutterBlend = true
  ),
  SMOOTH_SPORTS(
    label = "Sports",
    badge = "SPORT • 100%",
    description = "Maximum 100% motion fluidity with crisp unblurred frames.",
    defaultMasking = ArtifactMasking.WEAK,
    defaultGrid = MotionVectorGrid.FINE_8PX,
    defaultSmoothness = 1.0f,
    defaultFilmShutterBlend = false
  ),
  ANIME(
    label = "Anime",
    badge = "ANIME • 85%",
    description = "Strong artifact masking with wider motion blocks for cel animation.",
    defaultMasking = ArtifactMasking.MEDIUM,
    defaultGrid = MotionVectorGrid.COARSE_16PX,
    defaultSmoothness = 0.85f,
    defaultFilmShutterBlend = false
  );

  companion object {
    fun fromPersistedName(name: String?): SvpProfile = when (name) {
      "CINEMA_FILM", "CINEMA_SMOOTH" -> CINEMA_FILM
      "SMOOTH_SPORTS", "UNIFORM_1M" -> SMOOTH_SPORTS
      "ANIME" -> ANIME
      "ADAPTIVE_2M" -> ADAPTIVE_2M
      else -> ADAPTIVE_2M
    }
  }
}

enum class MotionVectorGrid(val label: String, val blockSizePx: Int, val searchRadiusPx: Int) {
  FINE_8PX("Fine (8 px)", 8, 8),
  BALANCED_12PX("Balanced (12 px)", 12, 10),
  COARSE_16PX("Coarse (16 px)", 16, 12)
}

enum class ArtifactMasking(val label: String, val strength: Float) {
  OFF("Off", 0.0f),
  WEAK("Weak", 0.35f),
  MEDIUM("Medium", 0.65f),
  STRONG("Strong", 0.92f)
}

enum class VideoScaleMode(val label: String, val shortLabel: String) {
  FIT("Fit to Screen", "Fit"),
  CROP("Crop / Zoom", "Crop"),
  STRETCH("Stretch", "Stretch")
}

data class PictureTuningConfig(
  val contrast: Float = 1.0f,
  val saturation: Float = 1.0f,
  val warmth: Float = 0.0f,
  val sharpness: Float = 0.0f
) {
  val isNeutral: Boolean
    get() = abs(contrast - 1.0f) < 0.01f &&
      abs(saturation - 1.0f) < 0.01f &&
      abs(warmth) < 0.01f &&
      sharpness < 0.01f
}

/** Spatial upscaler run inside the present shader (single fused pass, no extra FBO). */
enum class UpscalerMode(val label: String) {
  OFF("Off"),
  CAS_SHARP("CAS Sharp"),
  ANIME4K_LITE("Anime4K-lite")
}

/** Look-up-table-free grading looks evaluated per pixel in the present shader. */
enum class ColorLookPreset(val label: String) {
  NONE("Neutral"),
  OLED_PUNCH("OLED Punch"),
  ANIME_VIBRANT("Anime Vibrant"),
  WARM_35MM("Warm 35mm"),
  NIGHT_EYE_CARE("Night Eye-Care")
}

enum class VideoColorTransfer {
  SDR,
  PQ_HDR10,
  HLG
}

enum class VideoColorSpace {
  BT709,
  BT601,
  BT2020
}

enum class VideoColorRange {
  LIMITED,
  FULL
}

enum class HdrOutputMode(val label: String, val shortLabel: String) {
  AUTO_TONEMAP_SDR("Auto Tone-Map", "SDR"),
  HDR_PASSTHROUGH("HDR Passthrough", "HDR")
}

data class VideoColorMetadata(
  val codecMime: String = "",
  val codecs: String? = null,
  val is10Bit: Boolean = false,
  val isDolbyVision: Boolean = false,
  val colorTransfer: VideoColorTransfer = VideoColorTransfer.SDR,
  val colorSpace: VideoColorSpace = VideoColorSpace.BT709,
  val colorRange: VideoColorRange = VideoColorRange.LIMITED
) {
  val isHdr: Boolean
    get() = colorTransfer != VideoColorTransfer.SDR || isDolbyVision

  companion object {
    fun fromCodecAndColor(
      codecMime: String?,
      codecs: String? = null,
      bitDepth: Int? = null,
      colorTransfer: VideoColorTransfer = VideoColorTransfer.SDR,
      colorSpace: VideoColorSpace = VideoColorSpace.BT709,
      colorRange: VideoColorRange = VideoColorRange.LIMITED
    ): VideoColorMetadata? {
      val mime = codecMime?.trim()?.lowercase().orEmpty()
      val codec = codecs?.trim()?.lowercase()
      if (mime.isEmpty() && codec.isNullOrEmpty()) return null
      val joined = "$mime ${codec.orEmpty()}"

      val isDolbyVision = joined.contains("dolby-vision") ||
        joined.contains("dvhe") || joined.contains("dvh1") ||
        joined.contains("dvav") || joined.contains("dva1")

      val isHevc = joined.contains("hevc") || joined.contains("h265") ||
        joined.contains("hev1") || joined.contains("hvc1")
      val isAv1 = joined.contains("av01") || joined.contains("av1")
      val isVp9 = joined.contains("vp09") || joined.contains("vp9")

      var tenBit = bitDepth != null && bitDepth >= 10
      if (!tenBit) {
        val tokens = codec.orEmpty()
          .split(',', ';', ' ')
          .firstOrNull { it.isNotBlank() }
          .orEmpty()
          .split('.')
        if (isHevc) {
          tenBit = joined.contains("main 10") ||
            (tokens.size >= 2 && tokens[1].toIntOrNull()?.let { it >= 2 } == true)
        } else if (isAv1) {
          tenBit = tokens.lastOrNull()?.toIntOrNull()?.let { it >= 10 } == true
        } else if (isVp9) {
          tenBit = joined.contains("profile 2") ||
            (tokens.size >= 2 && tokens[1].toIntOrNull()?.let { it >= 2 } == true)
        } else if (isDolbyVision) {
          tenBit = true
        }
      }

      return VideoColorMetadata(
        codecMime = mime,
        codecs = codecs,
        is10Bit = tenBit,
        isDolbyVision = isDolbyVision,
        colorTransfer = colorTransfer,
        colorSpace = colorSpace,
        colorRange = colorRange
      )
    }

    fun empty(): VideoColorMetadata = VideoColorMetadata()
  }
}

/**
 * Visual enhancement settings layered on top of the picture grade: upscaler, 8-bit debanding,
 * HDR tone-mapping, a cinema color look, and the ambient glow (Ambilight) backdrop.
 */
data class VideoEnhanceConfig(
  val upscalerMode: UpscalerMode = UpscalerMode.OFF,
  val upscalerStrength: Float = 0.55f,
  val debandEnabled: Boolean = false,
  val colorLook: ColorLookPreset = ColorLookPreset.NONE,
  val hdrToneMapEnabled: Boolean = true,
  val ambientGlowEnabled: Boolean = false,
  val ambientGlowIntensity: Float = 0.65f,
  val hdrOutputMode: HdrOutputMode = HdrOutputMode.AUTO_TONEMAP_SDR
) {
  val isNeutral: Boolean
    get() = upscalerMode == UpscalerMode.OFF &&
      !debandEnabled &&
      colorLook == ColorLookPreset.NONE &&
      !ambientGlowEnabled

  fun sanitized(): VideoEnhanceConfig = copy(
    upscalerStrength = upscalerStrength.coerceIn(0f, 1f),
    ambientGlowIntensity = ambientGlowIntensity.coerceIn(0f, 1f)
  )

  fun encode(): String = listOf(
    upscalerMode.name,
    upscalerStrength,
    if (debandEnabled) 1 else 0,
    colorLook.name,
    if (hdrToneMapEnabled) 1 else 0,
    if (ambientGlowEnabled) 1 else 0,
    ambientGlowIntensity,
    hdrOutputMode.name
  ).joinToString(SEPARATOR)

  companion object {
    private const val SEPARATOR = "|"

    fun decode(raw: String?): VideoEnhanceConfig? {
      if (raw.isNullOrBlank()) return null
      val parts = raw.split(SEPARATOR)
      if (parts.size < 7) return null
      return runCatching {
        VideoEnhanceConfig(
          upscalerMode = UpscalerMode.entries.find { it.name == parts[0].trim() } ?: UpscalerMode.OFF,
          upscalerStrength = parts[1].trim().toFloat(),
          debandEnabled = parts[2].trim() == "1",
          colorLook = ColorLookPreset.entries.find { it.name == parts[3].trim() } ?: ColorLookPreset.NONE,
          hdrToneMapEnabled = parts[4].trim() == "1",
          ambientGlowEnabled = parts[5].trim() == "1",
          ambientGlowIntensity = parts[6].trim().toFloat(),
          hdrOutputMode = parts.getOrNull(7)?.trim()?.let { name ->
            HdrOutputMode.entries.find { it.name == name }
          } ?: HdrOutputMode.AUTO_TONEMAP_SDR
        ).sanitized()
      }.getOrNull()
    }
  }
}

data class SvpConfig(
  val targetFpsMode: TargetFpsMode = TargetFpsMode.OFF,
  val computeBackend: ComputeBackend = ComputeBackend.AUTO_HYBRID,
  val svpProfile: SvpProfile = SvpProfile.ADAPTIVE_2M,
  val vectorGrid: MotionVectorGrid = MotionVectorGrid.BALANCED_12PX,
  val artifactMasking: ArtifactMasking = ArtifactMasking.WEAK,
  val motionSmoothness: Float = 0.90f,
  val filmShutterBlend: Boolean = false,
  val sceneChangeThreshold: Float = 0.28f,
  val fullscreenScaleMode: VideoScaleMode = VideoScaleMode.FIT,
  val splitScreenCompare: Boolean = false,
  val splitDividerRatio: Float = 0.5f,
  val showMotionVectors: Boolean = false,
  val showTelemetryHud: Boolean = false,
  val cpuThreads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 8),
  val pictureTuning: PictureTuningConfig = PictureTuningConfig(),
  val videoEnhance: VideoEnhanceConfig = VideoEnhanceConfig(),
  val smartAnimeCadenceEnabled: Boolean = false
) {
  /** True when the GL surface pipeline is needed (either SmoothMotion or GPU Video Enhance). */
  val requiresGlPipeline: Boolean
    get() = targetFpsMode != TargetFpsMode.OFF ||
      !videoEnhance.isNeutral ||
      !pictureTuning.isNeutral

  /**
   * Returns true when optical-flow interpolation should run for [sourceFps].
   * High-FPS sources (>= 50 FPS) automatically bypass interpolation to save GPU/battery
   * while still allowing GPU Video Enhance shaders to run on native frames.
   */
  fun shouldInterpolate(
    sourceFps: Float,
    displayHz: Float,
    allowsInterpolation: Boolean = true
  ): Boolean {
    if (targetFpsMode == TargetFpsMode.OFF || !allowsInterpolation) return false
    if (sourceFps >= HIGH_FPS_BYPASS_THRESHOLD) return false
    val targetFps = targetFpsMode.resolveTargetFps(sourceFps, displayHz)
    return targetFps > sourceFps * 1.05f
  }

  companion object {
    const val HIGH_FPS_BYPASS_THRESHOLD = 50f
  }
}

enum class EnhancePreset(
  val label: String,
  val targetFpsMode: TargetFpsMode,
  val profile: SvpProfile,
  val upscalerMode: UpscalerMode,
  val colorLook: ColorLookPreset,
  val debandEnabled: Boolean
) {
  OFF(
    label = "Off",
    targetFpsMode = TargetFpsMode.OFF,
    profile = SvpProfile.ADAPTIVE_2M,
    upscalerMode = UpscalerMode.OFF,
    colorLook = ColorLookPreset.NONE,
    debandEnabled = false
  ),
  CINEMA(
    label = "Cinema",
    targetFpsMode = TargetFpsMode.FPS_60,
    profile = SvpProfile.CINEMA_FILM,
    upscalerMode = UpscalerMode.CAS_SHARP,
    colorLook = ColorLookPreset.NONE,
    debandEnabled = false
  ),
  ANIME(
    label = "Anime",
    targetFpsMode = TargetFpsMode.FPS_60,
    profile = SvpProfile.ANIME,
    upscalerMode = UpscalerMode.ANIME4K_LITE,
    colorLook = ColorLookPreset.ANIME_VIBRANT,
    debandEnabled = true
  ),
  SPORTS(
    label = "Sports",
    targetFpsMode = TargetFpsMode.FPS_60,
    profile = SvpProfile.SMOOTH_SPORTS,
    upscalerMode = UpscalerMode.CAS_SHARP,
    colorLook = ColorLookPreset.NONE,
    debandEnabled = false
  );

  companion object {
    fun matching(
      targetFpsMode: TargetFpsMode,
      profile: SvpProfile,
      enhance: VideoEnhanceConfig
    ): EnhancePreset? {
      if (targetFpsMode == TargetFpsMode.OFF && enhance.isNeutral) return OFF
      return entries.firstOrNull { preset ->
        preset != OFF &&
          preset.targetFpsMode == targetFpsMode &&
          preset.profile == profile &&
          preset.upscalerMode == enhance.upscalerMode &&
          preset.colorLook == enhance.colorLook &&
          preset.debandEnabled == enhance.debandEnabled
      }
    }
  }
}

data class GpuCapabilities(
  val glVendor: String = "Detecting…",
  val glRenderer: String = "Initializing OpenGL ES…",
  val glVersion: String = "GLES 3.0",
  val isAdreno: Boolean = false,
  val adrenoModel: String? = null,
  val isMali: Boolean = false,
  val isSoftwareRenderer: Boolean = false,
  val supportsGles3: Boolean = true,
  val supportsFp16Flow: Boolean = false,
  val cpuCores: Int = Runtime.getRuntime().availableProcessors(),
  val maxDisplayHz: Float = 60f,
  val supportedRefreshRates: List<Float> = listOf(60f),
  val recommendedBackend: ComputeBackend = ComputeBackend.GPU_GLES3_ADRENO,
  val optimizationNote: String = "Profiling GPU shader throughput and CPU cores…"
)

data class InterpolationTelemetry(
  val sourceFps: Float = 24f,
  val outputFps: Float = 0f,
  val targetFps: Float = 60f,
  val frameTimeMs: Float = 0f,
  val flowComputeMs: Float = 0f,
  val activeBackendLabel: String = "GPU • GLES3",
  val isUsingGpuFlow: Boolean = true,
  val sceneCutActive: Boolean = false,
  val avgMotionPx: Float = 0f,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
  val interpolatedFramesTotal: Long = 0L,
  val fpsHistory: List<Float> = emptyList()
)

object HdrColorMath {
  private const val PQ_M1 = 0.1593017578125f
  private const val PQ_M2 = 78.84375f
  private const val PQ_C1 = 0.8359375f
  private const val PQ_C2 = 18.8515625f
  private const val PQ_C3 = 18.6875f

  fun pqToLinearSdr(e: Float): Float {
    val v = e.coerceIn(0f, 1f)
    if (v == 0f) return 0f
    val vp = v.pow(1f / PQ_M2)
    val num = (vp - PQ_C1).coerceAtLeast(0f)
    val den = (PQ_C2 - PQ_C3 * vp).coerceAtLeast(1e-6f)
    val nits = 10000f * (num / den).pow(1f / PQ_M1)
    return (nits / 203f).coerceAtLeast(0f)
  }

  fun hlgToLinear(e: Float): Float {
    val v = e.coerceIn(0f, 1f)
    val a = 0.17883277f
    val b = 0.28466892f
    val c = 0.55991073f
    return if (v <= 0.5f) {
      (v * v) / 3f
    } else {
      (exp(((v - c) / a).toDouble()).toFloat() + b) / 12f
    }
  }

  fun bt2020ToBt709(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
    val outR = (1.6605f * r - 0.5876f * g - 0.0728f * b).coerceAtLeast(0f)
    val outG = (-0.1246f * r + 1.1329f * g - 0.0083f * b).coerceAtLeast(0f)
    val outB = (-0.0182f * r - 0.1006f * g + 1.1187f * b).coerceAtLeast(0f)
    return Triple(outR, outG, outB)
  }

  fun acesToneMap(x: Float): Float {
    val v = x.coerceAtLeast(0f)
    return ((v * (2.51f * v + 0.03f)) / (v * (2.43f * v + 0.59f) + 0.14f)).coerceIn(0f, 1f)
  }

  fun linearToSrgb(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f
  }

  fun shaderTransferId(transfer: VideoColorTransfer): Int = when (transfer) {
    VideoColorTransfer.SDR -> 0
    VideoColorTransfer.PQ_HDR10 -> 1
    VideoColorTransfer.HLG -> 2
  }

  fun shaderColorSpaceId(space: VideoColorSpace): Int = when (space) {
    VideoColorSpace.BT709 -> 0
    VideoColorSpace.BT2020 -> 1
    VideoColorSpace.BT601 -> 2
  }
}
