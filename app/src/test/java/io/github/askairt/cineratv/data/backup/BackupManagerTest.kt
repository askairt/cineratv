package io.github.askairt.cineratv.data.backup

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.askairt.cineratv.data.local.CineraDatabase
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric coverage for the device side of Backup & Restore: real
 * SharedPreferences and an in-memory Room database, verifying replace semantics,
 * transaction rollback, excluded-file safety and the re-attach callback.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupManagerTest {

  private lateinit var context: Context
  private lateinit var database: CineraDatabase
  private var reloadCount = 0
  private lateinit var manager: BackupManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    clearPrefs()
    database = openDatabase()
    reloadCount = 0
    manager = BackupManager(context, database) { reloadCount++ }
  }

  @After
  fun tearDown() {
    database.close()
  }

  // --- export ---

  @Test
  fun `export captures allowed prefs and all tables but never kids mode or simkl`() {
    seedSourceState()
    setSensitiveSentinels()
    seedSourceRows()

    val raw = exportToString(manager, appVersion = "261225-0022", nowMs = 1_797_000_000_000L)

    assertFalse("Kids Mode PIN hash must not leak", raw.contains("kids-pin-hash-sentinel"))
    assertFalse("Simkl access token must not leak", raw.contains("simkl-access-sentinel"))
    assertFalse("Simkl refresh token must not leak", raw.contains("simkl-refresh-sentinel"))
    assertFalse(raw.contains("cinera_kids_mode"))
    assertFalse(raw.contains("cinera_simkl_prefs"))

    val snapshot = BackupCodec.decode(raw)
    assertEquals(BACKUP_SCHEMA, snapshot.schema)
    assertEquals(BACKUP_SCHEMA_VERSION, snapshot.schemaVersion)
    assertEquals("261225-0022", snapshot.appVersion)
    assertEquals("2026-12-11T14:40:00Z", snapshot.exportedAt)
    assertEquals(1_797_000_000_000L, snapshot.exportedAtMs)
    assertEquals(BACKUP_PREFS_FILES.toSet(), snapshot.prefs.keys)

    val cinera = snapshot.prefs.getValue("cinera_prefs")
    assertEquals(BackupPrefValue.Str("YELLOW"), cinera["player_subtitle_color"])
    assertEquals(BackupPrefValue.Str("XLARGE"), cinera["player_subtitle_size"])
    assertEquals(BackupPrefValue.Str("SOLID"), cinera["player_subtitle_background"])
    assertEquals(BackupPrefValue.Bool(true), cinera["flag"])
    assertEquals(BackupPrefValue.IntValue(7), cinera["retries"])
    assertEquals(BackupPrefValue.LongValue(1_700_000_000_123L), cinera["last_scan"])
    assertEquals(BackupPrefValue.FloatValue(1.25f), cinera["ratio"])
    assertEquals(
      BackupPrefValue.StringSet(setOf("4K", "1080p")),
      cinera["allowed_qualities"]
    )
    assertEquals(
      BackupPrefValue.Str("LIGHT"),
      snapshot.prefs.getValue("cinera_theme_prefs")["theme_mode"]
    )
    assertEquals(
      BackupPrefValue.Bool(false),
      snapshot.prefs.getValue("cinera_home_prefs")["show_trending"]
    )
    assertEquals(
      BackupPrefValue.StringSet(setOf("Dubbindo", "StreamPlay")),
      snapshot.prefs.getValue("cinera_providers")["disabled_providers"]
    )

    assertEquals(2, snapshot.database.libraryItems.size)
    assertEquals(2, snapshot.database.watchHistory.size)
    assertEquals(2, snapshot.database.installedAddons.size)
    assertEquals(2, snapshot.database.recentStreams.size)
    assertEquals("tt0111161", snapshot.database.libraryItems.first().id)
    assertEquals(7, snapshot.database.watchHistory.first().fileIdx)
    assertEquals("com.stremio.torrentio.addon", snapshot.database.installedAddons.first().id)
    // recent_streams is exported newest-played first.
    assertEquals(listOf(2L, 1L), snapshot.database.recentStreams.map { it.id })
    assertEquals(true, snapshot.database.recentStreams.first { it.id == 1L }.isMagnet)
  }

  // --- restore: replace semantics ---

  @Test
  fun `restore replaces settings and tables and leaves kids mode and simkl untouched`() {
    seedSourceState()
    seedSourceRows()
    val backup = BackupCodec.decode(
      exportToString(manager, appVersion = "261225-0022", nowMs = 1_797_000_000_000L)
    )

    // Change the device: different allowed prefs, a stale key and different rows.
    seedDeviceState()
    setSensitiveSentinels()
    seedDeviceRows()

    runBlocking { manager.applyRestore(backup) }

    assertEquals(1, reloadCount)
    assertPrefsMatch(backup)
    assertDatabaseMatches(backup.database)

    // The stale key from the old state is gone, proving files are replaced.
    val cinera = context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)
    assertFalse(cinera.contains("stale_key"))
    assertEquals("YELLOW", cinera.getString("player_subtitle_color", null))
    assertEquals(setOf("4K", "1080p"), cinera.getStringSet("allowed_qualities", null))

    // Sensitive files were never part of the snapshot and are untouched.
    val kids = context.getSharedPreferences("cinera_kids_mode", Context.MODE_PRIVATE)
    assertEquals(true, kids.getBoolean("enabled", false))
    assertEquals("kids-pin-hash-sentinel", kids.getString("pin_hash", null))
    assertEquals(true, kids.getBoolean("start_in_kids_mode", false))
    val simkl = context.getSharedPreferences("cinera_simkl_prefs", Context.MODE_PRIVATE)
    assertEquals("simkl-client-sentinel", simkl.getString("simkl_client_id", null))
    assertEquals("simkl-access-sentinel", simkl.getString("simkl_access_token", null))
    assertEquals("simkl-refresh-sentinel", simkl.getString("simkl_refresh_token", null))
    assertEquals("Sentinel", simkl.getString("simkl_account_name", null))
    assertEquals(false, simkl.getBoolean("simkl_auto_sync", true))
  }

  @Test
  fun `restore ignores excluded pref files even if a snapshot map carries them`() {
    seedSourceState()
    seedSourceRows()
    val export = runBlocking { manager.exportSnapshot("261225-0022") }
    val tampered = export.copy(
      prefs = export.prefs + mapOf(
        "cinera_kids_mode" to mapOf(
          "enabled" to BackupPrefValue.Bool(false),
          "pin_hash" to BackupPrefValue.Str(""),
          "start_in_kids_mode" to BackupPrefValue.Bool(false)
        ),
        "cinera_simkl_prefs" to mapOf(
          "simkl_access_token" to BackupPrefValue.Str("tampered"),
          "simkl_refresh_token" to BackupPrefValue.Str("tampered")
        )
      )
    )
    setSensitiveSentinels()

    runBlocking { manager.applyRestore(tampered) }

    val kids = context.getSharedPreferences("cinera_kids_mode", Context.MODE_PRIVATE)
    assertEquals(true, kids.getBoolean("enabled", false))
    assertEquals("kids-pin-hash-sentinel", kids.getString("pin_hash", null))
    val simkl = context.getSharedPreferences("cinera_simkl_prefs", Context.MODE_PRIVATE)
    assertEquals("simkl-access-sentinel", simkl.getString("simkl_access_token", null))
    assertEquals("simkl-refresh-sentinel", simkl.getString("simkl_refresh_token", null))
  }

  @Test
  fun `restoring an empty snapshot clears all allowed settings and tables`() {
    seedDeviceState()
    setSensitiveSentinels()
    seedDeviceRows()
    val empty = BackupSnapshot(
      appVersion = "261225-0022",
      exportedAt = "2026-12-11T14:40:00Z",
      exportedAtMs = 1_797_000_000_000L,
      prefs = BACKUP_PREFS_FILES.associateWith { emptyMap() },
      database = BackupDatabase()
    )

    runBlocking { manager.applyRestore(empty) }

    for (file in BACKUP_PREFS_FILES) {
      val store = context.getSharedPreferences(file, Context.MODE_PRIVATE)
      assertTrue("$file should be empty after restoring an empty backup", store.all.isEmpty())
    }
    assertDatabaseMatches(BackupDatabase())
    val kids = context.getSharedPreferences("cinera_kids_mode", Context.MODE_PRIVATE)
    assertEquals("kids-pin-hash-sentinel", kids.getString("pin_hash", null))
    val simkl = context.getSharedPreferences("cinera_simkl_prefs", Context.MODE_PRIVATE)
    assertEquals("simkl-access-sentinel", simkl.getString("simkl_access_token", null))
  }

  // --- readImport rejection ---

  @Test
  fun `readImport rejects malformed and newer backups with a clear message`() {
    val malformed = runCatching {
      runBlocking { manager.readImport(ByteArrayInputStream("not a backup".toByteArray())) }
    }.exceptionOrNull()
    assertTrue(malformed is BackupFormatException)
    assertTrue(malformed!!.message.orEmpty().contains("not valid JSON"))

    val newer = """{"schema":"cineratv.backup","schemaVersion":99,"prefs":{},"database":{}}"""
    val incompatible = runCatching {
      runBlocking { manager.readImport(ByteArrayInputStream(newer.toByteArray())) }
    }.exceptionOrNull()
    assertTrue(incompatible is BackupFormatException)
    assertTrue(incompatible!!.message.orEmpty().contains("newer version"))

    val empty = runCatching {
      runBlocking { manager.readImport(ByteArrayInputStream(ByteArray(0))) }
    }.exceptionOrNull()
    assertTrue(empty is BackupFormatException)
    assertTrue(empty!!.message.orEmpty().contains("empty"))
  }

  @Test
  fun `rejected import leaves current settings and data untouched`() {
    seedDeviceState()
    seedDeviceRows()
    val beforePrefs = currentPrefs()
    val beforeDb = currentDatabase()

    val result = runCatching {
      runBlocking { manager.readImport(ByteArrayInputStream("{broken".toByteArray())) }
    }
    assertTrue(result.exceptionOrNull() is BackupFormatException)

    assertEquals(beforePrefs, currentPrefs())
    assertEquals(beforeDb, currentDatabase())
    assertEquals(0, reloadCount)
  }

  // --- failure handling ---

  @Test
  fun `database failure aborts before settings are touched`() {
    seedSourceState()
    seedSourceRows()
    val source = BackupCodec.decode(exportToString(manager, appVersion = "test", nowMs = 1L))

    seedDeviceState()
    setSensitiveSentinels()
    seedDeviceRows()

    // A database whose transaction executor always rejects work, so the Room
    // transaction fails before any row is cleared or written.
    val failingDatabase = Room.inMemoryDatabaseBuilder(context, CineraDatabase::class.java)
      .allowMainThreadQueries()
      .setTransactionExecutor { throw IllegalStateException("simulated disk failure") }
      .build()
    val failing = BackupManager(context, failingDatabase) { fail("reload must not run") }
    val error = runCatching { runBlocking { failing.applyRestore(source) } }.exceptionOrNull()
    failingDatabase.close()

    assertTrue(error is BackupRestoreException)
    assertTrue(
      "Unexpected message: ${error!!.message}",
      error.message.orEmpty().contains("left unchanged")
    )
    val cinera = context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)
    assertEquals("CYAN", cinera.getString("player_subtitle_color", null))
    assertEquals("remove-me", cinera.getString("stale_key", null))
    val kids = context.getSharedPreferences("cinera_kids_mode", Context.MODE_PRIVATE)
    assertEquals("kids-pin-hash-sentinel", kids.getString("pin_hash", null))
    assertEquals("phone-current", context.getSharedPreferences("cinera_cast", Context.MODE_PRIVATE).getString("phone_id", null))
  }

  @Test
  fun `reload failure is reported but restored data and settings are already applied`() {
    seedSourceState()
    seedSourceRows()
    val source = BackupCodec.decode(exportToString(manager, appVersion = "test", nowMs = 1L))
    seedDeviceState()
    setSensitiveSentinels()
    seedDeviceRows()

    val failing = BackupManager(context, database) { error("reattach boom") }
    val error = runCatching { runBlocking { failing.applyRestore(source) } }.exceptionOrNull()

    assertTrue(error is BackupRestoreException)
    assertTrue(error!!.message.orEmpty().contains("could not be reloaded"))
    assertPrefsMatch(source)
    assertDatabaseMatches(source.database)
  }

  @Test
  fun `restore refuses a snapshot with an unsupported schema`() {
    seedDeviceState()
    val bad = BackupSnapshot(
      schema = "other.app",
      schemaVersion = 1,
      appVersion = "test",
      exportedAt = "2026-01-01T00:00:00Z",
      exportedAtMs = 0L,
      prefs = BACKUP_PREFS_FILES.associateWith { emptyMap() },
      database = BackupDatabase()
    )
    val error = runCatching { runBlocking { manager.applyRestore(bad) } }.exceptionOrNull()
    assertTrue(error is BackupRestoreException)
    assertTrue(error!!.message.orEmpty().contains("not supported"))
    val cinera = context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)
    assertEquals("CYAN", cinera.getString("player_subtitle_color", null))
  }

  // --- fixtures ---

  private fun openDatabase(): CineraDatabase =
    Room.inMemoryDatabaseBuilder(context, CineraDatabase::class.java)
      .allowMainThreadQueries()
      .build()

  private fun clearPrefs() {
    for (file in BACKUP_PREFS_FILES + BACKUP_EXCLUDED_PREFS_FILES) {
      context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear().commit()
    }
  }

  private fun writePrefs(file: String, block: SharedPreferences.Editor.() -> Unit) {
    context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().apply(block).commit()
  }

  private fun setSensitiveSentinels() {
    writePrefs("cinera_kids_mode") {
      putBoolean("enabled", true)
      putString("pin_hash", "kids-pin-hash-sentinel")
      putBoolean("start_in_kids_mode", true)
    }
    writePrefs("cinera_simkl_prefs") {
      putString("simkl_client_id", "simkl-client-sentinel")
      putString("simkl_access_token", "simkl-access-sentinel")
      putString("simkl_refresh_token", "simkl-refresh-sentinel")
      putString("simkl_account_name", "Sentinel")
      putBoolean("simkl_auto_sync", false)
      putLong("simkl_last_sync_at", 999L)
      putString("simkl_last_sync_summary", "sentinel")
    }
  }

  private fun seedSourceState() {
    writePrefs("cinera_prefs") {
      putString("player_subtitle_color", "YELLOW")
      putString("player_subtitle_size", "XLARGE")
      putString("player_subtitle_background", "SOLID")
      putBoolean("flag", true)
      putInt("retries", 7)
      putLong("last_scan", 1_700_000_000_123L)
      putFloat("ratio", 1.25f)
      putStringSet("allowed_qualities", setOf("4K", "1080p"))
      putString("note", "Café — 日本語")
    }
    writePrefs("cinera_theme_prefs") {
      putString("theme_mode", "LIGHT")
      putString("theme_palette", "EMERALD")
      putBoolean("dynamic_color", true)
    }
    writePrefs("cinera_home_prefs") {
      putString("hero_mode", "RANDOM")
      putBoolean("show_trending", false)
      putBoolean("show_kids", false)
    }
    writePrefs("cinera_player_prefs") {
      putString("default_audio_language", "JAPANESE")
      putString("default_subtitle_language", "ENGLISH")
      putBoolean("show_buffer_info", false)
      putString("xray_display_mode", "ON_PAUSE")
    }
    writePrefs("cinera_stream_prefs") {
      putStringSet("allowed_qualities", setOf("4K", "1080p"))
      putInt("max_per_quality", 5)
      putString("sort_order", "SEEDERS")
      putBoolean("quality_migration_v2_done", true)
    }
    writePrefs("cinera_providers") {
      putStringSet("disabled_providers", setOf("Dubbindo", "StreamPlay"))
    }
    writePrefs("cinera_cast") {
      putString("phone_id", "phone-restored")
      putString("last_receiver_id", "tv-1")
    }
    writePrefs("cinera_cast_receivers") {
      putString("receivers", "[{\"id\":\"tv-1\"}]")
    }
    writePrefs("cinera_onboarding_prefs") {
      putBoolean("onboarding_completed_v1", true)
    }
  }

  private fun seedDeviceState() {
    clearPrefs()
    writePrefs("cinera_prefs") {
      putString("player_subtitle_color", "CYAN")
      putString("player_subtitle_size", "SMALL")
      putString("stale_key", "remove-me")
      putBoolean("flag", false)
      putInt("retries", 1)
      putLong("last_scan", 42L)
      putFloat("ratio", 0.5f)
      putStringSet("allowed_qualities", setOf("720p"))
    }
    writePrefs("cinera_theme_prefs") {
      putString("theme_mode", "DARK")
      putString("theme_palette", "MIDNIGHT")
      putBoolean("dynamic_color", false)
    }
    writePrefs("cinera_home_prefs") {
      putString("hero_mode", "TRENDING")
      putBoolean("show_trending", true)
      putBoolean("show_kids", true)
    }
    writePrefs("cinera_player_prefs") {
      putString("default_audio_language", "AUTO")
      putString("default_subtitle_language", "OFF")
      putBoolean("show_buffer_info", true)
      putString("xray_display_mode", "WITH_CONTROLS")
    }
    writePrefs("cinera_stream_prefs") {
      putStringSet("allowed_qualities", setOf("720p"))
      putInt("max_per_quality", 1)
      putString("sort_order", "QUALITY")
      putBoolean("quality_migration_v2_done", true)
    }
    writePrefs("cinera_providers") {
      putStringSet("disabled_providers", setOf("OtherProvider"))
    }
    writePrefs("cinera_cast") {
      putString("phone_id", "phone-current")
      putString("last_receiver_id", "tv-current")
    }
    writePrefs("cinera_cast_receivers") {
      putString("receivers", "[]")
    }
    writePrefs("cinera_onboarding_prefs") {
      putBoolean("onboarding_completed_v1", false)
    }
  }

  private fun seedSourceRows() = runBlocking {
    database.libraryDao().clearAll()
    database.watchHistoryDao().clearAll()
    database.addonDao().clearAll()
    database.recentStreamDao().clearAll()
    database.libraryDao().insertAll(
      listOf(
        LibraryItemEntity(
          id = "tt0111161",
          type = "movie",
          title = "The Shawshank Redemption",
          posterUrl = "https://img/p.jpg",
          backdropUrl = null,
          releaseInfo = "1994",
          imdbRating = "9.3",
          description = "Hope.",
          isOpenCinema = false,
          addedAt = 1_700_000_000_000L
        ),
        LibraryItemEntity(
          id = "tt0944947",
          type = "series",
          title = "Game of Thrones",
          posterUrl = null,
          backdropUrl = "https://img/b.jpg",
          releaseInfo = "2011–2019",
          imdbRating = "9.2",
          description = "Winter.",
          isOpenCinema = true,
          addedAt = 1_700_000_000_500L
        )
      )
    )
    database.watchHistoryDao().insertAll(
      listOf(
        WatchHistoryEntity(
          key = "tt0111161",
          mediaId = "tt0111161",
          mediaType = "movie",
          episodeId = null,
          title = "The Shawshank Redemption",
          subtitle = "1994",
          posterUrl = "https://img/p.jpg",
          backdropUrl = null,
          streamUrl = "https://cdn/video.m3u8",
          magnetUri = null,
          fileIdx = 7,
          positionMs = 42_000L,
          durationMs = 8_400_000L,
          updatedAt = 1_700_000_100_000L,
          headersJson = "{\"Referer\":\"https://x\"}"
        ),
        WatchHistoryEntity(
          key = "tt0944947:1:1",
          mediaId = "tt0944947",
          mediaType = "series",
          episodeId = "tt0944947:1:1",
          title = "Winter Is Coming",
          subtitle = "S1 E1",
          posterUrl = null,
          backdropUrl = null,
          streamUrl = null,
          magnetUri = "magnet:?xt=urn:btih:abc",
          fileIdx = null,
          positionMs = 1_000L,
          durationMs = 3_600_000L,
          updatedAt = 1_700_000_200_000L,
          headersJson = null
        )
      )
    )
    database.addonDao().insertAll(
      listOf(
        InstalledAddonEntity(
          id = "com.stremio.torrentio.addon",
          manifestUrl = "https://torrentio.strem.fun/manifest.json",
          baseUrl = "https://torrentio.strem.fun",
          name = "Torrentio",
          description = "Streams",
          version = "0.0.14",
          logoUrl = "https://logo.png",
          resourcesCsv = "stream",
          typesCsv = "movie,series",
          enabled = true,
          installedAt = 1_700_000_300_000L
        ),
        InstalledAddonEntity(
          id = "com.example.off",
          manifestUrl = "https://example/manifest.json",
          baseUrl = "https://example",
          name = "Example",
          description = "",
          version = "1.0.0",
          logoUrl = null,
          resourcesCsv = "catalog",
          typesCsv = "movie",
          enabled = false,
          installedAt = 1_700_000_400_000L
        )
      )
    )
    database.recentStreamDao().insertAll(
      listOf(
        RecentStreamEntity(
          id = 1L,
          label = "Magnet Stream",
          uri = "magnet:?xt=urn:btih:abc",
          isMagnet = true,
          playedAt = 1_700_000_500_000L
        ),
        RecentStreamEntity(
          id = 2L,
          label = "Direct",
          uri = "https://cdn/video.mp4",
          isMagnet = false,
          playedAt = 1_700_000_600_000L
        )
      )
    )
  }

  private fun seedDeviceRows() = runBlocking {
    database.libraryDao().clearAll()
    database.watchHistoryDao().clearAll()
    database.addonDao().clearAll()
    database.recentStreamDao().clearAll()
    database.libraryDao().insertAll(
      listOf(
        LibraryItemEntity(
          id = "tt-current",
          type = "movie",
          title = "Current Library Item",
          posterUrl = null,
          backdropUrl = null,
          releaseInfo = "2026",
          imdbRating = "1.0",
          description = "Current",
          isOpenCinema = false,
          addedAt = 10L
        )
      )
    )
    database.watchHistoryDao().insertAll(
      listOf(
        WatchHistoryEntity(
          key = "current",
          mediaId = "tt-current",
          mediaType = "movie",
          episodeId = null,
          title = "Current",
          subtitle = "2026",
          posterUrl = null,
          backdropUrl = null,
          streamUrl = null,
          magnetUri = null,
          fileIdx = null,
          positionMs = 10L,
          durationMs = 20L,
          updatedAt = 10L,
          headersJson = null
        )
      )
    )
    database.addonDao().insertAll(
      listOf(
        InstalledAddonEntity(
          id = "current.addon",
          manifestUrl = "https://current/manifest.json",
          baseUrl = "https://current",
          name = "Current",
          description = "Current",
          version = "0.1",
          logoUrl = null,
          resourcesCsv = "catalog",
          typesCsv = "movie",
          enabled = true,
          installedAt = 10L
        )
      )
    )
    database.recentStreamDao().insertAll(
      listOf(
        RecentStreamEntity(
          id = 5L,
          label = "Current",
          uri = "https://current/video.mp4",
          isMagnet = false,
          playedAt = 10L
        )
      )
    )
  }

  private fun exportToString(
    backupManager: BackupManager,
    appVersion: String,
    nowMs: Long
  ): String {
    val out = ByteArrayOutputStream()
    runBlocking { backupManager.exportTo(out, appVersion, nowMs) }
    return out.toString(Charsets.UTF_8.name())
  }

  private fun currentPrefs(): Map<String, Map<String, Any?>> =
    BACKUP_PREFS_FILES.associateWith { file ->
      context.getSharedPreferences(file, Context.MODE_PRIVATE).all.toMap()
    }

  private fun currentDatabase(): BackupDatabase = runBlocking {
    BackupDatabase(
      libraryItems = database.libraryDao().getAll().map { it.toBackup() },
      watchHistory = database.watchHistoryDao().getAll().map { it.toBackup() },
      installedAddons = database.addonDao().getAll().map { it.toBackup() },
      recentStreams = database.recentStreamDao().getAll().map { it.toBackup() }
    )
  }

  private fun assertPrefsMatch(snapshot: BackupSnapshot) {
    for ((file, expectedValues) in snapshot.prefs) {
      val store = context.getSharedPreferences(file, Context.MODE_PRIVATE)
      val actual = store.all
      assertEquals("Keys in $file", expectedValues.keys, actual.keys)
      for ((key, expected) in expectedValues) {
        val expectedRaw: Any? = when (expected) {
          is BackupPrefValue.Str -> expected.value
          is BackupPrefValue.Bool -> expected.value
          is BackupPrefValue.IntValue -> expected.value
          is BackupPrefValue.LongValue -> expected.value
          is BackupPrefValue.FloatValue -> expected.value
          is BackupPrefValue.StringSet -> expected.value
        }
        assertEquals("$file.$key", expectedRaw, actual[key])
      }
    }
  }

  private fun assertDatabaseMatches(expected: BackupDatabase) {
    val actual = currentDatabase()
    assertEquals(
      expected.libraryItems.toSet(),
      actual.libraryItems.toSet()
    )
    assertEquals(
      expected.watchHistory.toSet(),
      actual.watchHistory.toSet()
    )
    assertEquals(
      expected.installedAddons.toSet(),
      actual.installedAddons.toSet()
    )
    assertEquals(
      expected.recentStreams.toSet(),
      actual.recentStreams.toSet()
    )
  }

}
