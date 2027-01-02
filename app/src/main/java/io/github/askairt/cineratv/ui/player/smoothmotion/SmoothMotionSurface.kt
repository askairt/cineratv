package io.github.askairt.cineratv.ui.player.smoothmotion

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private const val PACER_TAG = "CineraSmoothMotionPacer"

/**
 * GLSurfaceView + Choreographer VSync pacer hosting [SvpGlRenderer] for SmoothMotion optical
 * flow interpolation and fused GPU Video Enhance.
 *
 * Touch/DPAD input stays in CineraTV's PlayerScreen / PlayerGestureSurface.
 */
@Composable
fun SmoothMotionSurface(
  config: SvpConfig,
  scaleMode: VideoScaleMode,
  videoWidth: Int,
  videoHeight: Int,
  sourceFrameRate: Float = 0f,
  hdrSource: Boolean = false,
  videoColorMetadata: VideoColorMetadata = VideoColorMetadata.empty(),
  hdrPassthroughActive: Boolean = false,
  isPlaying: Boolean,
  keepScreenAwake: Boolean = isPlaying,
  streamResetToken: Any? = null,
  displayRefreshRates: List<Float> = listOf(60f),
  maxDisplayHz: Float = 60f,
  onDecoderSurfaceReady: (Surface) -> Unit,
  onDecoderSurfaceReleased: (Surface?) -> Unit,
  onCapabilitiesDetected: (GpuCapabilities) -> Unit = {},
  onTelemetryUpdate: (InterpolationTelemetry) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val latestConfig = rememberUpdatedState(config)
  val latestPlaying = rememberUpdatedState(isPlaying)
  val latestOnSurfaceReady = rememberUpdatedState(onDecoderSurfaceReady)
  val latestOnSurfaceReleased = rememberUpdatedState(onDecoderSurfaceReleased)
  val latestOnCapabilitiesDetected = rememberUpdatedState(onCapabilitiesDetected)
  val latestOnTelemetryUpdate = rememberUpdatedState(onTelemetryUpdate)
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val isDisposed = remember { AtomicBoolean(false) }
  val glViewRef = remember { AtomicReference<CineraGLSurfaceView?>(null) }
  val pacerWakeRef = remember { AtomicReference<() -> Unit>({}) }
  var thermalTier by remember { mutableStateOf(ThermalThrottleTier.NONE) }

  // Listen to API 29+ thermal status so heavy post-FX / fine flow shed automatically under load.
  DisposableEffect(context) {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
      thermalTier = ThermalThrottleTier.fromThermalStatus(powerManager.currentThermalStatus)
      val listener = PowerManager.OnThermalStatusChangedListener { status ->
        thermalTier = ThermalThrottleTier.fromThermalStatus(status)
      }
      runCatching { powerManager.addThermalStatusListener(listener) }
      onDispose {
        runCatching { powerManager.removeThermalStatusListener(listener) }
      }
    } else {
      onDispose { }
    }
  }

  val renderer = remember {
    SvpGlRenderer(
      displayRefreshRates = displayRefreshRates,
      maxDisplayHz = maxDisplayHz,
      onSurfaceReady = { surface ->
        mainHandler.post {
          if (!isDisposed.get() && surface.isValid) {
            latestOnSurfaceReady.value(surface)
          }
        }
      },
      onSurfaceReleased = { surface ->
        mainHandler.post {
          latestOnSurfaceReleased.value(surface)
        }
      },
      onCapabilitiesDetected = { caps ->
        mainHandler.post {
          if (!isDisposed.get()) {
            latestOnCapabilitiesDetected.value(caps)
          }
        }
      },
      onTelemetryUpdate = { telemetry ->
        mainHandler.post {
          if (!isDisposed.get()) {
            latestOnTelemetryUpdate.value(telemetry)
          }
        }
      },
      onNewDecodedFrame = {
        val cfg = latestConfig.value
        if (!latestPlaying.value || cfg.targetFpsMode == TargetFpsMode.OFF) {
          mainHandler.post {
            if (!isDisposed.get()) {
              pacerWakeRef.get().invoke()
            }
          }
          glViewRef.get()?.requestRender()
        }
      }
    )
  }

  fun applySurfaceFrameRateHint(surface: Surface?, mode: TargetFpsMode) {
    if (surface == null || !surface.isValid) return
    val desiredFps = mode.resolveTargetFps(renderer.currentSourceFps(), maxDisplayHz)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching {
        surface.setFrameRate(
          desiredFps,
          Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
          Surface.CHANGE_FRAME_RATE_ALWAYS
        )
      }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching {
        surface.setFrameRate(desiredFps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
      }
    }
  }

  val glSurfaceView = remember {
    CineraGLSurfaceView(
      context = context,
      onSurfaceGeometryChanged = { surface ->
        pacerWakeRef.get().invoke()
        glViewRef.get()?.post {
          applySurfaceFrameRateHint(surface, latestConfig.value.targetFpsMode)
        }
      }
    ).apply {
      val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      val reqGlEs = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0x20000
      setEGLContextClientVersion(if (reqGlEs >= 0x30000) 3 else 2)
      setEGLConfigChooser(SafeHdrEglConfigChooser(prefer10Bit = hdrPassthroughActive))
      preserveEGLContextOnPause = true
      keepScreenOn = keepScreenAwake
      setRenderer(renderer)
      renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }.also { glViewRef.set(it) }
  }

  LaunchedEffect(config.targetFpsMode, maxDisplayHz) {
    renderer.updateConfig(config)
    applySurfaceFrameRateHint(glSurfaceView.holder.surface, config.targetFpsMode)
    glSurfaceView.requestRender()
  }

  LaunchedEffect(config) {
    renderer.updateConfig(config)
    pacerWakeRef.get().invoke()
    glSurfaceView.requestRender()
  }

  LaunchedEffect(videoWidth, videoHeight) {
    renderer.updateVideoSize(videoWidth, videoHeight)
    glSurfaceView.requestRender()
  }

  LaunchedEffect(sourceFrameRate) {
    renderer.setNominalSourceFps(sourceFrameRate)
    glSurfaceView.requestRender()
  }

  LaunchedEffect(scaleMode) {
    renderer.updateViewportTransform(scaleMode, 1f, 0f, 0f)
    pacerWakeRef.get().invoke()
    glSurfaceView.requestRender()
  }

  LaunchedEffect(isPlaying) {
    renderer.updatePlayingState(isPlaying)
    pacerWakeRef.get().invoke()
    glSurfaceView.requestRender()
  }

  LaunchedEffect(keepScreenAwake) {
    glSurfaceView.keepScreenOn = keepScreenAwake
  }

  LaunchedEffect(thermalTier) {
    renderer.setThermalTier(thermalTier)
    pacerWakeRef.get().invoke()
    glSurfaceView.requestRender()
  }

  LaunchedEffect(hdrSource, videoColorMetadata, hdrPassthroughActive) {
    renderer.setVideoColorMetadata(videoColorMetadata, hdrPassthroughActive)
    renderer.setHdrSource(hdrSource || videoColorMetadata.isHdr)
    pacerWakeRef.get().invoke()
    glSurfaceView.requestRender()
  }

  LaunchedEffect(streamResetToken) {
    renderer.notifyStreamReset()
    pacerWakeRef.get().invoke()
    glSurfaceView.requestRender()
  }

  DisposableEffect(lifecycleOwner, glSurfaceView) {
    val choreographer = Choreographer.getInstance()
    var active = true
    var nextRenderDeadlineNs = 0L
    var lastVsyncNs = 0L
    var estimatedVsyncIntervalNs = (1_000_000_000.0 / maxDisplayHz.coerceAtLeast(60f)).toLong()
    var parked = false

    val frameCallback = object : Choreographer.FrameCallback {
      override fun doFrame(frameTimeNanos: Long) {
        if (!active) return

        if (lastVsyncNs > 0L) {
          val delta = frameTimeNanos - lastVsyncNs
          if (delta in 4_000_000L..35_000_000L) {
            estimatedVsyncIntervalNs = (estimatedVsyncIntervalNs * 3L + delta) / 4L
          }
        }
        lastVsyncNs = frameTimeNanos

        if (glSurfaceView.consumeResizeSyncFrame()) {
          nextRenderDeadlineNs = 0L
          glSurfaceView.requestRender()
          choreographer.postFrameCallback(this)
          return
        }

        val cfg = latestConfig.value
        val playing = latestPlaying.value

        if (!playing) {
          nextRenderDeadlineNs = 0L
          if (renderer.hasPendingDecodedFrame()) {
            glSurfaceView.requestRender()
          } else {
            parked = true
            return
          }
        } else if (cfg.targetFpsMode == TargetFpsMode.OFF ||
          renderer.currentSourceFps() >= SvpConfig.HIGH_FPS_BYPASS_THRESHOLD
        ) {
          nextRenderDeadlineNs = 0L
          if (renderer.hasPendingDecodedFrame()) {
            glSurfaceView.requestRender()
          }
        } else {
          val sourceFps = renderer.currentSourceFps()
          val targetFps = cfg.targetFpsMode.resolveTargetFps(sourceFps, maxDisplayHz)
          val panelHz = (1_000_000_000.0 / estimatedVsyncIntervalNs.coerceAtLeast(4_000_000L)).toFloat()

          if (cfg.targetFpsMode == TargetFpsMode.MATCH_DISPLAY || targetFps >= panelHz - 1.5f) {
            nextRenderDeadlineNs = 0L
            glSurfaceView.requestRender()
          } else {
            val targetIntervalNs = (1_000_000_000.0 / targetFps.coerceAtLeast(15f)).toLong()
            val halfVsyncNs = estimatedVsyncIntervalNs / 2L
            if (nextRenderDeadlineNs == 0L || frameTimeNanos - nextRenderDeadlineNs > targetIntervalNs * 2L) {
              nextRenderDeadlineNs = frameTimeNanos + targetIntervalNs
              glSurfaceView.requestRender()
            } else if (frameTimeNanos + halfVsyncNs >= nextRenderDeadlineNs) {
              nextRenderDeadlineNs += targetIntervalNs
              glSurfaceView.requestRender()
            }
          }
        }

        choreographer.postFrameCallback(this)
      }
    }

    pacerWakeRef.set {
      if (active && parked) {
        parked = false
        nextRenderDeadlineNs = 0L
        Log.d(PACER_TAG, "pacer resumed")
        choreographer.postFrameCallback(frameCallback)
      }
    }

    choreographer.postFrameCallback(frameCallback)

    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> {
          active = true
          parked = false
          nextRenderDeadlineNs = 0L
          glSurfaceView.onResume()
          choreographer.removeFrameCallback(frameCallback)
          choreographer.postFrameCallback(frameCallback)
          glSurfaceView.post {
            applySurfaceFrameRateHint(glSurfaceView.holder.surface, latestConfig.value.targetFpsMode)
            glSurfaceView.requestRender()
          }
        }
        Lifecycle.Event.ON_STOP -> {
          active = false
          choreographer.removeFrameCallback(frameCallback)
          glSurfaceView.onPause()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)

    onDispose {
      isDisposed.set(true)
      active = false
      parked = false
      pacerWakeRef.set {}
      choreographer.removeFrameCallback(frameCallback)
      lifecycleOwner.lifecycle.removeObserver(observer)
      runCatching { glSurfaceView.onPause() }
      val surfaceToDetach = renderer.currentDecoderSurface()
      latestOnSurfaceReleased.value(surfaceToDetach)
      renderer.release()
      mainHandler.removeCallbacksAndMessages(null)
      glViewRef.set(null)
    }
  }

  AndroidView(
    factory = { glSurfaceView },
    modifier = modifier
  )
}

