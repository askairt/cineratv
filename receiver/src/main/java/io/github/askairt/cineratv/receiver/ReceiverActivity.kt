package io.github.askairt.cineratv.receiver

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.askairt.cineratv.cast.protocol.AspectMode
import io.github.askairt.cineratv.cast.protocol.CastAudioTrack
import io.github.askairt.cineratv.cast.protocol.CastFormat
import io.github.askairt.cineratv.cast.protocol.CastProtocol
import io.github.askairt.cineratv.cast.protocol.CastSubtitleOption
import io.github.askairt.cineratv.cast.protocol.Pause
import io.github.askairt.cineratv.cast.protocol.Play
import io.github.askairt.cineratv.cast.protocol.PlaybackEnded
import io.github.askairt.cineratv.cast.protocol.PlaybackState
import io.github.askairt.cineratv.cast.protocol.Resume
import io.github.askairt.cineratv.cast.protocol.Seek
import io.github.askairt.cineratv.cast.protocol.SetAspect
import io.github.askairt.cineratv.cast.protocol.SetAudio
import io.github.askairt.cineratv.cast.protocol.SetSpeed
import io.github.askairt.cineratv.cast.protocol.SetSubtitle
import io.github.askairt.cineratv.cast.protocol.SetVolume
import io.github.askairt.cineratv.cast.protocol.Stop
import io.github.askairt.cineratv.cast.protocol.TracksState
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

/**
 * The TV side of casting: advertise on the LAN, pair with a phone, and play
 * whatever the phone resolves. It deliberately has no catalogue, providers,
 * WebView, torrent engine, or accounts.
 */
@OptIn(UnstableApi::class)
class ReceiverActivity : Activity(), CastServer.Listener {

  private lateinit var store: ReceiverStore
  private var server: CastServer? = null
  private var nsdManager: NsdManager? = null
  private var nsdCallback: NsdManager.RegistrationListener? = null
  private var nsdRegistered = false
  private var nsdError: String? = null

  private lateinit var playerView: PlayerView
  private lateinit var waitingOverlay: LinearLayout
  private lateinit var statusText: TextView
  private lateinit var pairingLabel: TextView
  private lateinit var pairingCodeText: TextView
  private lateinit var hintText: TextView
  private lateinit var addressText: TextView
  private lateinit var unpairButton: Button
  private lateinit var playbackOverlay: LinearLayout
  private lateinit var playbackTitle: TextView
  private lateinit var playbackStateText: TextView
  private lateinit var osdOverlay: LinearLayout
  private lateinit var osdTitle: TextView
  private lateinit var osdStateText: TextView
  private lateinit var osdTimeText: TextView
  private lateinit var osdSeek: SeekBar
  private val osdRows = mutableListOf<TextView>()

  private var exoPlayer: ExoPlayer? = null
  private var currentSessionId: String? = null
  private var currentPlay: Play? = null
  private var lastError: String? = null
  private var controllerName: String? = null
  private var speed = 1f
  private var volume = 1f
  private var muted = false
  private var aspect = AspectMode.FIT
  private var subtitleOptions: List<CastSubtitleOption> = emptyList()
  private var selectedSubtitleUrl: String? = null
  private var audioTracks: List<CastAudioTrack> = emptyList()
  private var nextTitle: String? = null
  private var upNextShown = false
  private var osdVisible = false
  private var osdSelection = 0

  private val handler = Handler(Looper.getMainLooper())

  private val codeTicker = object : Runnable {
    override fun run() {
      val changed = server?.refreshPairingCodeIfNeeded() ?: false
      if (changed) updateWaitingUi()
      handler.postDelayed(this, 1_000L)
    }
  }

  private val progressTicker = object : Runnable {
    override fun run() {
      if (exoPlayer != null) {
        sendPlaybackState()
        if (osdVisible) refreshOsd()
        val player = exoPlayer
        val upcoming = nextTitle
        if (!upNextShown && player != null && !upcoming.isNullOrBlank()) {
          val duration = player.duration
          val remaining = duration - player.currentPosition
          if (duration > 0L && remaining in 0L..UP_NEXT_WINDOW_MS) {
            upNextShown = true
            playbackStateText.text = "Up Next: $upcoming"
            showPlaybackOverlay(persistent = false)
          }
        }
        handler.postDelayed(this, 500L)
      }
    }
  }

