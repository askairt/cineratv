package io.github.askairt.cineratv.cast

import android.content.Context
import android.net.Uri
import android.os.Build
import io.github.askairt.cineratv.cast.protocol.AuthResponse
import io.github.askairt.cineratv.cast.protocol.CastFormat
import io.github.askairt.cineratv.cast.protocol.Pause
import io.github.askairt.cineratv.cast.protocol.PairRequest
import io.github.askairt.cineratv.cast.protocol.Play
import io.github.askairt.cineratv.cast.protocol.PlaybackEnded
import io.github.askairt.cineratv.cast.protocol.PlaybackState
import io.github.askairt.cineratv.cast.protocol.Resume
import io.github.askairt.cineratv.cast.protocol.Seek
import io.github.askairt.cineratv.cast.protocol.Stop
import io.github.askairt.cineratv.cast.protocol.Unpair
import io.github.askairt.cineratv.data.network.TlsSupport
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamContainer
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.player.TorrentStreamEngine
import io.github.askairt.cineratv.player.TorrentStreamState
import java.io.File
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient

/**
 * Owns the phone side of one cast session: the receiver WebSocket, the LAN
 * media server and (when needed) a private torrent engine. It deliberately has
 * its own torrent engine so the local player's teardown cannot kill a cast.
 */
