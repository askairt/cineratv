package io.github.askairt.cineratv.cast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.askairt.cineratv.CineraApplication
import io.github.askairt.cineratv.MainActivity
import io.github.askairt.cineratv.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Keeps the phone process alive while the TV is pulling media. The service is
 * only a lifetime holder; [CastController] owns the actual session and server.
 */
class CastService : Service() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var collectJob: Job? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null
  private var lastNotificationKey: String? = null

  private val controller: CastController
    get() = (application as CineraApplication).container.castController

  override fun onCreate() {
    super.onCreate()
    createChannel()
    acquireLocks()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        controller.stopCast()
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_TOGGLE -> controller.togglePlayPause()
      ACTION_SEEK_BACK -> controller.seekBy(-30_000L)
      ACTION_SEEK_FORWARD -> controller.seekBy(30_000L)
    }
    ServiceCompat.startForeground(
      this,
      NOTIFICATION_ID,
      buildNotification(controller.state.value),
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
      } else {
        0
      }
    )
    if (collectJob == null) {
      collectJob = scope.launch {
        controller.state.collect { state ->
          updateNotification(state)
        }
      }
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    collectJob?.cancel()
    scope.cancel()
    releaseLocks()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun updateNotification(state: CastUiState) {
    val session = state.session
    val title = session?.title ?: "Cinera TV cast"
    val text = when (session?.phase) {
      CastPhase.CONNECTING -> "Connecting to ${session.receiverName}…"
      CastPhase.PREPARING -> "Preparing ${session.title}…"
      CastPhase.PLAYING -> "Playing on ${session.receiverName}"
      CastPhase.PAUSED -> "Paused on ${session.receiverName}"
      CastPhase.BUFFERING -> "Buffering on ${session.receiverName}"
      CastPhase.RECONNECTING -> "Reconnecting to ${session.receiverName}…"
      CastPhase.ERROR -> session.error ?: "Cast error"
      null -> "Cast ended"
    }
    val key = "$title\u0000$text\u0000${session != null}"
    if (key == lastNotificationKey) return
    lastNotificationKey = key
    val notification = buildNotification(state, title, text)
    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.notify(NOTIFICATION_ID, notification)
  }

  private fun buildNotification(
    state: CastUiState,
    title: String = state.session?.title ?: "Cinera TV cast",
    text: String = "Preparing TV playback"
  ): Notification {
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val contentIntent = PendingIntent.getActivity(
      this,
      1,
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      flags
    )
    val stopIntent = PendingIntent.getService(
      this,
      2,
      Intent(this, CastService::class.java).setAction(ACTION_STOP),
      flags
    )
    val toggleIntent = PendingIntent.getService(
      this,
      3,
      Intent(this, CastService::class.java).setAction(ACTION_TOGGLE),
      flags
    )
    val backIntent = PendingIntent.getService(
      this,
      4,
      Intent(this, CastService::class.java).setAction(ACTION_SEEK_BACK),
      flags
    )
    val forwardIntent = PendingIntent.getService(
      this,
      5,
      Intent(this, CastService::class.java).setAction(ACTION_SEEK_FORWARD),
      flags
    )
    val isPlaying = state.session?.isPlaying == true
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_cast_notification)
      .setContentTitle(title)
      .setContentText(text)
      .setContentIntent(contentIntent)
      .setOngoing(state.session != null)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .addAction(android.R.drawable.ic_media_rew, "Back 30s", backIntent)
      .addAction(
        if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        if (isPlaying) "Pause" else "Play",
        toggleIntent
      )
      .addAction(android.R.drawable.ic_media_ff, "Forward 30s", forwardIntent)
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
      .build()
  }

  private fun createChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ID,
        "TV casting",
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = "Shows the TV cast session and keeps it running."
        setShowBadge(false)
      }
    )
  }

  @Suppress("DEPRECATION")
  private fun acquireLocks() {
    runCatching {
      val power = getSystemService(Context.POWER_SERVICE) as PowerManager
      wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CineraTV:cast").apply {
        setReferenceCounted(false)
        acquire(8 * 60 * 60 * 1000L)
      }
    }
    runCatching {
      val wifi = getSystemService(Context.WIFI_SERVICE) as WifiManager
      wifiLock = wifi.createWifiLock(
        WifiManager.WIFI_MODE_FULL_HIGH_PERF,
        "CineraTV:cast"
      ).apply {
        setReferenceCounted(false)
        acquire()
      }
    }
  }

  private fun releaseLocks() {
    runCatching { wakeLock?.release() }
    runCatching { wifiLock?.release() }
    wakeLock = null
    wifiLock = null
  }

  companion object {
    const val ACTION_START = "io.github.askairt.cineratv.cast.START"
    const val ACTION_STOP = "io.github.askairt.cineratv.cast.STOP"
    const val ACTION_TOGGLE = "io.github.askairt.cineratv.cast.TOGGLE"
    const val ACTION_SEEK_BACK = "io.github.askairt.cineratv.cast.SEEK_BACK"
    const val ACTION_SEEK_FORWARD = "io.github.askairt.cineratv.cast.SEEK_FORWARD"
    private const val CHANNEL_ID = "cinera_cast"
    private const val NOTIFICATION_ID = 4101

    fun start(context: Context) {
      val intent = Intent(context, CastService::class.java).setAction(ACTION_START)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, CastService::class.java))
    }
  }
}
