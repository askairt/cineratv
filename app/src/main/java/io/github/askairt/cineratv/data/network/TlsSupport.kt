package io.github.askairt.cineratv.data.network

import android.content.Context
import android.util.Log
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Adds the Let's Encrypt ISRG roots to the platform trust store at runtime.
 *
 * Android 6 and 7.0 ship a CA store that predates ISRG Root X1/X2, and
 * `android:networkSecurityConfig` is only honoured from API 24. On those
 * devices catalog calls over Google Trust Services succeed while every poster
 * and provider host behind Let's Encrypt fails with a trust-anchor error, so
 * the app looks half-loaded. This combines the platform trust manager with the
 * bundled ISRG roots and applies the result to every HTTP stack the app owns:
 * OkHttp (Coil, Stremio, CloudStream extensions) and the platform
 * HttpsURLConnection (Media3 playback, WebView helpers).
 */
object TlsSupport {
  private const val TAG = "CineraTls"
  private const val EXTRA_ROOTS_DIR = "tls"

  @Volatile private var appContext: Context? = null
  @Volatile private var installed = false

  private val trustManager: X509TrustManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    buildTrustManager()
  }

  private val sslContext: SSLContext by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    SSLContext.getInstance("TLS").apply {
      init(null, arrayOf(trustManager), null)
    }
  }

  private val socketFactory: SSLSocketFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    TlsSocketFactory(sslContext.socketFactory)
  }

  /** Call once from Application.onCreate before any networking starts. */
  fun init(context: Context) {
    if (appContext == null) {
      synchronized(this) {
        if (appContext == null) appContext = context.applicationContext
      }
    }
    if (installed) return
    synchronized(this) {
      if (installed) return
      runCatching {
        // Resolve the manager eagerly so a broken asset is logged here rather
        // than surfacing later as an image or playback failure.
        trustManager
        HttpsURLConnection.setDefaultSSLSocketFactory(socketFactory)
      }.onFailure { Log.w(TAG, "Could not install extended TLS trust store", it) }
      installed = true
    }
  }

  fun x509TrustManager(): X509TrustManager {
    check(appContext != null) { "TlsSupport.init was not called" }
    return trustManager
  }

  fun sslSocketFactory(): SSLSocketFactory {
    check(appContext != null) { "TlsSupport.init was not called" }
    return socketFactory
  }

  /** Returns a builder that trusts both the platform CAs and the bundled roots. */
  fun applyTo(builder: OkHttpClient.Builder): OkHttpClient.Builder =
    builder
      .sslSocketFactory(sslSocketFactory(), x509TrustManager())
      .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.CLEARTEXT))

  private fun buildTrustManager(): X509TrustManager {
    val systemFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    systemFactory.init(null as KeyStore?)
    val systemManager =
      systemFactory.trustManagers.firstOrNull { it is X509TrustManager } as? X509TrustManager
        ?: throw IllegalStateException("No platform X509TrustManager")

    val extraManager = loadExtraTrustManager() ?: return systemManager
    return CompositeTrustManager(systemManager, extraManager)
  }

  private fun loadExtraTrustManager(): X509TrustManager? {
    val context = appContext ?: return null
    val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
    val certificateFactory = CertificateFactory.getInstance("X.509")
    val assetNames = context.assets.list(EXTRA_ROOTS_DIR).orEmpty()
    var added = 0
    assetNames.forEach { name ->
      if (!name.endsWith(".pem", ignoreCase = true) && !name.endsWith(".crt", ignoreCase = true)) {
        return@forEach
      }
      runCatching {
        context.assets.open("$EXTRA_ROOTS_DIR/$name").use { input ->
          val certificate = certificateFactory.generateCertificate(input) as X509Certificate
          keyStore.setCertificateEntry("extra-root-$added", certificate)
          added++
        }
      }.onFailure { Log.w(TAG, "Skipping unreadable root $name", it) }
    }
    if (added == 0) return null

    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(keyStore)
    return factory.trustManagers.firstOrNull { it is X509TrustManager } as? X509TrustManager
  }

  private class CompositeTrustManager(
    private val system: X509TrustManager,
    private val extra: X509TrustManager
  ) : X509TrustManager {

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
      try {
        system.checkClientTrusted(chain, authType)
      } catch (_: CertificateException) {
        extra.checkClientTrusted(chain, authType)
      }
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
      try {
        system.checkServerTrusted(chain, authType)
      } catch (systemError: CertificateException) {
        try {
          extra.checkServerTrusted(chain, authType)
        } catch (extraError: CertificateException) {
          extraError.addSuppressed(systemError)
          throw extraError
        }
      }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> =
      system.acceptedIssuers + extra.acceptedIssuers
  }

  /**
   * Older Android releases leave TLS 1.2 off the default protocol list for
   * some `HttpsURLConnection` sockets. Enable it explicitly wherever the
   * platform supports it so ExoPlayer and the platform stack can reach hosts
   * that reject TLS 1.0/1.1.
   */
  private class TlsSocketFactory(private val delegate: SSLSocketFactory) : SSLSocketFactory() {

    private fun Socket.enableModernTls(): Socket {
      if (this is SSLSocket) {
        val supported = supportedProtocols.toSet()
        val wanted = listOf("TLSv1.3", "TLSv1.2").filter { it in supported }
        if (wanted.isNotEmpty()) {
          enabledProtocols = (enabledProtocols.toSet() + wanted).toTypedArray()
        }
      }
      return this
    }

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
      delegate.createSocket(s, host, port, autoClose).enableModernTls()

    override fun createSocket(host: String?, port: Int): Socket =
      delegate.createSocket(host, port).enableModernTls()

    override fun createSocket(
      host: String?,
      port: Int,
      localHost: InetAddress?,
      localPort: Int
    ): Socket = delegate.createSocket(host, port, localHost, localPort).enableModernTls()

    override fun createSocket(host: InetAddress?, port: Int): Socket =
      delegate.createSocket(host, port).enableModernTls()

    override fun createSocket(
      address: InetAddress?,
      port: Int,
      localAddress: InetAddress?,
      localPort: Int
    ): Socket = delegate.createSocket(address, port, localAddress, localPort).enableModernTls()
  }
}
