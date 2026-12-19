package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.cast.protocol.AuthRequest
import io.github.askairt.cineratv.cast.protocol.AuthResponse
import io.github.askairt.cineratv.cast.protocol.CastMessage
import io.github.askairt.cineratv.cast.protocol.CastProtocol
import io.github.askairt.cineratv.cast.protocol.Hello
import io.github.askairt.cineratv.cast.protocol.PairRequest
import io.github.askairt.cineratv.cast.protocol.PairResponse
import io.github.askairt.cineratv.cast.protocol.PlaybackEnded
import io.github.askairt.cineratv.cast.protocol.PlaybackState
import io.github.askairt.cineratv.cast.protocol.TracksState
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed interface CastConnectResult {
  data class Connected(
    val token: String?,
    val receiverId: String?,
    val receiverName: String?,
    val pairedDeviceName: String? = null
  ) : CastConnectResult

  data class Failed(val message: String) : CastConnectResult
}

/**
 * One phone-to-TV WebSocket. Pairing and auth both happen on this socket; after
 * the receiver accepts it, the same socket carries playback commands and state.
 */
class CastClient(
  private val host: String,
  private val port: Int,
  private val token: String?,
  private val code: String?,
  private val phoneId: String,
  private val phoneName: String,
  private val listener: Listener
) {
  interface Listener {
    fun onPlaybackState(state: PlaybackState)
    fun onPlaybackEnded(ended: PlaybackEnded)
    fun onTracksState(state: TracksState)
    fun onDisconnected(message: String?)
  }

  private val authResult = CompletableDeferred<CastConnectResult>()
  private val disconnected = AtomicBoolean(false)
  private val closed = AtomicBoolean(false)

  @Volatile private var socket: WebSocket? = null

  suspend fun connect(timeoutMs: Long = 10_000L): CastConnectResult {
    if (closed.get()) return CastConnectResult.Failed("Connection was cancelled")
    val url = runCatching {
      "http://localhost".toHttpUrl().newBuilder()
        .host(host)
        .port(port)
        .encodedPath(CastProtocol.CONTROL_PATH)
        .build()
    }.getOrElse {
      return CastConnectResult.Failed("Invalid receiver address")
    }
    val request = Request.Builder().url(url).build()
    socket = CastHttp.client.newWebSocket(request, socketListener)
    return withTimeoutOrNull(timeoutMs) { authResult.await() }
      ?: run {
        close()
        CastConnectResult.Failed("Timed out connecting to the TV")
      }
  }

  fun send(message: CastMessage): Boolean {
    val current = socket ?: return false
    if (closed.get()) return false
    return runCatching { current.send(CastProtocol.encode(message)) }.getOrDefault(false)
  }

  fun close() {
    if (!closed.compareAndSet(false, true)) return
    if (!authResult.isCompleted) {
      authResult.complete(CastConnectResult.Failed("Connection was cancelled"))
    }
    runCatching { socket?.close(1000, "bye") }
  }

  private val socketListener = object : WebSocketListener() {
    override fun onOpen(webSocket: WebSocket, response: Response) {
      if (closed.get()) {
        webSocket.close(1000, "cancelled")
        return
      }
      when {
        code != null -> webSocket.send(
          CastProtocol.encode(
            PairRequest(
              code = code.filter { it.isDigit() },
              phoneId = phoneId,
              phoneName = phoneName
            )
          )
        )
        token != null -> webSocket.send(
          CastProtocol.encode(
            AuthRequest(token = token, phoneId = phoneId, phoneName = phoneName)
          )
        )
        else -> fail("No pairing code or token")
      }
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
      when (val message = CastProtocol.decode(text)) {
        is Hello -> {
          if (!authResult.isCompleted) {
            // Auth is still in flight. Remember that this is an unpaired receiver
            // so a token-only reconnect can report a useful error instead of a timeout.
            if (message.requiresPairing && token != null) {
              authResult.complete(CastConnectResult.Failed("This TV needs to be paired again"))
            }
          }
        }
        is PairResponse -> {
          if (!message.ok) {
            fail(message.error ?: "The TV rejected the pairing code")
          } else {
            authResult.complete(
              CastConnectResult.Connected(
                token = message.token,
                receiverId = message.receiverId,
                receiverName = message.receiverName
              )
            )
          }
        }
        is AuthResponse -> {
          if (!message.ok) {
            fail(message.error ?: "The TV rejected this phone")
          } else {
            authResult.complete(
              CastConnectResult.Connected(
                token = token,
                receiverId = message.receiverId,
                receiverName = message.receiverName
              )
            )
          }
        }
        is PlaybackState -> listener.onPlaybackState(message)
        is PlaybackEnded -> listener.onPlaybackEnded(message)
        is TracksState -> listener.onTracksState(message)
        else -> Unit
      }
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
      webSocket.close(1000, null)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
      if (!authResult.isCompleted) {
        authResult.complete(CastConnectResult.Failed("TV closed the connection"))
      }
      if (!closed.get()) notifyDisconnected(reason.takeIf { it.isNotBlank() })
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
      if (!authResult.isCompleted) {
        authResult.complete(CastConnectResult.Failed(t.message ?: "Could not reach the TV"))
      }
      if (!closed.get()) notifyDisconnected(t.message ?: "TV connection failed")
    }
  }

  private fun fail(message: String) {
    if (!authResult.isCompleted) {
      authResult.complete(CastConnectResult.Failed(message))
    }
  }

  private fun notifyDisconnected(message: String?) {
    if (disconnected.compareAndSet(false, true)) {
      listener.onDisconnected(message)
    }
  }

  private object CastHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
      .readTimeout(0, TimeUnit.MILLISECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .connectTimeout(10, TimeUnit.SECONDS)
      .pingInterval(15, TimeUnit.SECONDS)
      .build()
  }
}
