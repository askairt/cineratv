package io.github.askairt.cineratv

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves the last uncaught exception so the next launch can show it on screen.
 *
 * TV boxes are often hard to reach with adb, and a startup crash leaves no log
 * behind. The next launch of [MainActivity] shows the saved text until the user
 * closes it.
 */
object CrashReporter {
  private const val FILE_NAME = "last_crash.txt"

  fun install(context: Context) {
    val app = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
      runCatching { write(app, thread, error) }
      previous?.uncaughtException(thread, error)
    }
  }

  private fun crashFile(context: Context): File = File(context.filesDir, FILE_NAME)

  /** Returns the saved crash text, or null when the last launch did not crash. */
  fun pendingCrash(context: Context): String? {
    val file = crashFile(context)
    if (!file.exists()) return null
    return runCatching { file.readText() }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
  }

  fun clearCrash(context: Context) {
    runCatching { crashFile(context).delete() }
  }

  private fun write(context: Context, thread: Thread, error: Throwable) {
    val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    val text = buildString {
      appendLine("Cinera TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) crash report")
      appendLine("Time: $stamp")
      appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
      appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
      appendLine("Thread: ${thread.name}")
      appendLine()
      append(trace)
    }
    crashFile(context).writeText(text)
    // Best-effort copy that a file manager can reach without adb.
    runCatching {
      val dir = context.getExternalFilesDir(null) ?: return@runCatching
      File(dir, FILE_NAME).writeText(text)
    }
  }
}
