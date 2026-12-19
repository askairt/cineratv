package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.cast.protocol.CastFormat
import io.github.askairt.cineratv.cast.protocol.CastMessage
import io.github.askairt.cineratv.cast.protocol.CastProtocol
import io.github.askairt.cineratv.cast.protocol.Hello
import io.github.askairt.cineratv.cast.protocol.PairRequest
import io.github.askairt.cineratv.cast.protocol.PairResponse
import io.github.askairt.cineratv.cast.protocol.Play
import io.github.askairt.cineratv.cast.protocol.PlaybackEnded
import io.github.askairt.cineratv.cast.protocol.PlaybackState
import io.github.askairt.cineratv.cast.protocol.TracksState
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastClientTest {

  @Test
  fun pairThenPlayUsesOneControlSocket() = runBlocking {
    val received = LinkedBlockingQueue<CastMessage>()
    val serverClosed = CountDownLatch(1)
    val server = MockWebServer()
    server.enqueue(
      MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          webSocket.send(
            CastProtocol.encode(
              Hello(
                receiverId = "tv-1",
                receiverName = "Test TV",
                requiresPairing = true
              )
            )
          )
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
          val message = CastProtocol.decode(text) ?: return
          received.add(message)
          if (message is PairRequest) {
            webSocket.send(
              CastProtocol.encode(
                PairResponse(
                  ok = true,
                  token = "paired-token",
                  receiverId = "tv-1",
                  receiverName = "Test TV"
                )
              )
            )
          }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
          webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
          serverClosed.countDown()
        }
      })
    )
    server.start()
    val client = CastClient(
      host = server.hostName,
      port = server.port,
      token = null,
      code = "123456",
      phoneId = "phone-1",
      phoneName = "Test Phone",
      listener = object : CastClient.Listener {
        override fun onPlaybackState(state: PlaybackState) = Unit
        override fun onPlaybackEnded(ended: PlaybackEnded) = Unit
        override fun onTracksState(state: TracksState) = Unit
        override fun onDisconnected(message: String?) = Unit
      }
    )
    try {
      val result = client.connect()
      assertTrue(result is CastConnectResult.Connected)
      result as CastConnectResult.Connected
      assertEquals("paired-token", result.token)
      assertEquals("Test TV", result.receiverName)
      assertEquals("123456", (received.poll(3, TimeUnit.SECONDS) as? PairRequest)?.code)

      assertTrue(
        client.send(
          Play(
            sessionId = "s1",
            url = "http://192.168.1.2:5555/c/token/master.m3u8",
            title = "Example",
            format = CastFormat.HLS
          )
        )
      )
      val play = received.poll(3, TimeUnit.SECONDS) as? Play
      assertNotNull(play)
      assertEquals("s1", play?.sessionId)
      assertEquals("Example", play?.title)
    } finally {
      client.close()
      serverClosed.await(2, TimeUnit.SECONDS)
      runCatching { server.shutdown() }
    }
  }
}
