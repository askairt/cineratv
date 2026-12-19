package io.github.askairt.cineratv.receiver

import io.github.askairt.cineratv.cast.protocol.AuthRequest
import io.github.askairt.cineratv.cast.protocol.AuthResponse
import io.github.askairt.cineratv.cast.protocol.CastMessage
import io.github.askairt.cineratv.cast.protocol.CastProtocol
import io.github.askairt.cineratv.cast.protocol.Hello
import io.github.askairt.cineratv.cast.protocol.PairRequest
import io.github.askairt.cineratv.cast.protocol.PairResponse
import io.github.askairt.cineratv.cast.protocol.Pause
import io.github.askairt.cineratv.cast.protocol.Play
import io.github.askairt.cineratv.cast.protocol.Resume
import io.github.askairt.cineratv.cast.protocol.Seek
import io.github.askairt.cineratv.cast.protocol.SetAspect
import io.github.askairt.cineratv.cast.protocol.SetAudio
import io.github.askairt.cineratv.cast.protocol.SetSpeed
import io.github.askairt.cineratv.cast.protocol.SetSubtitle
import io.github.askairt.cineratv.cast.protocol.SetVolume
import io.github.askairt.cineratv.cast.protocol.Stop
import io.github.askairt.cineratv.cast.protocol.Unpair
import io.github.askairt.cineratv.cast.protocol.UnpairResponse
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer

/**
 * The TV's control socket. The receiver advertises this port over NSD; the
 * phone connects to it, pairs, and then sends playback commands. Media itself
 * never goes through this socket.
 */
