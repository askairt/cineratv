package io.github.askairt.cineratv.data.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import io.github.askairt.cineratv.BuildConfig
import io.github.askairt.cineratv.CrashReporter
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DiagnosticReport(
  val environment: String,
  val crashLog: String?,
  val recentLogs: String,
  val fullText: String
)

/**
 * Pure-Kotlin formatting, redaction, and GitHub issue URL builder.
 */
object IssueReportBuilder {
  const val GITHUB_NEW_ISSUE_URL = "https://github.com/askairt/cineratv/issues/new"
  const val MAX_URL_BODY_CHARS = 5500

  private val BEARER_PATTERN = Regex("""(?i)\b(Bearer)\s+[A-Za-z0-9._\-+/=]{6,}""")
  private val HEADER_SECRET_PATTERN = Regex("""(?im)^(\s*(?:Authorization|Cookie|Set-Cookie|X-Api-Key)\s*:\s*).+$""")
  private val QUERY_OR_KV_PATTERN = Regex("""(?i)\b(token|api[-_]?key|apikey|password|secret|access_token|refresh_token)=([^\s&"']+)""")

  fun redactSensitive(text: String): String {
    if (text.isBlank()) return text
    return text
      .replace(BEARER_PATTERN) { "${it.groupValues[1]} [REDACTED]" }
      .replace(HEADER_SECRET_PATTERN) { "${it.groupValues[1]}[REDACTED]" }
      .replace(QUERY_OR_KV_PATTERN) { "${it.groupValues[1]}=[REDACTED]" }
  }

  fun buildIssueBody(
    description: String,
    environment: String,
    crashLog: String?,
    recentLogs: String?,
    includeLogs: Boolean = true,
    maxChars: Int = MAX_URL_BODY_CHARS
  ): String {
    val cleanDesc = description.trim().ifBlank { "_Describe what happened and steps to reproduce._" }
    val cleanEnv = environment.trim()

    if (!includeLogs) {
      return buildString {
        appendLine("## Description")
        appendLine(cleanDesc)
        if (cleanEnv.isNotBlank()) {
          appendLine()
          appendLine("## Environment")
          appendLine(cleanEnv)
        }
      }.trimEnd()
    }

    val safeCrash = crashLog?.trim()?.takeIf { it.isNotEmpty() }?.let(::redactSensitive)
    val safeLogs = recentLogs?.trim()?.takeIf { it.isNotEmpty() }?.let(::redactSensitive)

    fun assemble(logsSection: String?): String = buildString {
      appendLine("## Description")
      appendLine(cleanDesc)
      if (cleanEnv.isNotBlank()) {
        appendLine()
        appendLine("## Environment")
        appendLine(cleanEnv)
      }
      if (safeCrash != null) {
        appendLine()
        appendLine("## Last Crash")
        appendLine("```")
        appendLine(safeCrash)
        appendLine("```")
      }
      if (!logsSection.isNullOrBlank()) {
        appendLine()
        appendLine("## Recent Logs")
        appendLine("```")
        appendLine(logsSection)
        appendLine("```")
      }
    }.trimEnd()

    val full = assemble(safeLogs)
    if (maxChars <= 0 || full.length <= maxChars || safeLogs == null) {
      return full.takeIf { maxChars <= 0 || it.length <= maxChars }
        ?: full.take(maxChars)
    }

    val marker = "... (earlier lines truncated; full log copied/saved)"
    val lines = safeLogs.lines()
    // Keep as many trailing (newest) log lines as fit inside maxChars.
    var keepFrom = lines.size
    var currentLen = assemble(marker).length
    for (idx in lines.indices.reversed()) {
      val lineCost = lines[idx].length + 1
      if (currentLen + lineCost > maxChars) break
      currentLen += lineCost
      keepFrom = idx
    }
    val trimmedLogs = if (keepFrom < lines.size) {
      (listOf(marker) + lines.drop(keepFrom)).joinToString("\n")
    } else {
      marker
    }
    val result = assemble(trimmedLogs)
    return if (result.length <= maxChars) result else result.take(maxChars)
  }