  private val hidePlaybackOverlayRunnable = Runnable { fadeOutPlaybackOverlay() }
  private val hideOsdRunnable = Runnable { if (exoPlayer?.isPlaying == true) hideOsd() }
  private val stopAfterDisconnectRunnable = Runnable {
    if (controllerName == null) stopPlayback(sendEnded = false)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    applyImmersive()
    store = ReceiverStore(this)
    buildUi()
    startServer()
    handler.post(codeTicker)
  }

  override fun onDestroy() {
    handler.removeCallbacksAndMessages(null)
    unregisterNsd()
    stopPlayback(sendEnded = false)
    runCatching { server?.stop(1000) }
    server = null
    super.onDestroy()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) applyImmersive()
  }

  private fun applyImmersive() {
    @Suppress("DEPRECATION")
    window.decorView.systemUiVisibility = (
      View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_FULLSCREEN or
        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
      )
  }

  private fun buildUi() {
    val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

    playerView = PlayerView(this).apply {
      useController = false
      resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
      setShutterBackgroundColor(Color.BLACK)
      visibility = View.GONE
      layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT
      )
    }
    root.addView(playerView)

    playbackOverlay = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.TOP or Gravity.START
      isFocusable = false
      isClickable = false
      setPadding(dp(28), dp(22), dp(28), dp(18))
      background = GradientDrawable().apply {
        setColor(0x99000000.toInt())
      }
      visibility = View.GONE
      layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
        Gravity.TOP or Gravity.START
      )
    }
    playbackTitle = textView("", 24f, Color.WHITE, bold = true)
    playbackStateText = textView("", 14f, 0xFFC8C4BA.toInt())
    playbackOverlay.addView(playbackTitle)
    playbackOverlay.addView(playbackStateText)
    root.addView(playbackOverlay)

    osdOverlay = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(24), dp(14), dp(24), dp(16))
      background = GradientDrawable().apply {
        setColor(0xE812141A.toInt())
        cornerRadius = dp(16).toFloat()
      }
      visibility = View.GONE
      isFocusable = false
      isClickable = false
      layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
        Gravity.BOTTOM
      ).apply {
        setMargins(dp(18), 0, dp(18), dp(18))
      }
    }
    osdTitle = textView("", 18f, Color.WHITE, bold = true)
    osdStateText = textView("", 13f, 0xFFC8C4BA.toInt())
    osdOverlay.addView(osdTitle)
    osdOverlay.addView(osdStateText)
    osdSeek = SeekBar(this).apply {
      isFocusable = false
      isClickable = false
      max = 1000
    }
    osdOverlay.addView(osdSeek)
    osdTimeText = textView("", 12f, 0xFFA9A7A0.toInt())
    osdOverlay.addView(osdTimeText)
    val osdMenu = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(0, dp(6), 0, 0)
    }
    repeat(OSD_ITEM_COUNT) { index ->
      val row = textView("", 16f, Color.WHITE).apply {
        setPadding(dp(12), dp(6), dp(12), dp(6))
      }
      osdRows.add(row)
      osdMenu.addView(row)
    }
    osdOverlay.addView(osdMenu)
    root.addView(osdOverlay)

    // A ScrollView keeps the card reachable on old TV boxes whose reported
    // height/density made the previous fixed-size layout clip the code away.
    val waitingScroll = ScrollView(this).apply {
      isFillViewport = true
      layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT
      )
    }
    waitingOverlay = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER
      setPadding(dp(24), dp(20), dp(24), dp(20))
      layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT
      )
    }

    val card = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER_HORIZONTAL
      setPadding(dp(26), dp(20), dp(26), dp(18))
      background = GradientDrawable().apply {
        setColor(0xFF181A20.toInt())
        cornerRadius = dp(20).toFloat()
        setStroke(dp(1), 0xFF333741.toInt())
      }
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
      )
    }

    card.addView(textView("CINERA TV", 26f, 0xFFF2B84B.toInt(), bold = true))
    card.addView(space(8))
    statusText = textView("Starting receiver…", 18f, Color.WHITE, bold = true).apply {
      gravity = Gravity.CENTER
    }
    card.addView(statusText)
    card.addView(space(16))
    pairingLabel = textView("PAIRING CODE", 12f, 0xFFA9A7A0.toInt(), bold = true)
    card.addView(pairingLabel)
    card.addView(space(4))
    pairingCodeText = textView("------", 56f, Color.BLACK, bold = true).apply {
      gravity = Gravity.CENTER
      setBackgroundColor(0xFFF2B84B.toInt())
      setPadding(dp(18), dp(2), dp(18), dp(4))
    }
    card.addView(pairingCodeText)
    card.addView(space(14))
    hintText = textView(
      "On your phone: Cinera TV → Cast → select this TV and enter the code.",
      14f,
      0xFFC8C4BA.toInt()
    ).apply {
      gravity = Gravity.CENTER
    }
    card.addView(hintText)
    card.addView(space(12))
    addressText = textView("", 13f, 0xFF8F8C85.toInt()).apply {
      gravity = Gravity.CENTER
    }
    card.addView(addressText)
    card.addView(space(10))
    unpairButton = Button(this).apply {
      text = "Forget phone"
      isAllCaps = false
      setOnClickListener {
        stopPlayback(sendEnded = false)
        server?.forgetPairing()
        updateWaitingUi()
      }
      visibility = View.GONE
    }
    card.addView(unpairButton)

    waitingOverlay.addView(card)
    waitingScroll.addView(waitingOverlay)
    root.addView(waitingScroll)
    setContentView(root)
    updateWaitingUi()
  }

  private fun startServer() {
    val model = android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android TV"
    val name = "Cinera TV - $model"
    val castServer = CastServer(store, name, this)
    server = castServer
    val ok = castServer.startBlocking()
    if (!ok) {
      statusText.text = "Receiver could not start"
      hintText.text = "Port ${CastServer.PORT} is busy. Close the other receiver and reopen this app."
      addressText.text = ""
      return
    }
    registerNsd(name)
    updateWaitingUi()
  }

  private fun registerNsd(receiverName: String) {
    val manager = getSystemService(Context.NSD_SERVICE) as? NsdManager ?: run {
      nsdError = "NSD unavailable"
      updateWaitingUi()
      return
    }
    nsdManager = manager
    val info = NsdServiceInfo().apply {
      serviceName = "CineraTV-${store.receiverId.take(6)}"
      serviceType = CastProtocol.SERVICE_TYPE
      port = CastServer.PORT
      setAttribute("protocol", CastProtocol.VERSION.toString())
      setAttribute("name", receiverName)
      setAttribute("id", store.receiverId)
    }
    val callback = object : NsdManager.RegistrationListener {
      override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) {
        nsdRegistered = true
        nsdError = null
        runOnUiThread { updateWaitingUi() }
      }

      override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
        nsdRegistered = false
        nsdError = "mDNS registration failed ($errorCode)"
        runOnUiThread { updateWaitingUi() }
      }

      override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) {
        nsdRegistered = false
      }

      override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
        nsdRegistered = false
      }
    }
    nsdCallback = callback
    runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, callback) }
      .onFailure {
        nsdError = it.message ?: "mDNS registration failed"
        updateWaitingUi()
      }
  }

  private fun unregisterNsd() {
    val callback = nsdCallback ?: return
    runCatching { nsdManager?.unregisterService(callback) }
    nsdCallback = null
    nsdRegistered = false
  }

  private fun updateWaitingUi() {
    val castServer = server ?: return
    val pairedName = castServer.pairedName
    val connected = castServer.currentControllerName
    if (pairedName != null) {
      statusText.text = if (connected != null) "Connected: $connected" else "Paired with $pairedName"
      pairingLabel.visibility = View.GONE
      pairingCodeText.visibility = View.GONE
      hintText.text = "Open Cinera TV on your phone and cast.\nTV remote: Up/Menu controls, OK pause, left/right seek, Back stop."
      unpairButton.visibility = View.VISIBLE
    } else {
      val code = formatCode(castServer.currentPairingCode())
      statusText.text = if (nsdRegistered || nsdError == null) {
        "Receiver ready · code $code"
      } else {
        "Manual IP · code $code"
      }
      pairingLabel.visibility = View.VISIBLE
      pairingCodeText.visibility = View.VISIBLE
      pairingCodeText.text = code
      hintText.text = "On your phone: Cinera TV → Cast → select this TV and enter the code."
      unpairButton.visibility = View.GONE
    }
    val ip = localIpv4() ?: "no LAN address"
    val discovery = when {
      nsdRegistered -> "discoverable on this network"
      nsdError != null -> "mDNS unavailable — enter IP manually"
      else -> "starting discovery"
    }
    addressText.text = "$ip:${CastServer.PORT} • $discovery"
  }

  private fun formatCode(code: String): String =
    if (code.length == 6) "${code.substring(0, 3)} ${code.substring(3)}" else code

  private fun localIpv4(): String? {
    var fallback: String? = null
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
    for (network in interfaces.toList()) {
      if (!network.isUp || network.isLoopback) continue
      val preferred = network.name.startsWith("wlan") ||
        network.name.startsWith("eth") ||
        network.name.startsWith("ap") ||
        network.name.startsWith("swlan")
      for (address in network.inetAddresses.toList()) {
        if (address is Inet4Address && !address.isLoopbackAddress) {
          val host = address.hostAddress ?: continue
          if (preferred && address.isSiteLocalAddress) return host
          if (fallback == null && address.isSiteLocalAddress) fallback = host
        }
      }
    }
    return fallback
  }

  // --- CastServer.Listener ---

  override fun onPairingChanged() {
    runOnUiThread { updateWaitingUi() }
  }

  override fun onControllerConnected(phoneName: String) {
    controllerName = phoneName
    handler.removeCallbacks(stopAfterDisconnectRunnable)
    runOnUiThread {
      updateWaitingUi()
      if (exoPlayer != null) playbackStateText.text = "Controlled by $phoneName"
    }
  }

  override fun onControllerDisconnected() {
    controllerName = null
    runOnUiThread {
      updateWaitingUi()
      if (exoPlayer != null) {
        // Keep playing through a short phone/network hiccup so the phone can
        // reconnect and resume control. If it never comes back, stop cleanly.
        handler.removeCallbacks(stopAfterDisconnectRunnable)
        handler.postDelayed(stopAfterDisconnectRunnable, DISCONNECT_GRACE_MS)
      }
    }
  }

  override fun onPlay(command: Play) {
    runOnUiThread { startPlayback(command) }
  }

  override fun onPause(command: Pause) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) exoPlayer?.pause()
    }
  }

  override fun onResume(command: Resume) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) {
        lastError = null
        exoPlayer?.play()
      }
    }
  }

  override fun onSeek(command: Seek) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) {
        exoPlayer?.seekTo(command.positionMs.coerceAtLeast(0L))
        if (osdVisible) refreshOsd()
      }
    }
  }

  override fun onSetSpeed(command: SetSpeed) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) applySpeed(command.speed)
    }
  }

  override fun onSetVolume(command: SetVolume) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) {
        applyVolume(command.volume, command.muted)
      }
    }
  }

  override fun onSetAspect(command: SetAspect) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) applyAspect(command.mode)
    }
  }

  override fun onSetSubtitle(command: SetSubtitle) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) {
        applySubtitle(command.subtitleUrl, command.subtitleMime, command.subtitleLanguage)
      }
    }
  }

  override fun onSetAudio(command: SetAudio) {
    runOnUiThread {
      if (command.sessionId == currentSessionId) {
        applyAudio(command.groupIndex, command.trackIndex)
      }
    }
  }

  override fun onStop(command: Stop) {
    runOnUiThread { stopPlayback(sendEnded = false) }
  }

  override fun onServerError(message: String) {
    runOnUiThread {
      if (server?.isPaired == false) {
        statusText.text = "Receiver could not start"
        hintText.text = message
      }
    }
  }

  // --- Playback ---

  private fun startPlayback(command: Play) {
    if (!command.url.startsWith("http://", ignoreCase = true) &&
      !command.url.startsWith("https://", ignoreCase = true)
    ) {
      return
    }
    stopPlayback(sendEnded = false)
    currentPlay = command
    currentSessionId = command.sessionId
    lastError = null
    speed = 1f
    volume = 1f
    muted = false
    aspect = AspectMode.FIT
    subtitleOptions = command.subtitleOptions
    nextTitle = command.nextTitle?.takeIf { it.isNotBlank() }
    upNextShown = false
    selectedSubtitleUrl = command.subtitleUrl?.takeIf { it.isNotBlank() }
    audioTracks = emptyList()
    osdSelection = 0
    hideOsd()

    val player = ExoPlayer.Builder(this).build().apply {
      addListener(object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_ENDED) {
            server?.sendToController(PlaybackEnded(currentSessionId, "ended"))
            stopPlayback(sendEnded = false)
          } else {
            updatePlaybackOverlay()
            sendPlaybackState()
          }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
          updatePlaybackOverlay()
          sendPlaybackState()
        }

        override fun onTracksChanged(tracks: Tracks) {
          reportAudioTracks(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
          lastError = error.localizedMessage ?: "TV could not decode this stream"
          playbackStateText.text = lastError
          showPlaybackOverlay(persistent = true)
          sendPlaybackState()
        }
      })
    }
    exoPlayer = player
    playerView.player = player
    playerView.visibility = View.VISIBLE
    waitingOverlay.visibility = View.GONE
    playbackOverlay.visibility = View.VISIBLE
    playbackTitle.text = command.title
    playbackStateText.text = "Starting…"

    player.setMediaItem(
      buildMediaItem(
        play = command,
        subtitleUrl = selectedSubtitleUrl,
        subtitleMime = command.subtitleMime,
        subtitleLanguage = command.subtitleLanguage
      )
    )
    player.trackSelectionParameters = player.trackSelectionParameters
      .buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedSubtitleUrl.isNullOrBlank())
      .build()
    player.prepare()
    if (command.startPositionMs > 0L) {
      player.seekTo(command.startPositionMs)
    }
    player.setPlaybackSpeed(speed)
    player.volume = if (muted) 0f else volume
    playerView.resizeMode = resizeModeFor(aspect)
    player.playWhenReady = true
    handler.removeCallbacks(progressTicker)
    handler.post(progressTicker)
    updatePlaybackOverlay()
  }

  private fun updatePlaybackOverlay() {
    val player = exoPlayer ?: return
    playbackStateText.text = playbackStatusText(player)
    // Buffering, pauses and errors stay on screen; normal playback gets a
    // short title card that fades away so it does not sit over the film.
    val keepVisible = lastError != null ||
      player.playbackState == Player.STATE_BUFFERING ||
      !player.isPlaying
    showPlaybackOverlay(persistent = keepVisible)
    if (osdVisible) {
      refreshOsd()
      scheduleOsdHide()
    }
  }

  private fun playbackStatusText(player: ExoPlayer): String = when {
    lastError != null -> lastError.orEmpty()
    player.playbackState == Player.STATE_BUFFERING -> "Buffering…"
    player.isPlaying -> "Playing"
    player.playbackState == Player.STATE_READY -> "Paused"
    else -> "Starting…"
  }

  private fun showPlaybackOverlay(persistent: Boolean) {
    handler.removeCallbacks(hidePlaybackOverlayRunnable)
    playbackOverlay.animate().cancel()
    playbackOverlay.visibility = View.VISIBLE
    playbackOverlay.alpha = 1f
    if (!persistent) {
      handler.postDelayed(hidePlaybackOverlayRunnable, OVERLAY_VISIBLE_MS)
    }
  }

  private fun fadeOutPlaybackOverlay() {
    val player = exoPlayer ?: return
    if (lastError != null) return
    if (!player.isPlaying || player.playbackState == Player.STATE_BUFFERING) return
    playbackOverlay.animate()
      .alpha(0f)
      .setDuration(OVERLAY_FADE_MS)
      .withEndAction {
        if (lastError == null && exoPlayer?.isPlaying == true) {
          playbackOverlay.visibility = View.GONE
        }
      }
      .start()
  }

  private fun sendPlaybackState() {
    val player = exoPlayer ?: return
    val duration = player.duration
    server?.sendToController(
      PlaybackState(
        sessionId = currentSessionId,
        positionMs = player.currentPosition.coerceAtLeast(0L),
        durationMs = if (duration > 0L) duration else 0L,
        isPlaying = player.isPlaying,
        isBuffering = player.playbackState == Player.STATE_BUFFERING,
        error = lastError,
        speed = speed,
        volume = volume,
        muted = muted,
        aspect = aspect,
        subtitleUrl = selectedSubtitleUrl,
        isLive = player.isCurrentMediaItemLive
      )
    )
  }

  private fun stopPlayback(sendEnded: Boolean) {
    handler.removeCallbacks(progressTicker)
    handler.removeCallbacks(hidePlaybackOverlayRunnable)
    hideOsd()
    val session = currentSessionId
    if (sendEnded && session != null) {
      server?.sendToController(PlaybackEnded(session, "stopped_on_tv"))
    }
    runCatching { exoPlayer?.stop() }
    runCatching { exoPlayer?.release() }
    exoPlayer = null
    currentSessionId = null
    currentPlay = null
    lastError = null
    speed = 1f
    volume = 1f
    muted = false
    aspect = AspectMode.FIT
    subtitleOptions = emptyList()
    selectedSubtitleUrl = null
    audioTracks = emptyList()
    nextTitle = null
    upNextShown = false
    osdSelection = 0
    playerView.player = null
    playerView.visibility = View.GONE
    playbackOverlay.animate().cancel()
    playbackOverlay.alpha = 1f
    playbackOverlay.visibility = View.GONE
    waitingOverlay.visibility = View.VISIBLE
    updateWaitingUi()
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val player = exoPlayer
    if (player != null && event.action == KeyEvent.ACTION_UP) {
      if (osdVisible) {
        when (event.keyCode) {
          KeyEvent.KEYCODE_DPAD_UP -> {
            osdSelection = (osdSelection + OSD_ITEM_COUNT - 1) % OSD_ITEM_COUNT
            refreshOsd()
            scheduleOsdHide()
            return true
          }
          KeyEvent.KEYCODE_DPAD_DOWN -> {
            osdSelection = (osdSelection + 1) % OSD_ITEM_COUNT
            refreshOsd()
            scheduleOsdHide()
            return true
          }
          KeyEvent.KEYCODE_DPAD_CENTER,
          KeyEvent.KEYCODE_ENTER,
          KeyEvent.KEYCODE_SPACE,
          KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
            activateOsdSelection()
            return true
          }
          KeyEvent.KEYCODE_DPAD_LEFT,
          KeyEvent.KEYCODE_MEDIA_REWIND -> {
            seekBy(player, -10_000L)
            refreshOsd()
            return true
          }
          KeyEvent.KEYCODE_DPAD_RIGHT,
          KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
            seekBy(player, 10_000L)
            refreshOsd()
            return true
          }
          KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU -> {
            hideOsd()
            return true
          }
        }
      } else {
        when (event.keyCode) {
          KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> {
            showOsd()
            return true
          }
          KeyEvent.KEYCODE_DPAD_CENTER,
          KeyEvent.KEYCODE_ENTER,
          KeyEvent.KEYCODE_SPACE,
          KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
            if (player.isPlaying) player.pause() else player.play()
            return true
          }
          KeyEvent.KEYCODE_DPAD_LEFT,
          KeyEvent.KEYCODE_MEDIA_REWIND -> {
            seekBy(player, -10_000L)
            return true
          }
          KeyEvent.KEYCODE_DPAD_RIGHT,
          KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
            seekBy(player, 10_000L)
            return true
          }
          KeyEvent.KEYCODE_BACK -> {
            stopPlayback(sendEnded = true)
            return true
          }
        }
      }
    }
    return super.dispatchKeyEvent(event)
  }

  private fun seekBy(player: ExoPlayer, deltaMs: Long) {
    val duration = player.duration
    val upper = if (duration > 0L) duration else Long.MAX_VALUE
    player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, upper))
    showPlaybackOverlay(persistent = !player.isPlaying)
    sendPlaybackState()
  }

  private fun buildMediaItem(
    play: Play,
    subtitleUrl: String?,
    subtitleMime: String?,
    subtitleLanguage: String?
  ): MediaItem {
    val builder = MediaItem.Builder()
      .setUri(Uri.parse(play.url))
      .setMediaId(play.mediaId)
    when (play.format) {
      CastFormat.HLS -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
      CastFormat.DASH -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
      CastFormat.PROGRESSIVE -> builder.setMimeType(MimeTypes.VIDEO_MP4)
    }
    subtitleUrl?.takeIf { it.isNotBlank() }?.let { url ->
      val config = MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
        .setMimeType(subtitleMime?.takeIf { it.isNotBlank() } ?: MimeTypes.TEXT_VTT)
        .setLanguage(subtitleLanguage)
        .setLabel("Subtitles")
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
        .build()
      builder.setSubtitleConfigurations(listOf(config))
    }
    return builder.build()
  }

  private fun applySpeed(value: Float) {
    val player = exoPlayer ?: return
    speed = value.coerceIn(0.25f, 4f)
    player.setPlaybackSpeed(speed)
    refreshOsd()
    sendPlaybackState()
  }

  private fun applyVolume(value: Float, isMuted: Boolean) {
    val player = exoPlayer ?: return
    volume = value.coerceIn(0f, 1f)
    muted = isMuted
    player.volume = if (muted) 0f else volume
    refreshOsd()
    sendPlaybackState()
  }

  private fun applyAspect(mode: AspectMode) {
    aspect = mode
    playerView.resizeMode = resizeModeFor(mode)
    refreshOsd()
    sendPlaybackState()
  }

  private fun resizeModeFor(mode: AspectMode): Int = when (mode) {
    AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
  }

  private fun applySubtitle(url: String?, mime: String?, language: String?) {
    val player = exoPlayer ?: return
    val play = currentPlay ?: return
    val position = player.currentPosition.coerceAtLeast(0L)
    val wasPlaying = player.playWhenReady
    selectedSubtitleUrl = url?.takeIf { it.isNotBlank() }
    player.setMediaItem(
      buildMediaItem(play, selectedSubtitleUrl, mime, language)
    )
    player.trackSelectionParameters = player.trackSelectionParameters
      .buildUpon()
      .clearOverridesOfType(C.TRACK_TYPE_TEXT)
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedSubtitleUrl.isNullOrBlank())
      .build()
    player.prepare()
    player.seekTo(position)
    player.playWhenReady = wasPlaying
    refreshOsd()
    sendPlaybackState()
  }

  private fun applyAudio(groupIndex: Int, trackIndex: Int) {
    val player = exoPlayer ?: return
    val group = player.currentTracks.groups.getOrNull(groupIndex) ?: return
    if (group.type != C.TRACK_TYPE_AUDIO) return
    if (trackIndex !in 0 until group.length) return
    val override = TrackSelectionOverride(group.mediaTrackGroup, trackIndex)
    player.trackSelectionParameters = player.trackSelectionParameters
      .buildUpon()
      .setOverrideForType(override)
      .build()
    refreshOsd()
  }

  private fun reportAudioTracks(tracks: Tracks) {
    val out = mutableListOf<CastAudioTrack>()
    tracks.groups.forEachIndexed { groupIndex, group ->
      if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
      for (trackIndex in 0 until group.length) {
        val format = group.getTrackFormat(trackIndex)
        val language = format.language?.takeIf { it.isNotBlank() }
        val label = format.label?.takeIf { it.isNotBlank() }
          ?: language
          ?: "Track ${out.size + 1}"
        out.add(
          CastAudioTrack(
            groupIndex = groupIndex,
            trackIndex = trackIndex,
            label = label,
            language = language,
            selected = group.isSelected && group.isTrackSelected(trackIndex)
          )
        )
      }
    }
    audioTracks = out
    server?.sendToController(TracksState(sessionId = currentSessionId, audioTracks = out))
    if (osdVisible) refreshOsd()
  }

  private fun showOsd() {
    if (exoPlayer == null) return
    osdVisible = true
    osdOverlay.visibility = View.VISIBLE
    refreshOsd()
    scheduleOsdHide()
  }

  private fun hideOsd() {
    handler.removeCallbacks(hideOsdRunnable)
    osdVisible = false
    if (::osdOverlay.isInitialized) osdOverlay.visibility = View.GONE
  }

  private fun scheduleOsdHide() {
    handler.removeCallbacks(hideOsdRunnable)
    if (osdVisible && exoPlayer?.isPlaying == true) {
      handler.postDelayed(hideOsdRunnable, OSD_VISIBLE_MS)
    }
  }

  private fun refreshOsd() {
    val player = exoPlayer ?: return
    val duration = player.duration.coerceAtLeast(0L)
    val position = player.currentPosition.coerceAtLeast(0L)
    osdTitle.text = currentPlay?.title.orEmpty()
    osdStateText.text = playbackStatusText(player)
    osdTimeText.text = if (player.isCurrentMediaItemLive) {
      "LIVE"
    } else {
      "${formatClock(position)} / ${formatClock(duration)}"
    }
    osdSeek.progress = if (duration > 0L) {
      ((position.toDouble() / duration.toDouble()) * 1000.0).toInt().coerceIn(0, 1000)
    } else {
      0
    }
    val labels = listOf(
      "Play / Pause: ${if (player.isPlaying) "Pause" else "Play"}",
      "Subtitles: ${currentSubtitleLabel()}",
      "Audio: ${currentAudioLabel()}",
      "Speed: ${formatSpeed(speed)}",
      "Aspect: ${aspectLabel(aspect)}",
      "Stop playback"
    )
    osdRows.forEachIndexed { index, row ->
      row.text = labels.getOrElse(index) { "" }
      val selected = index == osdSelection
      row.setBackgroundColor(if (selected) 0xFFF2B84B.toInt() else Color.TRANSPARENT)
      row.setTextColor(if (selected) Color.BLACK else Color.WHITE)
    }
  }

  private fun activateOsdSelection() {
    val player = exoPlayer ?: return
    when (osdSelection) {
      0 -> if (player.isPlaying) player.pause() else player.play()
      1 -> {
        if (subtitleOptions.isNotEmpty()) {
          val current = subtitleOptions.indexOfFirst { it.url == selectedSubtitleUrl }
          val next = when {
            current < 0 -> 0
            current + 1 >= subtitleOptions.size -> -1
            else -> current + 1
          }
          if (next < 0) {
            applySubtitle(null, null, null)
          } else {
            val option = subtitleOptions[next]
            applySubtitle(option.url, option.mime, option.language)
          }
        }
      }
      2 -> {
        if (audioTracks.isNotEmpty()) {
          val current = audioTracks.indexOfFirst { it.selected }
          val next = (current + 1) % audioTracks.size
          val track = audioTracks[next]
          applyAudio(track.groupIndex, track.trackIndex)
        }
      }
      3 -> applySpeed(nextSpeed(speed))
      4 -> {
        val modes = AspectMode.entries
        val next = modes[(modes.indexOf(aspect) + 1) % modes.size]
        applyAspect(next)
      }
      5 -> {
        hideOsd()
        stopPlayback(sendEnded = true)
        return
      }
    }
    refreshOsd()
    scheduleOsdHide()
  }

  private fun currentSubtitleLabel(): String {
    val url = selectedSubtitleUrl ?: return "Off"
    val option = subtitleOptions.firstOrNull { it.url == url } ?: return "On"
    return option.language?.takeIf { it.isNotBlank() }
      ?: option.label?.takeIf { it.isNotBlank() }
      ?: "On"
  }

  private fun currentAudioLabel(): String =
    audioTracks.firstOrNull { it.selected }?.label
      ?: audioTracks.firstOrNull()?.label
      ?: "Default"

  private fun nextSpeed(current: Float): Float {
    val options = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    val index = options.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
    return options[(index + 1) % options.size]
  }

  private fun formatSpeed(value: Float): String {
    val text = if (kotlin.math.abs(value - value.toInt()) < 0.01f) {
      value.toInt().toString()
    } else {
      String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
    return "$text×"
  }

  private fun aspectLabel(mode: AspectMode): String = when (mode) {
    AspectMode.FIT -> "Fit"
    AspectMode.FILL -> "Fill"
    AspectMode.STRETCH -> "Stretch"
  }

  private fun formatClock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  private fun dp(value: Int): Int =
    (value * resources.displayMetrics.density).toInt()

  private fun space(dp: Int): View = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(1, dp(dp))
  }

  private fun textView(
    text: String,
    sizeSp: Float,
    color: Int,
    bold: Boolean = false
  ): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    if (bold) setTypeface(typeface, Typeface.BOLD)
  }

  private companion object {
    const val OVERLAY_VISIBLE_MS = 4_000L
    const val OVERLAY_FADE_MS = 320L
    const val OSD_VISIBLE_MS = 6_000L
    const val OSD_ITEM_COUNT = 6
    const val UP_NEXT_WINDOW_MS = 30_000L
    const val DISCONNECT_GRACE_MS = 20_000L
  }
}
