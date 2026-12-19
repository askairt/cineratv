package io.github.askairt.cineratv.receiver

import io.github.askairt.cineratv.cast.protocol.AuthRequest
import io.github.askairt.cineratv.cast.protocol.AuthResponse
import io.github.askairt.cineratv.cast.protocol.CastFormat
import io.github.askairt.cineratv.cast.protocol.CastMessage
import io.github.askairt.cineratv.cast.protocol.CastProtocol
import io.github.askairt.cineratv.cast.protocol.PairRequest
import io.github.askairt.cineratv.cast.protocol.PairResponse
import io.github.askairt.cineratv.cast.protocol.Play
import io.github.askairt.cineratv.cast.protocol.AspectMode
import io.github.askairt.cineratv.cast.protocol.SetAspect
import io.github.askairt.cineratv.cast.protocol.SetAudio
import io.github.askairt.cineratv.cast.protocol.SetSpeed
import io.github.askairt.cineratv.cast.protocol.SetSubtitle
import io.github.askairt.cineratv.cast.protocol.SetVolume
import java.net.ServerSocket
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastServerTest {

  @Test
  fun pairingReturnsTokenAndThenAcceptsPlay() {
    val identity = FakeIdentity()
    val plays = LinkedBlockingQueue<Play>()
    val port = freePort()
    val server = CastServer(
      store = identity,
      receiverName = "Test TV",
      listener = recordingListener(plays),
      port = port
    )
    assertTrue(server.startBlocking())
    try {
      val code = server.currentPairingCode()
      val client = TestClient(port)
      assertTrue(client.connectBlocking(3, TimeUnit.SECONDS))
      client.send(CastProtocol.encode(PairRequest(code, "phone-1", "Test Phone")))
      val response = client.awaitPairResponse()
      assertTrue(response.ok)
      assertNotNull(response.token)
      assertEquals(response.token, identity.pairedToken)

      client.send(
        CastProtocol.encode(
          Play(
            sessionId = "session-1",
            url = "http://127.0.0.1:9999/c/token/master.m3u8",
            title = "Example",
            format = CastFormat.HLS
          )
        )
      )
      val play = plays.poll(3, TimeUnit.SECONDS)
      assertNotNull(play)
      assertEquals("session-1", play.sessionId)
      assertEquals("Example", play.title)
      client.close()
    } finally {
      server.stop(1000)
    }
  }

  @Test
  fun authReusesSavedToken() {
    val identity = FakeIdentity(pairedToken = "saved-token", pairedName = "Test Phone")
    val plays = LinkedBlockingQueue<Play>()
    val port = freePort()
    val server = CastServer(
      store = identity,
      receiverName = "Test TV",
      listener = recordingListener(plays),
      port = port
    )
    assertTrue(server.startBlocking())
    try {
      val client = TestClient(port)
      assertTrue(client.connectBlocking(3, TimeUnit.SECONDS))
      client.send(CastProtocol.encode(AuthRequest("saved-token", "phone-1", "Test Phone")))
      val response = client.awaitAuthResponse()
      assertTrue(response.ok)
      assertEquals("Test TV", response.receiverName)
      client.send(
        CastProtocol.encode(
          Play(
            sessionId = "session-2",
            url = "http://127.0.0.1:9999/c/token/media",
            title = "Second",
            format = CastFormat.PROGRESSIVE
          )
        )
      )
      val play = plays.poll(3, TimeUnit.SECONDS)
      assertNotNull(play)
      assertEquals("session-2", play.sessionId)
      client.close()
    } finally {
      server.stop(1000)
    }
  }

  @Test
  fun wrongCodeDoesNotPair() {
    val identity = FakeIdentity()
    val port = freePort()
    val server = CastServer(
      store = identity,
      receiverName = "Test TV",
      listener = recordingListener(LinkedBlockingQueue()),
      port = port
    )
    assertTrue(server.startBlocking())
    try {
      val code = server.currentPairingCode()
      val wrong = if (code == "000000") "111111" else "000000"
      val client = TestClient(port)
      assertTrue(client.connectBlocking(3, TimeUnit.SECONDS))
      client.send(CastProtocol.encode(PairRequest(wrong, "phone-1", "Test Phone")))
      val response = client.awaitPairResponse()
      assertTrue(!response.ok)
      assertNull(identity.pairedToken)
      client.close()
    } finally {
      server.stop(1000)
    }
  }

  @Test
  fun controlCommandsReachTheListener() {
    val identity = FakeIdentity(pairedToken = "saved-token", pairedName = "Test Phone")
    val speeds = LinkedBlockingQueue<Float>()
    val volumes = LinkedBlockingQueue<Pair<Float, Boolean>>()
    val aspects = LinkedBlockingQueue<AspectMode>()
    val subtitles = LinkedBlockingQueue<String?>()
    val audios = LinkedBlockingQueue<Pair<Int, Int>>()
    val port = freePort()
    val server = CastServer(
      store = identity,
      receiverName = "Test TV",
      listener = object : CastServer.Listener {
        override fun onPairingChanged() = Unit
        override fun onControllerConnected(phoneName: String) = Unit
        override fun onControllerDisconnected() = Unit
        override fun onPlay(command: Play) = Unit
        override fun onPause(command: io.github.askairt.cineratv.cast.protocol.Pause) = Unit
        override fun onResume(command: io.github.askairt.cineratv.cast.protocol.Resume) = Unit
        override fun onSeek(command: io.github.askairt.cineratv.cast.protocol.Seek) = Unit
        override fun onSetSpeed(command: SetSpeed) {
          speeds.add(command.speed)
        }
        override fun onSetVolume(command: SetVolume) {
          volumes.add(command.volume to command.muted)
        }
        override fun onSetAspect(command: SetAspect) {
          aspects.add(command.mode)
        }
        override fun onSetSubtitle(command: SetSubtitle) {
          subtitles.add(command.subtitleUrl)
        }
        override fun onSetAudio(command: SetAudio) {
          audios.add(command.groupIndex to command.trackIndex)
        }
        override fun onStop(command: io.github.askairt.cineratv.cast.protocol.Stop) = Unit
        override fun onServerError(message: String) = Unit
      },
      port = port
    )
    assertTrue(server.startBlocking())
    try {
      val client = TestClient(port)
      assertTrue(client.connectBlocking(3, TimeUnit.SECONDS))
      client.send(CastProtocol.encode(AuthRequest("saved-token", "phone-1", "Test Phone")))
      assertTrue(client.awaitAuthResponse().ok)
      val session = "session-controls"
      client.send(CastProtocol.encode(SetSpeed(session, 1.5f)))
      client.send(CastProtocol.encode(SetVolume(session, 0.4f, muted = true)))
      client.send(CastProtocol.encode(SetAspect(session, AspectMode.FILL)))
      client.send(
        CastProtocol.encode(
          SetSubtitle(session, "http://phone/sub/1", "application/x-subrip", "en")
        )
      )
      client.send(CastProtocol.encode(SetAudio(session, 2, 1)))

      val speed = speeds.poll(3, TimeUnit.SECONDS)
      assertNotNull(speed)
      assertEquals(1.5f, speed!!, 0.001f)
      assertEquals(0.4f to true, volumes.poll(3, TimeUnit.SECONDS))
      assertEquals(AspectMode.FILL, aspects.poll(3, TimeUnit.SECONDS))
      assertEquals("http://phone/sub/1", subtitles.poll(3, TimeUnit.SECONDS))
      assertEquals(2 to 1, audios.poll(3, TimeUnit.SECONDS))
      client.close()
    } finally {
      server.stop(1000)
    }
  }

  private fun recordingListener(plays: LinkedBlockingQueue<Play>) =
    object : CastServer.Listener {
      override fun onPairingChanged() = Unit
      override fun onControllerConnected(phoneName: String) = Unit
      override fun onControllerDisconnected() = Unit
      override fun onPause(command: io.github.askairt.cineratv.cast.protocol.Pause) = Unit
      override fun onResume(command: io.github.askairt.cineratv.cast.protocol.Resume) = Unit
      override fun onSeek(command: io.github.askairt.cineratv.cast.protocol.Seek) = Unit
      override fun onSetSpeed(command: SetSpeed) = Unit
      override fun onSetVolume(command: SetVolume) = Unit
      override fun onSetAspect(command: SetAspect) = Unit
      override fun onSetSubtitle(command: SetSubtitle) = Unit
      override fun onSetAudio(command: SetAudio) = Unit
      override fun onStop(command: io.github.askairt.cineratv.cast.protocol.Stop) = Unit
      override fun onServerError(message: String) = Unit
      override fun onPlay(command: Play) {
        plays.add(command)
      }
    }

  private class FakeIdentity(
    override var pairedToken: String? = null,
    override var pairedName: String? = null
  ) : ReceiverIdentity {
    override val receiverId: String = "receiver-test"
    override fun savePairing(token: String, phoneName: String) {
      pairedToken = token
      pairedName = phoneName
    }

    override fun clearPairing() {
      pairedToken = null
      pairedName = null
    }
  }

  private class TestClient(port: Int) : WebSocketClient(URI("ws://127.0.0.1:$port/cast")) {
    private val messages = LinkedBlockingQueue<CastMessage>()

    override fun onOpen(handshakedata: ServerHandshake?) = Unit
    override fun onMessage(message: String?) {
      message?.let { CastProtocol.decode(it) }?.let { messages.add(it) }
    }

    override fun onClose(code: Int, reason: String?, remote: Boolean) = Unit
    override fun onError(ex: Exception?) = Unit

    fun send(message: CastMessage) {
      super.send(CastProtocol.encode(message))
    }

    fun awaitPairResponse(): PairResponse = await { it as? PairResponse }

    fun awaitAuthResponse(): AuthResponse = await { it as? AuthResponse }

    private fun <T : Any> await(select: (CastMessage) -> T?): T {
      val deadline = System.currentTimeMillis() + 5_000L
      while (System.currentTimeMillis() < deadline) {
        val message = messages.poll(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS)
          ?: break
        select(message)?.let { return it }
      }
      error("Timed out waiting for the expected message")
    }
  }

  private fun freePort(): Int =
    ServerSocket(0).use { it.localPort }
}
