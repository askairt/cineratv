package io.github.askairt.cineratv.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.askairt.cineratv.data.network.TlsSupport
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Latest GitHub release of Cinera TV, reduced to what the updater needs. */
data class UpdateInfo(
  val version: String,
  val tagName: String,
  val title: String,
  val changelog: String,
  val apkUrl: String?,
  val apkSizeBytes: Long,
  val htmlUrl: String,
  val forceUpdate: Boolean = false,
  val minVersion: String? = null
)

/**
 * Parses the GitHub "latest release" JSON and compares versions.
 *
 * Kept free of Android and network calls so it can be unit tested as is.
 */
object AppUpdateParser {
  const val RELEASES_API_URL =
    "https://api.github.com/repos/askairt/cineratv/releases/latest"

  /** ABIs a release may ship split APKs for, most specific first. */
  private val SPLIT_ABIS = listOf(
    "arm64-v8a",
    "armeabi-v7a",
    "armeabi",
    "x86_64",
    "x86",
    "mips64",
    "mips",
    "riscv64"
  )

  private data class Asset(val name: String, val url: String, val size: Long)

  /**
   * Parses a GitHub release payload and picks the best phone APK for this device.
   *
   * When [supportedAbis] is non-empty the matching ABI split is preferred in the
   * device's preference order, falling back to the universal APK and then to the
   * legacy single-APK selection. The TV receiver APK is always ignored.
   */
  fun parseRelease(
    jsonText: String,
    supportedAbis: List<String> = emptyList()
  ): UpdateInfo? {
    val root = runCatching {
      Json.parseToJsonElement(jsonText) as? JsonObject
    }.getOrNull() ?: return null
    val tagName = root.string("tag_name").trim()
    val version = normalizeVersion(tagName)
    if (version.isEmpty()) return null

    val assets = runCatching { root["assets"]?.jsonArray }.getOrNull()
      ?.mapNotNull { element ->
        val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
        val name = obj.string("name")
        if (!name.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
        // The release also ships a TV receiver APK. Its name can sort before
        // the phone APK, so never simply take the first .apk asset.
        if (name.contains("receiver", ignoreCase = true)) return@mapNotNull null
        val url = obj.string("browser_download_url")
        if (url.isBlank()) return@mapNotNull null
        Asset(name = name, url = url, size = obj.string("size").toLongOrNull() ?: 0L)
      }
      .orEmpty()
    val apk = selectApk(assets, version, supportedAbis)
    val title = root.string("name").trim().ifBlank { "Cinera TV $tagName" }
    val rawBody = root.string("body")
    val forceUpdate = FORCE_UPDATE_DIRECTIVE.containsMatchIn(rawBody) ||
      FORCE_UPDATE_TAG.containsMatchIn(rawBody) ||
      FORCE_UPDATE_TAG.containsMatchIn(title)
    val minVersion = MIN_VERSION_DIRECTIVE.find(rawBody)
      ?.groupValues
      ?.getOrNull(1)
      ?.let(::normalizeVersion)
      ?.takeIf { it.isNotEmpty() }

    return UpdateInfo(
      version = version,
      tagName = tagName,
      title = title,
      changelog = cleanChangelog(rawBody),
      apkUrl = apk?.url,
      apkSizeBytes = apk?.size ?: 0L,
      htmlUrl = root.string("html_url"),
      forceUpdate = forceUpdate,
      minVersion = minVersion
    )
  }

  private val FORCE_UPDATE_DIRECTIVE =
    Regex("""(?i)(?:<!--\s*)?force[-_ ]?update\s*:\s*true(?:\s*-->)?""")
  private val FORCE_UPDATE_TAG =
    Regex("""(?i)\[(?:force[-_ ]?update|forced|required)\]""")
  private val MIN_VERSION_DIRECTIVE =
    Regex("""(?i)(?:<!--\s*)?min[-_ ]?version\s*:\s*v?([0-9][0-9A-Za-z._-]*)(?:\s*-->)?""")
  private val HTML_DIRECTIVE_LINE =
    Regex("""(?i)^\s*<!--[^>]*(?:force[-_ ]?update|min[-_ ]?version)[^>]*-->\s*$""")
  private val BARE_DIRECTIVE_LINE =
    Regex("""(?i)^\s*(?:force[-_ ]?update\s*:\s*(?:true|false)|min[-_ ]?version\s*:\s*v?[0-9][0-9A-Za-z._-]*)\s*$""")

  private fun cleanChangelog(rawBody: String): String =
    rawBody
      .lines()
      .filterNot { line ->
        HTML_DIRECTIVE_LINE.matches(line) || BARE_DIRECTIVE_LINE.matches(line)
      }
      .joinToString("\n")
      .trim()

  /**
   * Picks the phone APK: ABI split matching [supportedAbis] in preference order,
   * then the universal (non-ABI) APK for [version], then any non-receiver APK.
   */
  private fun selectApk(
    assets: List<Asset>,
    version: String,
    supportedAbis: List<String>
  ): Asset? {
    val appAssets = assets.filter { it.name.startsWith("CineraTV-", ignoreCase = true) }

    for (abi in supportedAbis) {
      val normalized = abi.trim().lowercase()
      if (normalized.isEmpty()) continue
      val match = appAssets.firstOrNull { asset ->
        asset.name.contains(version, ignoreCase = true) &&
          hasAbiSuffix(asset.name, normalized)
      }
      if (match != null) return match
    }

    val universal = appAssets.firstOrNull { asset ->
      asset.name.contains(version, ignoreCase = true) && !hasAnyAbiSuffix(asset.name)
    }
    if (universal != null) return universal

    return assets.maxByOrNull { legacyScore(it.name, version) }
  }

  /**
   * True when [name] ends with `-<abi>-release.apk` or `-<abi>.apk`. The trailing
   * separator keeps `x86` from matching `x86_64`.
   */
  private fun hasAbiSuffix(name: String, abi: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith("-$abi-release.apk") || lower.endsWith("-$abi.apk")
  }

  private fun hasAnyAbiSuffix(name: String): Boolean =
    SPLIT_ABIS.any { abi -> hasAbiSuffix(name, abi) }

  private fun legacyScore(name: String, version: String): Int = when {
    name.startsWith("CineraTV-", ignoreCase = true) &&
      name.contains(version, ignoreCase = true) -> 3
    name.startsWith("CineraTV-", ignoreCase = true) -> 2
    else -> 1
  }

  private fun JsonObject.string(key: String): String =
    runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()

  fun normalizeVersion(version: String): String =
    version.trim().removePrefix("v").removePrefix("V")

  /** Numeric parts of a semantic version; suffixes like "-beta.1" are ignored. */
  internal fun versionParts(version: String): List<Int> =
    normalizeVersion(version).let { normalized ->
      val dateRelease = DATE_RELEASE.matchEntire(normalized)
      if (dateRelease != null) {
        listOf(
          dateRelease.groupValues[1].toInt(),
          dateRelease.groupValues[2].toInt()
        )
      } else {
        normalized
          .substringBefore('-')
          .substringBefore('+')
          .split('.')
          .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
      }
    }

  private val DATE_RELEASE = Regex("""^(\d{6})-(\d{2,4})$""")

  /** True when [candidate] is a strictly higher version than [current]. */
  fun isNewer(candidate: String, current: String): Boolean {
    val a = versionParts(candidate)
    val b = versionParts(current)
    val size = maxOf(a.size, b.size)
    for (i in 0 until size) {
      val left = a.getOrElse(i) { 0 }
      val right = b.getOrElse(i) { 0 }
      if (left != right) return left > right
    }
    return false
  }

  /**
   * True when updating from [currentVersion] to [info] is mandatory: either the
   * release explicitly requests a forced update or [currentVersion] is older
   * than [UpdateInfo.minVersion]. Never forces if [info] is not newer.
   */
  fun isForced(info: UpdateInfo, currentVersion: String): Boolean {
    if (!isNewer(info.version, currentVersion)) return false
    if (info.forceUpdate) return true
    val minVer = info.minVersion?.takeIf { it.isNotBlank() } ?: return false
    return isNewer(minVer, currentVersion)
  }
}

/** Fetches the latest GitHub release and downloads its APK. */
class AppUpdateManager(
  context: Context,
  private val client: OkHttpClient = defaultClient()
) {
  private val appContext = context.applicationContext

  suspend fun fetchLatestRelease(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val request = Request.Builder()
        .url(AppUpdateParser.RELEASES_API_URL)
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "CineraTV-Android")
        .build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("GitHub answered HTTP ${response.code}")
        }
        val body = response.body.string()
        AppUpdateParser.parseRelease(body, Build.SUPPORTED_ABIS.toList())
          ?: throw IOException("Latest release has no version tag")
      }
    }
  }

  suspend fun downloadApk(
    info: UpdateInfo,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val url = info.apkUrl ?: throw IOException("This release has no APK file")
      val dir = File(
        appContext.getExternalFilesDir(null) ?: appContext.filesDir,
        UPDATES_DIR
      ).apply { mkdirs() }
      val target = File(dir, "CineraTV-${info.version}.apk")
      val temp = File(dir, "CineraTV-${info.version}.apk.part")

      val request = Request.Builder()
        .url(url)
        .header("User-Agent", "CineraTV-Android")
        .build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("Download failed with HTTP ${response.code}")
        }
        val body = response.body
        val total = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
        temp.delete()
        body.byteStream().use { input ->
          temp.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
              val read = input.read(buffer)
              if (read < 0) break
              output.write(buffer, 0, read)
              done += read
              onProgress(done, total)
            }
          }
        }
      }
      if (temp.length() <= 0L) throw IOException("Downloaded APK is empty")
      // Never replace the known-good file until the new download proves it is
      // the phone app signed by the same developer certificate.
      verifyApkFile(temp).getOrThrow()
      target.delete()
      if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
      }
      pruneOldApks(dir, keep = target)
      target
    }
  }

  /**
   * Checks that [file] is a valid APK for this app, not the TV receiver or an
   * unrelated package, and that its signer matches the installed app. A failed
   * check must abort installation.
   */
  fun verifyApkFile(file: File): Result<Unit> = runCatching {
    if (!file.exists()) throw IOException("Downloaded update file is missing")
    val pm = appContext.packageManager
    @Suppress("DEPRECATION")
    val archive = pm.getPackageArchiveInfo(file.absolutePath, signingFlags())
      ?: error("Downloaded file is not a valid Android package")
    if (archive.packageName != appContext.packageName) {
      error("Downloaded APK is ${archive.packageName}, not ${appContext.packageName}")
    }
    val installedDigests = installedSignerDigests()
    val candidateDigests = signerDigests(archive)
    if (candidateDigests.isEmpty()) {
      error("Downloaded APK has no signing certificate")
    }
    if (installedDigests.isNotEmpty() && candidateDigests.intersect(installedDigests).isEmpty()) {
      error("Downloaded APK is signed by a different developer certificate")
    }
  }

  private fun signingFlags(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      PackageManager.GET_SIGNING_CERTIFICATES
    } else {
      @Suppress("DEPRECATION")
      PackageManager.GET_SIGNATURES
    }

  private fun installedSignerDigests(): Set<String> {
    val pm = appContext.packageManager
    @Suppress("DEPRECATION")
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    } else {
      pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
    }
    return signerDigests(info)
  }

  private fun signerDigests(info: PackageInfo): Set<String> {
    val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      info.signingInfo?.apkContentsSigners ?: emptyArray()
    } else {
      @Suppress("DEPRECATION")
      info.signatures ?: emptyArray()
    }
    return signatures.map { digest(it.toByteArray()) }.toSet()
  }

  private fun digest(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }

  /** Drops the oldest downloaded APKs but keeps the new one and the last one. */
  private fun pruneOldApks(dir: File, keep: File) {
    val apks = dir.listFiles { file ->
      file.isFile && file.name.endsWith(".apk", ignoreCase = true)
    }?.sortedByDescending { it.lastModified() } ?: return
    apks
      .filter { it.absolutePath != keep.absolutePath }
      .drop(1)
      .forEach { it.delete() }
    dir.listFiles { file ->
      file.isFile && file.name.endsWith(".part", ignoreCase = true)
    }?.forEach { it.delete() }
  }

  /** True when the system allows this app to install packages (always true below API 26). */
  fun canRequestPackageInstalls(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
      appContext.packageManager.canRequestPackageInstalls()

  /** Opens the system screen where the user allows installs from this app. */
  fun openInstallPermissionSettings(): Boolean {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${appContext.packageName}")
      )
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
      appContext.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  /** Hands the downloaded APK to the system package installer. */
  fun installApk(file: File): Result<Unit> = runCatching {
    if (!file.exists()) throw IOException("Downloaded update file is missing")
    verifyApkFile(file).getOrThrow()
    val uri = FileProvider.getUriForFile(
      appContext,
      "${appContext.packageName}.fileprovider",
      file
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    appContext.startActivity(intent)
  }

  companion object {
    const val UPDATES_DIR = "updates"

    fun defaultClient(): OkHttpClient = TlsSupport.applyTo(
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
    ).build()
  }
}
