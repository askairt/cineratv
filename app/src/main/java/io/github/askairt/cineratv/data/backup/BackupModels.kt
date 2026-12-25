package io.github.askairt.cineratv.data.backup

import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Contract for the human-readable JSON file written by Settings > Storage &
 * Updates > Backup & Restore.
 *
 * A backup is a **replace** snapshot, not a merge: restoring clears and rewrites
 * the nine settings files below plus the four local Room tables. Kids Mode
 * (`cinera_kids_mode`, which holds the PIN hash) and Simkl (`cinera_simkl_prefs`,
 * which holds OAuth tokens) are deliberately excluded from both export and
 * restore, so a backup never leaks them and a restore never changes them.
 *
 * Values are typed explicitly (`{"type": "int", "value": 2}`) because JSON alone
 * cannot tell an `Int` from a `Long` or a `Float`, and SharedPreferences string
 * sets need their own representation. Unknown/excluded preference files found in
 * an imported document are ignored rather than written.
 */
const val BACKUP_SCHEMA = "cineratv.backup"
const val BACKUP_SCHEMA_VERSION = 1

/** SharedPreferences files that are exported and replaced on restore. */
val BACKUP_PREFS_FILES: List<String> = listOf(
  "cinera_prefs",
  "cinera_theme_prefs",
  "cinera_home_prefs",
  "cinera_player_prefs",
  "cinera_stream_prefs",
  "cinera_providers",
  "cinera_cast",
  "cinera_cast_receivers",
  "cinera_onboarding_prefs"
)

/**
 * Files that hold credentials or lock state and must never be exported or
 * restored. Kept as a named list so tests and the UI copy stay in sync.
 */
val BACKUP_EXCLUDED_PREFS_FILES: List<String> = listOf(
  "cinera_kids_mode",
  "cinera_simkl_prefs"
)

/** One SharedPreferences entry with its original Android type preserved. */
sealed interface BackupPrefValue {
  data class Str(val value: String) : BackupPrefValue
  data class Bool(val value: Boolean) : BackupPrefValue
  data class IntValue(val value: Int) : BackupPrefValue
  data class LongValue(val value: Long) : BackupPrefValue
  data class FloatValue(val value: Float) : BackupPrefValue
  data class StringSet(val value: Set<String>) : BackupPrefValue
}

data class BackupSnapshot(
  val schema: String = BACKUP_SCHEMA,
  val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
  val appVersion: String,
  val exportedAt: String,
  val exportedAtMs: Long,
  val prefs: Map<String, Map<String, BackupPrefValue>>,
  val database: BackupDatabase
)

data class BackupDatabase(
  val libraryItems: List<BackupLibraryItem> = emptyList(),
  val watchHistory: List<BackupWatchHistoryItem> = emptyList(),
  val installedAddons: List<BackupInstalledAddon> = emptyList(),
  val recentStreams: List<BackupRecentStream> = emptyList()
)

data class BackupLibraryItem(
  val id: String,
  val type: String,
  val title: String,
  val posterUrl: String?,
  val backdropUrl: String?,
  val releaseInfo: String,
  val imdbRating: String,
  val description: String,
  val isOpenCinema: Boolean,
  val addedAt: Long
)

data class BackupWatchHistoryItem(
  val key: String,
  val mediaId: String,
  val mediaType: String,
  val episodeId: String?,
  val title: String,
  val subtitle: String,
  val posterUrl: String?,
  val backdropUrl: String?,
  val streamUrl: String?,
  val magnetUri: String?,
  val fileIdx: Int?,
  val positionMs: Long,
  val durationMs: Long,
  val updatedAt: Long,
  val headersJson: String?
)

data class BackupInstalledAddon(
  val id: String,
  val manifestUrl: String,
  val baseUrl: String,
  val name: String,
  val description: String,
  val version: String,
  val logoUrl: String?,
  val resourcesCsv: String,
  val typesCsv: String,
  val enabled: Boolean,
  val installedAt: Long,
  val catalogsJson: String? = null
)

data class BackupRecentStream(
  val id: Long,
  val label: String,
  val uri: String,
  val isMagnet: Boolean,
  val playedAt: Long
)

/** Small, context-free summary shown in the import confirmation dialog. */
data class BackupImportPreview(
  val fileName: String?,
  val appVersion: String,
  val exportedAt: String,
  val exportedAtMs: Long,
  val schemaVersion: Int,
  val libraryCount: Int,
  val historyCount: Int,
  val addonCount: Int,
  val recentStreamCount: Int,
  val prefFileCount: Int
)