  fun buildGitHubIssueUrl(
    title: String,
    body: String,
    labels: List<String> = listOf("bug")
  ): String {
    val params = buildList {
      val cleanTitle = title.trim()
      if (cleanTitle.isNotEmpty()) add("title=${encodeQuery(cleanTitle)}")
      if (body.isNotBlank()) add("body=${encodeQuery(body)}")
      val cleanLabels = labels.map { it.trim() }.filter { it.isNotEmpty() }
      if (cleanLabels.isNotEmpty()) add("labels=${encodeQuery(cleanLabels.joinToString(","))}")
    }
    return if (params.isEmpty()) GITHUB_NEW_ISSUE_URL else "$GITHUB_NEW_ISSUE_URL?${params.joinToString("&")}"
  }

  private fun encodeQuery(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}

/**
 * Collects device/crash/logcat diagnostics and hands them to GitHub or system share sheets.
 */
object IssueReporter {
  private const val REPORTS_DIR = "reports"
  private const val MAX_SAVED_REPORTS = 5

  fun environmentSummary(): String = buildString {
    appendLine("App: Cinera TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})")
    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
    appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    append("ABIs: ${Build.SUPPORTED_ABIS.joinToString().ifBlank { "unknown" }}")
  }

  suspend fun collectReport(context: Context): DiagnosticReport = withContext(Dispatchers.IO) {
    val env = environmentSummary()
    val crash = readLatestCrash(context)
    val logs = captureLogcat()
    val fullText = IssueReportBuilder.buildIssueBody(
      description = "",
      environment = env,
      crashLog = crash,
      recentLogs = logs,
      includeLogs = true,
      maxChars = Int.MAX_VALUE
    )
    DiagnosticReport(
      environment = env,
      crashLog = crash,
      recentLogs = logs,
      fullText = fullText
    )
  }

  private fun readLatestCrash(context: Context): String? {
    CrashReporter.pendingCrash(context)?.let { return it }
    val extFile = runCatching {
      context.getExternalFilesDir(null)?.let { File(it, "last_crash.txt") }
    }.getOrNull()
    return extFile?.takeIf { it.exists() }?.let { file ->
      runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }
  }

  private fun captureLogcat(): String {
    val pid = Process.myPid()
    val pidOutput = runLogcatCommand(listOf("logcat", "-d", "-v", "time", "--pid=$pid", "-t", "250"))
    if (!pidOutput.isNullOrBlank()) return pidOutput.trim()
    val fallback = runLogcatCommand(listOf("logcat", "-d", "-v", "time", "-t", "250"))
    return fallback?.trim().orEmpty().ifBlank { "No logcat lines captured." }
  }

  private fun runLogcatCommand(command: List<String>): String? = runCatching {
    val process = ProcessBuilder(command)
      .redirectErrorStream(true)
      .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val finished = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      process.waitFor(3, TimeUnit.SECONDS).also { done ->
        if (!done) process.destroyForcibly()
      }
    } else {
      process.waitFor()
      true
    }
    if (finished && process.exitValue() == 0) output else null
  }.getOrNull()

  fun saveLogFile(context: Context, content: String): Result<File> = runCatching {
    val baseDir = context.getExternalFilesDir(null) ?: context.filesDir
    val reportsDir = File(baseDir, REPORTS_DIR).apply { mkdirs() }
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val target = File(reportsDir, "cineratv-log-$stamp.txt")
    target.writeText(content)
    pruneOldReports(reportsDir)
    target
  }

  private fun pruneOldReports(dir: File) {
    val files = dir.listFiles { file ->
      file.isFile && file.name.endsWith(".txt", ignoreCase = true)
    }?.sortedByDescending { it.lastModified() } ?: return
    files.drop(MAX_SAVED_REPORTS).forEach { it.delete() }
  }

  fun copyToClipboard(context: Context, text: String): Boolean = runCatching {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      ?: return@runCatching false
    manager.setPrimaryClip(ClipData.newPlainText("Cinera TV Log", text))
    true
  }.getOrDefault(false)

  fun openGitHubIssue(context: Context, url: String): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    true
  }.getOrDefault(false)

  fun shareLogFile(context: Context, file: File, subject: String = "Cinera TV Diagnostic Log"): Boolean =
    runCatching {
      val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
      )
      val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      val chooser = Intent.createChooser(sendIntent, subject)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(chooser)
      true
    }.getOrDefault(false)
}