class CastServer(
  private val store: ReceiverIdentity,
  private val receiverName: String,
  private val listener: Listener,
  port: Int = PORT
) : WebSocketServer(InetSocketAddress(port)) {

  interface Listener {
    fun onPairingChanged()
    fun onControllerConnected(phoneName: String)
    fun onControllerDisconnected()
    fun onPlay(command: Play)
    fun onPause(command: Pause)
    fun onResume(command: Resume)
    fun onSeek(command: Seek)
    fun onSetSpeed(command: SetSpeed)
    fun onSetVolume(command: SetVolume)
    fun onSetAspect(command: SetAspect)
    fun onSetSubtitle(command: SetSubtitle)
    fun onSetAudio(command: SetAudio)
    fun onStop(command: Stop)
    fun onServerError(message: String)
  }

  private val random = SecureRandom()
  private val started = CountDownLatch(1)

  @Volatile private var startOk = false
  private var pairingCode: String = newCode()
  private var pairingExpiresAtMs: Long = 0L
  private var failedAttempts: Int = 0
  private var lockoutUntilMs: Long = 0L
  private var authenticated: WebSocket? = null
  private var controllerName: String? = null

  val isPaired: Boolean
    get() = store.pairedToken != null

  val pairedName: String?
    get() = store.pairedName

  val currentControllerName: String?
    get() = controllerName

  @Synchronized
  fun currentPairingCode(): String {
    refreshCodeIfNeededLocked()
    return pairingCode
  }

  /** Called by the TV UI timer so an expired code is replaced on screen. */
  @Synchronized
  fun refreshPairingCodeIfNeeded(): Boolean {
    if (isPaired) return false
    return refreshCodeIfNeededLocked()
  }

  @Synchronized
  fun forgetPairing() {
    store.clearPairing()
    authenticated?.close(1000, "Unpaired")
    authenticated = null
    controllerName = null
    pairingCode = newCode()
    pairingExpiresAtMs = now() + CODE_TTL_MS
    failedAttempts = 0
    lockoutUntilMs = 0L
    listener.onPairingChanged()
  }

  @Synchronized
  fun sendToController(message: CastMessage): Boolean {
    val socket = authenticated ?: return false
    if (!socket.isOpen) return false
    return runCatching { socket.send(CastProtocol.encode(message)) }.isSuccess
  }

  fun startBlocking(): Boolean {
    start()
    return started.await(3, TimeUnit.SECONDS) && startOk
  }

  override fun onStart() {
    startOk = true
    started.countDown()
  }

  override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
    send(conn, Hello(
      receiverId = store.receiverId,
      receiverName = receiverName,
      protocolVersion = CastProtocol.VERSION,
      requiresPairing = !isPaired,
      pairedDeviceName = store.pairedName
    ))
  }

  override fun onMessage(conn: WebSocket, message: String) {
    val decoded = CastProtocol.decode(message) ?: return
    when (decoded) {
      is PairRequest -> handlePair(conn, decoded)
      is AuthRequest -> handleAuth(conn, decoded)
      is Unpair -> handleUnpair(conn, decoded)
      is Play, is Pause, is Resume, is Seek, is SetSpeed, is SetVolume,
      is SetAspect, is SetSubtitle, is SetAudio, is Stop -> {
        if (!isAuthenticated(conn)) return
        when (decoded) {
          is Play -> listener.onPlay(decoded)
          is Pause -> listener.onPause(decoded)
          is Resume -> listener.onResume(decoded)
          is Seek -> listener.onSeek(decoded)
          is SetSpeed -> listener.onSetSpeed(decoded)
          is SetVolume -> listener.onSetVolume(decoded)
          is SetAspect -> listener.onSetAspect(decoded)
          is SetSubtitle -> listener.onSetSubtitle(decoded)
          is SetAudio -> listener.onSetAudio(decoded)
          is Stop -> listener.onStop(decoded)
          else -> Unit
        }
      }
      else -> Unit
    }
  }

  private fun handlePair(conn: WebSocket, request: PairRequest) {
    val response: PairResponse
    synchronized(this) {
      val now = now()
      if (store.pairedToken != null) {
        response = PairResponse(ok = false, error = "This TV is already paired")
      } else if (now < lockoutUntilMs) {
        response = PairResponse(ok = false, error = "Too many attempts. Try again shortly")
      } else {
        refreshCodeIfNeededLocked()
        val submitted = request.code.filter { it.isDigit() }
        if (submitted != pairingCode) {
          failedAttempts++
          if (failedAttempts >= MAX_ATTEMPTS) {
            pairingCode = newCode()
            pairingExpiresAtMs = now + CODE_TTL_MS
            failedAttempts = 0
            lockoutUntilMs = now + LOCKOUT_MS
            listener.onPairingChanged()
          }
          response = PairResponse(ok = false, error = "Invalid pairing code")
        } else {
          val token = newToken()
          store.savePairing(token, request.phoneName.take(80))
          authenticated = conn
          controllerName = request.phoneName.take(80)
          failedAttempts = 0
          lockoutUntilMs = 0L
          pairingExpiresAtMs = 0L
          response = PairResponse(
            ok = true,
            token = token,
            receiverId = store.receiverId,
            receiverName = receiverName
          )
          listener.onPairingChanged()
          listener.onControllerConnected(controllerName.orEmpty())
        }
      }
    }
    send(conn, response)
  }

  private fun handleAuth(conn: WebSocket, request: AuthRequest) {
    val response: AuthResponse
    synchronized(this) {
      val token = store.pairedToken
      if (token.isNullOrBlank()) {
        response = AuthResponse(ok = false, error = "This TV is not paired")
      } else if (request.token != token) {
        response = AuthResponse(ok = false, error = "Pairing token was rejected")
      } else {
        authenticated = conn
        controllerName = request.phoneName.take(80)
        response = AuthResponse(
          ok = true,
          receiverId = store.receiverId,
          receiverName = receiverName
        )
        listener.onControllerConnected(controllerName.orEmpty())
      }
    }
    send(conn, response)
  }

  private fun handleUnpair(conn: WebSocket, request: Unpair) {
    val allowed = synchronized(this) {
      val token = store.pairedToken
      conn == authenticated || (token != null && request.token == token)
    }
    if (!allowed) {
      send(conn, UnpairResponse(ok = false))
      return
    }
    forgetPairing()
    send(conn, UnpairResponse(ok = true))
    conn.close(1000, "Unpaired")
  }

  override fun onClose(conn: WebSocket, code: Int, reason: String?, remote: Boolean) {
    val wasController = synchronized(this) {
      if (authenticated === conn) {
        authenticated = null
        controllerName = null
        true
      } else {
        false
      }
    }
    if (wasController) listener.onControllerDisconnected()
  }

  override fun onError(conn: WebSocket?, ex: Exception) {
    if (conn == null) {
      started.countDown()
      listener.onServerError(ex.message ?: ex::class.java.simpleName)
    }
  }

  private fun isAuthenticated(conn: WebSocket): Boolean =
    synchronized(this) { authenticated === conn }

  private fun refreshCodeIfNeededLocked(): Boolean {
    if (isPaired) return false
    if (pairingExpiresAtMs > now()) return false
    pairingCode = newCode()
    pairingExpiresAtMs = now() + CODE_TTL_MS
    failedAttempts = 0
    listener.onPairingChanged()
    return true
  }

  private fun newCode(): String = random.nextInt(1_000_000).toString().padStart(6, '0')

  private fun newToken(): String {
    val bytes = ByteArray(24)
    random.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private fun now(): Long = System.currentTimeMillis()

  private fun send(conn: WebSocket, message: CastMessage) {
    runCatching { conn.send(CastProtocol.encode(message)) }
  }

  companion object {
    const val PORT = 47800
    private const val CODE_TTL_MS = 5 * 60 * 1000L
    private const val LOCKOUT_MS = 30 * 1000L
    private const val MAX_ATTEMPTS = 5
  }
}