fun BackupSnapshot.toPreview(fileName: String? = null): BackupImportPreview = BackupImportPreview(
  fileName = fileName,
  appVersion = appVersion,
  exportedAt = exportedAt,
  exportedAtMs = exportedAtMs,
  schemaVersion = schemaVersion,
  libraryCount = database.libraryItems.size,
  historyCount = database.watchHistory.size,
  addonCount = database.installedAddons.size,
  recentStreamCount = database.recentStreams.size,
  prefFileCount = prefs.keys.count { it in BACKUP_PREFS_FILES }
)

fun LibraryItemEntity.toBackup(): BackupLibraryItem = BackupLibraryItem(
  id = id,
  type = type,
  title = title,
  posterUrl = posterUrl,
  backdropUrl = backdropUrl,
  releaseInfo = releaseInfo,
  imdbRating = imdbRating,
  description = description,
  isOpenCinema = isOpenCinema,
  addedAt = addedAt
)

fun BackupLibraryItem.toEntity(): LibraryItemEntity = LibraryItemEntity(
  id = id,
  type = type,
  title = title,
  posterUrl = posterUrl,
  backdropUrl = backdropUrl,
  releaseInfo = releaseInfo,
  imdbRating = imdbRating,
  description = description,
  isOpenCinema = isOpenCinema,
  addedAt = addedAt
)

fun WatchHistoryEntity.toBackup(): BackupWatchHistoryItem = BackupWatchHistoryItem(
  key = key,
  mediaId = mediaId,
  mediaType = mediaType,
  episodeId = episodeId,
  title = title,
  subtitle = subtitle,
  posterUrl = posterUrl,
  backdropUrl = backdropUrl,
  streamUrl = streamUrl,
  magnetUri = magnetUri,
  fileIdx = fileIdx,
  positionMs = positionMs,
  durationMs = durationMs,
  updatedAt = updatedAt,
  headersJson = headersJson
)

fun BackupWatchHistoryItem.toEntity(): WatchHistoryEntity = WatchHistoryEntity(
  key = key,
  mediaId = mediaId,
  mediaType = mediaType,
  episodeId = episodeId,
  title = title,
  subtitle = subtitle,
  posterUrl = posterUrl,
  backdropUrl = backdropUrl,
  streamUrl = streamUrl,
  magnetUri = magnetUri,
  fileIdx = fileIdx,
  positionMs = positionMs,
  durationMs = durationMs,
  updatedAt = updatedAt,
  headersJson = headersJson
)

fun InstalledAddonEntity.toBackup(): BackupInstalledAddon = BackupInstalledAddon(
  id = id,
  manifestUrl = manifestUrl,
  baseUrl = baseUrl,
  name = name,
  description = description,
  version = version,
  logoUrl = logoUrl,
  resourcesCsv = resourcesCsv,
  typesCsv = typesCsv,
  enabled = enabled,
  installedAt = installedAt,
  catalogsJson = catalogsJson
)

fun BackupInstalledAddon.toEntity(): InstalledAddonEntity = InstalledAddonEntity(
  id = id,
  manifestUrl = manifestUrl,
  baseUrl = baseUrl,
  name = name,
  description = description,
  version = version,
  logoUrl = logoUrl,
  resourcesCsv = resourcesCsv,
  typesCsv = typesCsv,
  enabled = enabled,
  installedAt = installedAt,
  catalogsJson = catalogsJson
)

fun RecentStreamEntity.toBackup(): BackupRecentStream = BackupRecentStream(
  id = id,
  label = label,
  uri = uri,
  isMagnet = isMagnet,
  playedAt = playedAt
)

fun BackupRecentStream.toEntity(): RecentStreamEntity = RecentStreamEntity(
  id = id,
  label = label,
  uri = uri,
  isMagnet = isMagnet,
  playedAt = playedAt
)

/** ISO-8601 UTC stamp stored in `exportedAt`; no java.time on minSdk 23. */
fun backupTimestampIso(ms: Long): String =
  SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    .apply { timeZone = TimeZone.getTimeZone("UTC") }
    .format(Date(ms))

/** Suggested file name for the system "save as" picker. */
fun defaultBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
  val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    .apply { timeZone = TimeZone.getTimeZone("UTC") }
    .format(Date(nowMs))
  return "cinera-backup-$stamp.json"
}
