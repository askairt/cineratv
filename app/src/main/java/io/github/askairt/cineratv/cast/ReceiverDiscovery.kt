package io.github.askairt.cineratv.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import io.github.askairt.cineratv.cast.protocol.CastProtocol
import java.util.ArrayDeque

/**
 * Discovers receiver apps advertising `_cineratv._tcp`. NSD's resolve API only
 * handles one request at a time, so resolved callbacks are queued here.
 */
class ReceiverDiscovery(context: Context) {

  interface Listener {
    fun onReceivers(receivers: List<DiscoveredReceiver>)
    fun onError(message: String)
    fun onDiscoveryState(active: Boolean)
  }

  private val appContext = context.applicationContext
  private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
  private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

  private val found = linkedMapOf<String, DiscoveredReceiver>()
  private val byServiceName = mutableMapOf<String, String>()
  private val resolveQueue = ArrayDeque<NsdServiceInfo>()
  private var resolving = false
  private var running = false
  private var multicastLock: WifiManager.MulticastLock? = null
  private var listener: Listener? = null

  private val discoveryListener = object : NsdManager.DiscoveryListener {
    override fun onDiscoveryStarted(regType: String?) {
      listener?.onDiscoveryState(true)
    }

    override fun onServiceFound(service: NsdServiceInfo?) {
      if (service == null) return
      synchronized(this@ReceiverDiscovery) {
        resolveQueue.addLast(service)
      }
      resolveNext()
    }

    override fun onServiceLost(service: NsdServiceInfo?) {
      val name = service?.serviceName ?: return
      synchronized(this@ReceiverDiscovery) {
        val host = byServiceName.remove(name)
        if (host != null) found.remove(host)
      }
      notifyListeners()
    }

    override fun onDiscoveryStopped(serviceType: String?) {
      listener?.onDiscoveryState(false)
    }

    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
      running = false
      listener?.onDiscoveryState(false)
      listener?.onError("Discovery failed ($errorCode)")
    }

    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
      listener?.onDiscoveryState(false)
    }
  }

  private val resolveListener = object : NsdManager.ResolveListener {
    override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
      synchronized(this@ReceiverDiscovery) { resolving = false }
      resolveNext()
    }

    override fun onServiceResolved(serviceInfo: NsdServiceInfo?) {
      val info = serviceInfo
      val host = info?.host?.hostAddress?.substringBefore('%')
      if (info != null && host != null && info.port > 0) {
        val friendlyName = info.attributes["name"]?.toString(Charsets.UTF_8)
          ?.takeIf { it.isNotBlank() }
          ?: info.serviceName
        val receiverId = info.attributes["id"]?.toString(Charsets.UTF_8)
          ?.takeIf { it.isNotBlank() }
        synchronized(this@ReceiverDiscovery) {
          val key = "$host:${info.port}"
          found[key] = DiscoveredReceiver(friendlyName, host, info.port, receiverId)
          byServiceName[info.serviceName] = key
          resolving = false
        }
        notifyListeners()
      } else {
        synchronized(this@ReceiverDiscovery) { resolving = false }
      }
      resolveNext()
    }
  }

  fun start(listener: Listener) {
    if (running) return
    val manager = nsdManager
    if (manager == null) {
      listener.onError("Network service discovery is unavailable")
      return
    }
    this.listener = listener
    running = true
    acquireMulticastLock()
    try {
      manager.discoverServices(
        CastProtocol.SERVICE_TYPE,
        NsdManager.PROTOCOL_DNS_SD,
        discoveryListener
      )
    } catch (t: Throwable) {
      running = false
      releaseMulticastLock()
      listener.onDiscoveryState(false)
      listener.onError(t.message ?: "Discovery could not start")
    }
  }

  fun stop() {
    if (!running) return
    running = false
    listener?.onDiscoveryState(false)
    runCatching { nsdManager?.stopServiceDiscovery(discoveryListener) }
    synchronized(this) {
      resolveQueue.clear()
      resolving = false
    }
    releaseMulticastLock()
  }

  private fun resolveNext() {
    val service: NsdServiceInfo
    synchronized(this) {
      if (!running || resolving || resolveQueue.isEmpty()) return
      resolving = true
      service = resolveQueue.removeFirst()
    }
    try {
      @Suppress("DEPRECATION")
      nsdManager?.resolveService(service, resolveListener)
    } catch (t: Throwable) {
      synchronized(this) { resolving = false }
      resolveNext()
    }
  }

  private fun notifyListeners() {
    val list = synchronized(this) {
      found.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
    listener?.onReceivers(list)
  }

  private fun acquireMulticastLock() {
    runCatching {
      val lock = wifiManager?.createMulticastLock("cineratv-discovery") ?: return
      lock.setReferenceCounted(false)
      lock.acquire()
      multicastLock = lock
    }
  }

  private fun releaseMulticastLock() {
    runCatching { multicastLock?.release() }
    multicastLock = null
  }
}