private class CineraGLSurfaceView(
  context: Context,
  private val onSurfaceGeometryChanged: (Surface?) -> Unit
) : GLSurfaceView(context) {

  private val pendingResizeSyncFrames = AtomicInteger(0)

  fun consumeResizeSyncFrame(): Boolean {
    while (true) {
      val current = pendingResizeSyncFrames.get()
      if (current <= 0) return false
      if (pendingResizeSyncFrames.compareAndSet(current, current - 1)) return true
    }
  }

  override fun surfaceCreated(holder: SurfaceHolder) {
    super.surfaceCreated(holder)
    pendingResizeSyncFrames.set(3)
    onSurfaceGeometryChanged(holder.surface)
  }

  override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
    pendingResizeSyncFrames.set(4)
    super.surfaceChanged(holder, format, w, h)
    onSurfaceGeometryChanged(holder.surface)
    post { requestRender() }
  }

  override fun surfaceRedrawNeededAsync(holder: SurfaceHolder, finishDrawing: Runnable) {
    if (pendingResizeSyncFrames.get() < 3) {
      pendingResizeSyncFrames.set(3)
    }
    super.surfaceRedrawNeededAsync(holder, finishDrawing)
  }
}

private class SafeHdrEglConfigChooser(
  private val prefer10Bit: Boolean
) : GLSurfaceView.EGLConfigChooser {
  override fun chooseConfig(
    egl: javax.microedition.khronos.egl.EGL10,
    display: javax.microedition.khronos.egl.EGLDisplay
  ): javax.microedition.khronos.egl.EGLConfig {
    val candidates = if (prefer10Bit) {
      listOf(
        intArrayOf(
          javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 10,
          javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 10,
          javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 10,
          javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE, 2,
          javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
          javax.microedition.khronos.egl.EGL10.EGL_NONE
        ),
        intArrayOf(
          javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
          javax.microedition.khronos.egl.EGL10.EGL_NONE
        )
      )
    } else {
      listOf(
        intArrayOf(
          javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE, 8,
          javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
          javax.microedition.khronos.egl.EGL10.EGL_NONE
        )
      )
    }
    val numConfig = IntArray(1)
    for (spec in candidates) {
      if (egl.eglChooseConfig(display, spec, null, 0, numConfig) && numConfig[0] > 0) {
        val configs = arrayOfNulls<javax.microedition.khronos.egl.EGLConfig>(numConfig[0])
        if (egl.eglChooseConfig(display, spec, configs, numConfig[0], numConfig)) {
          configs.firstOrNull()?.let { return it }
        }
      }
    }
    val anySpec = intArrayOf(javax.microedition.khronos.egl.EGL10.EGL_NONE)
    val fallback = arrayOfNulls<javax.microedition.khronos.egl.EGLConfig>(1)
    egl.eglChooseConfig(display, anySpec, fallback, 1, numConfig)
    return fallback[0] ?: error("No EGLConfig available")
  }
}
