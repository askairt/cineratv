package io.github.askairt.cineratv.ui.player.smoothmotion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothMotionEngineTest {

  @Test
  fun `target fps resolution and display hz selection behave predictably`() {
    assertEquals(24f, TargetFpsMode.OFF.resolveTargetFps(24f, 120f), 0.01f)
    assertEquals(120f, TargetFpsMode.MATCH_DISPLAY.resolveTargetFps(24f, 120f), 0.01f)
    assertEquals(60f, TargetFpsMode.FPS_60.resolveTargetFps(24f, 120f), 0.01f)
    assertEquals(48f, TargetFpsMode.MULTIPLIER_2X.resolveTargetFps(24f, 120f), 0.01f)
    assertEquals(60f, TargetFpsMode.selectBestDisplayHz(60f, listOf(60f, 90f, 120f)), 0.01f)
    assertEquals(90f, TargetFpsMode.selectBestDisplayHz(90f, listOf(60f, 90f, 120f)), 0.01f)
  }

  @Test
  fun `video enhance config round-trips and drives requiresGlPipeline`() {
    val neutral = VideoEnhanceConfig()
    assertTrue(neutral.isNeutral)
    assertFalse(SvpConfig(targetFpsMode = TargetFpsMode.OFF, videoEnhance = neutral).requiresGlPipeline)

    val custom = VideoEnhanceConfig(
      upscalerMode = UpscalerMode.ANIME4K_LITE,
      upscalerStrength = 0.7f,
      debandEnabled = true,
      colorLook = ColorLookPreset.OLED_PUNCH,
      hdrToneMapEnabled = true,
      ambientGlowEnabled = true,
      ambientGlowIntensity = 0.8f
    )
    assertFalse(custom.isNeutral)
    val decoded = VideoEnhanceConfig.decode(custom.encode())
    assertNotNull(decoded)
    assertEquals(custom, decoded)
    assertTrue(SvpConfig(targetFpsMode = TargetFpsMode.OFF, videoEnhance = custom).requiresGlPipeline)
    assertTrue(SvpConfig(targetFpsMode = TargetFpsMode.FPS_60, videoEnhance = neutral).requiresGlPipeline)
  }

  @Test
  fun `present shader variants compile expected defines for CAS, Anime4K, Deband, HDR, and Look`() {
    val enhance = VideoEnhanceConfig(
      upscalerMode = UpscalerMode.CAS_SHARP,
      debandEnabled = true,
      colorLook = ColorLookPreset.ANIME_VIBRANT,
      hdrToneMapEnabled = true,
      ambientGlowEnabled = true
    )
    val key = PresentShaderKey.forConfig(enhance, hdrSource = true)
    assertTrue(key.useCas)
    assertFalse(key.useAnime4k)
    assertTrue(key.useDeband)
    assertTrue(key.useHdrToneMap)
    assertEquals(ColorLookPreset.ANIME_VIBRANT, key.colorLook)

    val fs = PresentShaderSource.fragmentSource(key)
    assertTrue(fs.contains("#define ENABLE_CAS 1"))
    assertTrue(fs.contains("#define ENABLE_ANIME4K 0"))
    assertTrue(fs.contains("#define ENABLE_DEBAND 1"))
    assertTrue(fs.contains("#define ENABLE_HDR_TONEMAP 1"))
    assertTrue(fs.contains("#define COLOR_LOOK_PRESET ${ColorLookPreset.ANIME_VIBRANT.ordinal}"))

    assertTrue(
      AmbientGlow.shouldRender(
        enabled = true,
        scaleMode = VideoScaleMode.FIT,
        videoAspect = 16f / 9f,
        viewAspect = 21f / 9f
      )
    )
    assertFalse(
      AmbientGlow.shouldRender(
        enabled = true,
        scaleMode = VideoScaleMode.CROP,
        videoAspect = 16f / 9f,
        viewAspect = 21f / 9f
      )
    )
  }

  @Test
  fun `thermal throttle tiers and flow work gate shed heavy passes cleanly`() {
    assertEquals(ThermalThrottleTier.NONE, ThermalThrottleTier.fromThermalStatus(0))
    assertEquals(ThermalThrottleTier.MODERATE, ThermalThrottleTier.fromThermalStatus(2))
    assertEquals(ThermalThrottleTier.SEVERE, ThermalThrottleTier.fromThermalStatus(3))

    assertEquals(
      FlowWorkMode.FULL_2L,
      FlowWorkGate.decide(sourceFps = 24f, thermalTier = ThermalThrottleTier.NONE, meanLumaDiff = 0.05f)
    )
    assertEquals(
      FlowWorkMode.COARSE_ONLY_1L,
      FlowWorkGate.decide(sourceFps = 24f, thermalTier = ThermalThrottleTier.MODERATE, meanLumaDiff = 0.05f)
    )
    assertEquals(
      FlowWorkMode.SKIP_STATIC,
      FlowWorkGate.decide(sourceFps = 24f, thermalTier = ThermalThrottleTier.NONE, meanLumaDiff = 0.002f)
    )
  }

  @Test
  fun `high-fps sources auto-bypass interpolation while presets match expected configurations`() {
    val cfg60 = SvpConfig(targetFpsMode = TargetFpsMode.FPS_60)
    assertTrue(cfg60.shouldInterpolate(sourceFps = 24f, displayHz = 60f))
    assertTrue(cfg60.shouldInterpolate(sourceFps = 30f, displayHz = 60f))
    assertFalse(cfg60.shouldInterpolate(sourceFps = 50f, displayHz = 120f))
    assertFalse(cfg60.shouldInterpolate(sourceFps = 60f, displayHz = 120f))
    assertFalse(cfg60.shouldInterpolate(sourceFps = 24f, displayHz = 60f, allowsInterpolation = false))

    assertEquals(
      EnhancePreset.OFF,
      EnhancePreset.matching(TargetFpsMode.OFF, SvpProfile.ADAPTIVE_2M, VideoEnhanceConfig())
    )
    assertEquals(
      EnhancePreset.ANIME,
      EnhancePreset.matching(
        TargetFpsMode.FPS_60,
        SvpProfile.ANIME,
        VideoEnhanceConfig(
          upscalerMode = UpscalerMode.ANIME4K_LITE,
          colorLook = ColorLookPreset.ANIME_VIBRANT,
          debandEnabled = true
        )
      )
    )
    assertEquals(
      EnhancePreset.CINEMA,
      EnhancePreset.matching(
        TargetFpsMode.FPS_60,
        SvpProfile.CINEMA_FILM,
        VideoEnhanceConfig(upscalerMode = UpscalerMode.CAS_SHARP)
      )
    )
  }
}