class CastController(
  context: Context,
  private val repository: CineraRepository
) {

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val store = ReceiverStore(appContext)
  private val discovery = ReceiverDiscovery(appContext)
  private val random = SecureRandom()

  private val castPrefs = appContext.getSharedPreferences("cinera_cast", Context.MODE_PRIVATE)
  private val phoneId: String = castPrefs.getString(KEY_PHONE_ID, null)
    ?: UUID.randomUUID().toString().also {
      castPrefs.edit().putString(KEY_PHONE_ID, it).apply()
    }
  private val phoneName: String = (Build.MODEL ?: "Android phone").take(60)

  private val _state = MutableStateFlow(CastUiState(receivers = store.all()))
  val state: StateFlow<CastUiState> = _state.asStateFlow()

  @Volatile private var client: CastClient? = null
  @Volatile private var mediaServer: CastMediaServer? = null
  @Volatile private var torrentEngine: TorrentStreamEngine? = null
  @Volatile private var sessionId: String? = null
  @Volatile private var sessionRequest: PlaybackRequest? = null
  @Volatile private var lastProgressSavedAtMs: Long = 0L
  @Volatile private var castJob: Job? = null

  fun refreshReceivers() {
    _state.update { it.copy(receivers = store.all()) }
  }

  fun startDiscovery() {
    if (_state.value.isDiscovering) return
    _state.update {
      it.copy(
        isDiscovering = true,
        discovered = emptyList(),
        discoveryError = null
      )
    }
    discovery.start(object : ReceiverDiscovery.Listener {
      override fun onReceivers(receivers: List<DiscoveredReceiver>) {
        receivers.forEach { discovered ->
          val id = discovered.id ?: return@forEach
          val saved = store.find(id) ?: return@forEach
          if (saved.host != discovered.host || saved.port != discovered.port) {
            store.upsert(
              saved.copy(
                host = discovered.host,
                port = discovered.port,
                lastSeenAtMs = System.currentTimeMillis()
              )
            )
          }
        }
        _state.update { it.copy(discovered = receivers, receivers = store.all()) }
      }

      override fun onError(message: String) {
        _state.update {
          it.copy(isDiscovering = false, discoveryError = message)
        }
      }

      override fun onDiscoveryState(active: Boolean) {
        _state.update { it.copy(isDiscovering = active) }
      }
    })
  }

  fun stopDiscovery() {
    discovery.stop()
    _state.update { it.copy(isDiscovering = false) }
  }

  fun pair(discovered: DiscoveredReceiver, code: String) {
    pair(host = discovered.host, port = discovered.port, code = code)
  }

  fun pairManual(host: String, portText: String, code: String) {
    val port = portText.trim().toIntOrNull()
    if (host.isBlank() || port == null || port !in 1..65_535) {
      _state.update {
        it.copy(pairMessage = "Enter the TV's IP address and port", pairError = true)
      }
      return
    }
    pair(host.trim(), port, code)
  }

  private fun pair(host: String, port: Int, code: String) {
    val digits = code.filter { it.isDigit() }
    if (digits.length != 6) {
      _state.update {
        it.copy(pairMessage = "Enter the 6-digit code shown on the TV", pairError = true)
      }
      return
    }
    scope.launch {
      _state.update { it.copy(isPairing = true, pairMessage = null, pairError = false) }
      val pairClient = CastClient(
        host = host,
        port = port,
        token = null,
        code = digits,
        phoneId = phoneId,
        phoneName = phoneName,
        listener = noopListener
      )
      val result = try {
        pairClient.connect()
      } catch (t: Throwable) {
        CastConnectResult.Failed(t.message ?: "Pairing failed")
      } finally {
        pairClient.close()
      }
      when (result) {
        is CastConnectResult.Connected -> {
          val token = result.token
          if (token.isNullOrBlank()) {
            _state.update {
              it.copy(
                isPairing = false,
                pairMessage = "The TV did not return a pairing token",
                pairError = true
              )
            }
          } else {
            val receiver = PairedReceiver(
              id = result.receiverId ?: "$host:$port",
              name = result.receiverName ?: "TV at $host",
              host = host,
              port = port,
              token = token,
              lastSeenAtMs = System.currentTimeMillis()
            )
            store.upsert(receiver)
            _state.update {
              it.copy(
                receivers = store.all(),
                isPairing = false,
                pairMessage = "Paired with ${receiver.name}",
                pairError = false
              )
            }
          }
        }
        is CastConnectResult.Failed -> {
          _state.update {
            it.copy(
              isPairing = false,
              pairMessage = result.message,
              pairError = true
            )
          }
        }
      }
    }
  }

  fun unpair(receiver: PairedReceiver) {
    if (_state.value.session?.receiverId == receiver.id) {
      stopCast()
    }
    store.remove(receiver.id)
    _state.update { it.copy(receivers = store.all()) }
    scope.launch {
      val unpairClient = CastClient(
        host = receiver.host,
        port = receiver.port,
        token = receiver.token,
        code = null,
        phoneId = phoneId,
        phoneName = phoneName,
        listener = noopListener
      )
      val connected = unpairClient.connect(5_000L)
      if (connected is CastConnectResult.Connected) {
        unpairClient.send(Unpair(receiver.token))
        delay(250L)
      }
      unpairClient.close()
    }
  }

  fun cast(
    request: PlaybackRequest,
    receiver: PairedReceiver,
    startPositionMs: Long = 0L,
    subtitle: SubtitleTrack? = null
  ) {
    stopCastInternal(stopService = false)
    val newSessionId = UUID.randomUUID().toString()
    sessionId = newSessionId
    sessionRequest = request
    lastProgressSavedAtMs = 0L
    _state.update {
      it.copy(
        session = CastSessionState(
          receiverId = receiver.id,
          receiverName = receiver.name,
          title = request.title,
          sessionId = newSessionId,
          phase = CastPhase.CONNECTING
        )
      )
    }
    if (runCatching { CastService.start(appContext) }.isFailure) {
      failSession("Could not start the background cast service", newSessionId)
      return
    }
    castJob = scope.launch {
      try {
        val connect = connectForCast(receiver, newSessionId)
        if (connect is CastConnectResult.Failed) {
          failSession(connect.message, newSessionId)
          return@launch
        }
        if (sessionId != newSessionId) return@launch
        updateSession(newSessionId) { it.copy(phase = CastPhase.PREPARING) }

        val bindAddress = localAddressFor(receiver.host, receiver.port)
          ?: error("Could not determine the phone's LAN address")
        val prepared = prepareSource(request, newSessionId)
        if (sessionId != newSessionId) return@launch
        val token = newToken()
        val subtitleRelay = subtitle?.let {
          SubtitleRelay(url = it.url, mime = inferSubtitleMime(it.url, it.label))
        }
        val server = CastMediaServer(
          bindAddress = bindAddress,
          token = token,
          sourceUrl = prepared.url,
          sourceHeaders = prepared.headers,
          format = prepared.format,
          subtitleUrl = subtitleRelay?.url,
          httpClient = newMediaClient()
        )
        val url = server.start()
        val accepted = synchronized(this) {
          if (sessionId != newSessionId) {
            false
          } else {
            mediaServer = server
            true
          }
        }
        if (!accepted) {
          server.stop()
          return@launch
        }
        updateSession(newSessionId) {
          it.copy(
            phase = CastPhase.PLAYING,
            isBuffering = true,
            streamUrl = url
          )
        }
        val startAt = if (startPositionMs > 0L) startPositionMs else request.startPositionMs
        val sent = client?.send(
          Play(
            sessionId = newSessionId,
            url = url,
            title = request.title,
            format = prepared.format,
            startPositionMs = startAt.coerceAtLeast(0L),
            mediaId = request.mediaId,
            episodeId = request.episodeId,
            subtitleUrl = server.subtitleStreamUrl,
            subtitleMime = subtitleRelay?.mime,
            subtitleLanguage = subtitle?.langCode
          )
        ) ?: false
        if (!sent) {
          failSession("Could not send the play command to the TV", newSessionId)
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (t: Throwable) {
        failSession(t.message ?: "Could not start casting", newSessionId)
      }
    }
  }

  private suspend fun connectForCast(
    receiver: PairedReceiver,
    forSession: String
  ): CastConnectResult {
    val connection = CastClient(
      host = receiver.host,
      port = receiver.port,
      token = receiver.token,
      code = null,
      phoneId = phoneId,
      phoneName = phoneName,
      listener = clientListener(forSession)
    )
    val accepted = synchronized(this) {
      if (sessionId != forSession) {
        false
      } else {
        client = connection
        true
      }
    }
    if (!accepted) {
      connection.close()
      return CastConnectResult.Failed("Cast was cancelled")
    }
    val result = try {
      connection.connect()
    } catch (t: Throwable) {
      connection.close()
      if (client === connection) client = null
      throw t
    }
    if (result is CastConnectResult.Connected) {
      if (sessionId != forSession) {
        connection.close()
        if (client === connection) client = null
        return CastConnectResult.Failed("Cast was cancelled")
      }
      store.upsert(receiver.copy(lastSeenAtMs = System.currentTimeMillis()))
    } else {
      connection.close()
      if (client === connection) client = null
    }
    return result
  }

  private suspend fun prepareSource(
    request: PlaybackRequest,
    forSession: String
  ): PreparedSource {
    val magnet = request.magnetUri
    if (!magnet.isNullOrBlank()) {
      val castCache = File(appContext.noBackupFilesDir, "cast_torrent")
      if (castCache.exists()) castCache.deleteRecursively()
      val engine = TorrentStreamEngine(appContext, castCache)
      val accepted = synchronized(this) {
        if (sessionId != forSession) {
          false
        } else {
          torrentEngine = engine
          true
        }
      }
      if (!accepted) {
        engine.shutdown()
        error("Cast was cancelled")
      }
      engine.startMagnetStream(magnet, request.fileIdx, request.title)
      val terminal = withTimeoutOrNull(120_000L) {
        engine.state.first {
          it is TorrentStreamState.Ready || it is TorrentStreamState.Error
        }
      } ?: error("Timed out preparing the torrent")
      return when (terminal) {
        is TorrentStreamState.Ready -> PreparedSource(
          url = terminal.localStreamUrl,
          headers = emptyMap(),
          format = CastFormat.PROGRESSIVE
        )
        is TorrentStreamState.Error -> error(terminal.message)
        else -> error("Timed out preparing the torrent")
      }
    }

    val url = request.streamUrl?.takeIf { it.isNotBlank() }
      ?: error("This source has no playable URL")
    val format = resolveFormat(url, request.container)
    return PreparedSource(url = url, headers = request.headers, format = format)
  }

  private fun resolveFormat(url: String, container: StreamContainer): CastFormat =
    when (container) {
      StreamContainer.HLS -> CastFormat.HLS
      StreamContainer.PROGRESSIVE -> CastFormat.PROGRESSIVE
      StreamContainer.DASH -> error("DASH casting is not supported yet")
      StreamContainer.AUTO -> {
        val lower = url.lowercase()
        val path = runCatching { Uri.parse(url).path }.getOrNull()?.lowercase().orEmpty()
        when {
          path.endsWith(".m3u8") || path.endsWith(".m3u") || lower.contains(".m3u8") ->
            CastFormat.HLS
          path.endsWith(".mpd") || lower.contains(".mpd") ->
            error("DASH casting is not supported yet")
          else -> CastFormat.PROGRESSIVE
        }
      }
    }

  fun pause() {
    val id = sessionId ?: return
    val connection = client ?: return
    connection.send(Pause(id))
    updateSession(id) {
      it.copy(phase = CastPhase.PAUSED, isPlaying = false)
    }
  }

  fun resume() {
    val id = sessionId ?: return
    val connection = client ?: return
    connection.send(Resume(id))
    updateSession(id) {
      it.copy(phase = CastPhase.PLAYING, isPlaying = true)
    }
  }

  fun seek(positionMs: Long) {
    val id = sessionId ?: return
    val connection = client ?: return
    val target = positionMs.coerceAtLeast(0L)
    connection.send(Seek(id, target))
    updateSession(id) { it.copy(positionMs = target) }
  }

  fun stopCast() {
    stopCastInternal(stopService = true)
  }

  private fun stopCastInternal(stopService: Boolean) {
    val id = sessionId
    saveProgressIfNeeded(force = true)
    if (id != null) {
      client?.send(Stop(id))
    }
    castJob?.cancel()
    castJob = null
    sessionId = null
    sessionRequest = null
    teardownMedia()
    _state.update { it.copy(session = null) }
    if (stopService) CastService.stop(appContext)
  }

  private fun failSession(message: String, expectedSession: String? = null) {
    if (expectedSession != null && sessionId != expectedSession) return
    val id = sessionId
    saveProgressIfNeeded(force = true)
    sessionId = null
    sessionRequest = null
    teardownMedia()
    _state.update { current ->
      val session = current.session ?: return@update current
      current.copy(
        session = session.copy(
          phase = CastPhase.ERROR,
          isPlaying = false,
          isBuffering = false,
          error = message
        )
      )
    }
    if (id != null) CastService.stop(appContext)
  }

  private fun clientListener(forSession: String) = object : CastClient.Listener {
    override fun onPlaybackState(state: PlaybackState) {
      if (sessionId != forSession) return
      if (state.sessionId != null && state.sessionId != forSession) return
      updateSession(forSession) { session ->
        val phase = when {
          state.error != null -> CastPhase.ERROR
          state.isBuffering -> CastPhase.BUFFERING
          state.isPlaying -> CastPhase.PLAYING
          session.phase == CastPhase.PLAYING || session.phase == CastPhase.BUFFERING ->
            CastPhase.PAUSED
          else -> session.phase
        }
        session.copy(
          phase = phase,
          positionMs = state.positionMs.coerceAtLeast(0L),
          durationMs = if (state.durationMs > 0L) state.durationMs else session.durationMs,
          isPlaying = state.isPlaying,
          isBuffering = state.isBuffering,
          error = state.error
        )
      }
      saveProgressIfNeeded()
    }

    override fun onPlaybackEnded(ended: PlaybackEnded) {
      if (sessionId != forSession) return
      if (ended.sessionId != null && ended.sessionId != forSession) return
      saveProgressIfNeeded(force = true)
      castJob?.cancel()
      castJob = null
      sessionId = null
      sessionRequest = null
      teardownMedia()
      _state.update { it.copy(session = null) }
      CastService.stop(appContext)
    }

    override fun onDisconnected(message: String?) {
      if (sessionId != forSession) return
      saveProgressIfNeeded(force = true)
      castJob?.cancel()
      castJob = null
      sessionId = null
      sessionRequest = null
      teardownMedia()
      _state.update { current ->
        val session = current.session ?: return@update current
        current.copy(
          session = session.copy(
            phase = CastPhase.ERROR,
            isPlaying = false,
            isBuffering = false,
            error = message?.takeIf { it.isNotBlank() } ?: "TV disconnected"
          )
        )
      }
      CastService.stop(appContext)
    }
  }

  @Synchronized
  private fun teardownMedia() {
    mediaServer?.stop()
    mediaServer = null
    torrentEngine?.shutdown()
    torrentEngine = null
    client?.close()
    client = null
  }

  private fun updateSession(id: String, transform: (CastSessionState) -> CastSessionState) {
    _state.update { current ->
      val session = current.session ?: return@update current
      if (session.sessionId != id) return@update current
      current.copy(session = transform(session))
    }
  }

  private fun saveProgressIfNeeded(force: Boolean = false) {
    val request = sessionRequest ?: return
    val session = _state.value.session ?: return
    val now = System.currentTimeMillis()
    if (!force && now - lastProgressSavedAtMs < PROGRESS_SAVE_INTERVAL_MS) return
    lastProgressSavedAtMs = now
    scope.launch {
      repository.saveWatchProgress(
        mediaId = request.mediaId,
        mediaType = request.mediaType,
        episodeId = request.episodeId,
        title = request.title,
        subtitle = request.subtitle,
        posterUrl = request.posterUrl,
        backdropUrl = request.backdropUrl,
        streamUrl = request.streamUrl,
        magnetUri = request.magnetUri,
        fileIdx = request.fileIdx,
        positionMs = session.positionMs,
        durationMs = session.durationMs
      )
    }
  }

  private fun localAddressFor(host: String, port: Int): InetAddress? =
    runCatching {
      DatagramSocket().use { socket ->
        socket.connect(InetSocketAddress(host, port))
        socket.localAddress
      }
    }.getOrNull()

  private fun newMediaClient(): OkHttpClient =
    TlsSupport.applyTo(CastMediaServer.defaultClient().newBuilder()).build()

  private fun newToken(): String {
    val bytes = ByteArray(24)
    random.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private fun inferSubtitleMime(url: String, label: String): String {
    val lower = url.lowercase()
    return when {
      lower.contains(".srt") || label.lowercase().contains("srt") -> "application/x-subrip"
      else -> "text/vtt"
    }
  }

  private data class PreparedSource(
    val url: String,
    val headers: Map<String, String>,
    val format: CastFormat
  )

  private data class SubtitleRelay(
    val url: String,
    val mime: String
  )

  private val noopListener = object : CastClient.Listener {
    override fun onPlaybackState(state: PlaybackState) = Unit
    override fun onPlaybackEnded(ended: PlaybackEnded) = Unit
    override fun onDisconnected(message: String?) = Unit
  }

  private companion object {
    const val KEY_PHONE_ID = "phone_id"
    const val PROGRESS_SAVE_INTERVAL_MS = 10_000L
  }
}
