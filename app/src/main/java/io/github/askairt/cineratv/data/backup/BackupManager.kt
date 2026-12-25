package io.github.askairt.cineratv.data.backup

import android.content.Context
import androidx.room.withTransaction
import io.github.askairt.cineratv.data.local.CineraDatabase
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads and writes the local devices state for Backup & Restore.
 *
 * Export is a snapshot of [BACKUP_PREFS_FILES] plus the four Room tables; the
 * excluded files in [BACKUP_EXCLUDED_PREFS_FILES] are never opened. Restore is
 * **replace** semantics:
 *  - each allowed SharedPreferences file is cleared and rewritten synchronously
 *    (`commit()`) so the state re-attach that follows sees the new values;
 *  - the four Room tables are cleared and refilled inside one Room transaction,
 *    so a failure rolls the whole database back;
 *  - [onSettingsRestored] then re-attaches preference singletons (see
 *    `AppContainer.reloadAfterRestore`) so Compose state and StateFlows repaint.
 *
 * Kids Mode and Simkl files are never touched: a snapshot map that happens to
 * contain them (e.g. a hand-edited file) is ignored because [replacePrefs] only
 * iterates [BACKUP_PREFS_FILES].
 */
class BackupManager(
  private val context: Context,
  private val database: CineraDatabase,
  private val onSettingsRestored: () -> Unit = {}
) {

  /** Builds a snapshot from the current SharedPreferences files and Room tables. */
  suspend fun exportSnapshot(
    appVersion: String,
    nowMs: Long = System.currentTimeMillis()
  ): BackupSnapshot {
    val prefs = LinkedHashMap<String, Map<String, BackupPrefValue>>()
    for (file in BACKUP_PREFS_FILES) {
      val store = context.getSharedPreferences(file, Context.MODE_PRIVATE)
      val all = store.all
      val values = LinkedHashMap<String, BackupPrefValue>()
      for (key in all.keys.sorted()) {
        val value = all[key].toBackupPrefValue() ?: continue
        values[key] = value
      }
      prefs[file] = values
    }
    // Read all four tables in one transaction so the backup cannot contain a
    // library entry without the matching history row written in the same action.
    val databaseSnapshot = database.withTransaction {
      BackupDatabase(
        libraryItems = database.libraryDao().getAll().map { it.toBackup() },
        watchHistory = database.watchHistoryDao().getAll().map { it.toBackup() },
        installedAddons = database.addonDao().getAll().map { it.toBackup() },
        recentStreams = database.recentStreamDao().getAll().map { it.toBackup() }
      )
    }
    return BackupSnapshot(
      schema = BACKUP_SCHEMA,
      schemaVersion = BACKUP_SCHEMA_VERSION,
      appVersion = appVersion,
      exportedAt = backupTimestampIso(nowMs),
      exportedAtMs = nowMs,
      prefs = prefs,
      database = databaseSnapshot
    )
  }

  /**
   * Encodes a fresh snapshot as pretty-printed UTF-8 JSON. Building the bytes
   * before opening the destination document means a failed read/serialization
   * never truncates an existing file the user picked.
   */
  suspend fun exportBytes(
    appVersion: String,
    nowMs: Long = System.currentTimeMillis()
  ): ByteArray = withContext(Dispatchers.IO) {
    BackupCodec.encode(exportSnapshot(appVersion, nowMs)).toByteArray(Charsets.UTF_8)
  }

  /** Encodes a fresh snapshot and writes it to [stream]. */
  suspend fun exportTo(
    stream: OutputStream,
    appVersion: String,
    nowMs: Long = System.currentTimeMillis()
  ) {
    withContext(Dispatchers.IO) {
      stream.write(exportBytes(appVersion, nowMs))
      stream.flush()
    }
  }

  /**
   * Reads and validates a backup from [stream]. Throws [BackupFormatException]
   * with a user-facing message when the file is empty, too large, malformed or
   * incompatible. Nothing on the device is changed here.
   */
  suspend fun readImport(stream: InputStream): BackupSnapshot = withContext(Dispatchers.IO) {
    val bytes = readLimited(stream)
    BackupCodec.decode(bytes.toString(Charsets.UTF_8))
  }

  /**
   * Replaces the local database and allowed settings files with [snapshot], then
   * runs [onSettingsRestored]. Throws [BackupRestoreException] describing what
   * was and was not applied when a write fails.
   */
  suspend fun applyRestore(snapshot: BackupSnapshot) {
    if (snapshot.schema != BACKUP_SCHEMA || snapshot.schemaVersion !in 1..BACKUP_SCHEMA_VERSION) {
      throw BackupRestoreException(
        "This backup format is not supported by this version of Cinera TV."
      )
    }

    val databaseResult = runCatching { replaceDatabase(snapshot.database) }
    if (databaseResult.isFailure) {
      throw BackupRestoreException(
        "Restore failed while replacing the library, history and add-ons. " +
          "Your current data and settings were left unchanged.",
        databaseResult.exceptionOrNull()
      )
    }

    val prefsResult = runCatching { replacePrefs(snapshot.prefs) }
    if (prefsResult.isFailure) {
      throw BackupRestoreException(
        "Your library, history and add-ons were restored, but the settings could not be saved. " +
          "Try restoring the same file again.",
        prefsResult.exceptionOrNull()
      )
    }

    val reloadResult = runCatching { onSettingsRestored() }
    if (reloadResult.isFailure) {
      throw BackupRestoreException(
        "Your data and settings were restored, but they could not be reloaded into the app. " +
          "Restart Cinera TV to apply the restored settings.",
        reloadResult.exceptionOrNull()
      )
    }
  }

  private suspend fun replaceDatabase(databaseSnapshot: BackupDatabase) {
    database.withTransaction {
      database.libraryDao().clearAll()
      database.watchHistoryDao().clearAll()
      database.addonDao().clearAll()
      database.recentStreamDao().clearAll()

      val library = databaseSnapshot.libraryItems.map { it.toEntity() }
      if (library.isNotEmpty()) database.libraryDao().insertAll(library)
      val history = databaseSnapshot.watchHistory.map { it.toEntity() }
      if (history.isNotEmpty()) database.watchHistoryDao().insertAll(history)
      val addons = databaseSnapshot.installedAddons.map { it.toEntity() }
      if (addons.isNotEmpty()) database.addonDao().insertAll(addons)
      val recent = databaseSnapshot.recentStreams.map { it.toEntity() }
      if (recent.isNotEmpty()) database.recentStreamDao().insertAll(recent)
    }
  }

  private fun replacePrefs(prefs: Map<String, Map<String, BackupPrefValue>>) {
    for (file in BACKUP_PREFS_FILES) {
      val values = prefs[file]
        ?: throw BackupRestoreException("The backup is missing the \"$file\" settings file.")
      val store = context.getSharedPreferences(file, Context.MODE_PRIVATE)
      val editor = store.edit().clear()
      for ((key, value) in values) {
        when (value) {
          is BackupPrefValue.Str -> editor.putString(key, value.value)
          is BackupPrefValue.Bool -> editor.putBoolean(key, value.value)
          is BackupPrefValue.IntValue -> editor.putInt(key, value.value)
          is BackupPrefValue.LongValue -> editor.putLong(key, value.value)
          is BackupPrefValue.FloatValue -> editor.putFloat(key, value.value)
          is BackupPrefValue.StringSet -> editor.putStringSet(key, HashSet(value.value))
        }
      }
      if (!editor.commit()) {
        throw IOException("Could not write the \"$file\" settings file.")
      }
    }
  }

  private fun readLimited(
    stream: InputStream,
    maxBytes: Int = MAX_BACKUP_BYTES
  ): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
      val read = stream.read(buffer)
      if (read < 0) break
      total += read
      if (total > maxBytes) {
        throw BackupFormatException(
          "This backup file is too large to restore (limit ${maxBytes / (1024 * 1024)} MB)."
        )
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  private fun Any?.toBackupPrefValue(): BackupPrefValue? = when (this) {
    is String -> BackupPrefValue.Str(this)
    is Boolean -> BackupPrefValue.Bool(this)
    is Int -> BackupPrefValue.IntValue(this)
    is Long -> BackupPrefValue.LongValue(this)
    is Float -> BackupPrefValue.FloatValue(this)
    is Set<*> -> BackupPrefValue.StringSet(filterIsInstance<String>().toSet())
    else -> null
  }

  private companion object {
    const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
  }
}
