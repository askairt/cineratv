package io.github.askairt.cineratv.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Pure-JVM coverage for the backup JSON contract: round-trip, typed pref
 * encoding, schema validation and rejection of malformed/incompatible files.
 */
class BackupCodecTest {

  private fun sampleSnapshot(): BackupSnapshot = BackupSnapshot(
    schema = BACKUP_SCHEMA,
    schemaVersion = BACKUP_SCHEMA_VERSION,
    appVersion = "261225-0022",
    exportedAt = "2026-12-11T14:40:00Z",
    exportedAtMs = 1_797_000_000_000L,
    prefs = mapOf(
      "cinera_prefs" to mapOf(
        "player_subtitle_color" to BackupPrefValue.Str("YELLOW"),
        "player_subtitle_size" to BackupPrefValue.Str("LARGE"),
        "flag" to BackupPrefValue.Bool(true),
        "max_per_quality" to BackupPrefValue.IntValue(12),
        "last_sync" to BackupPrefValue.LongValue(1_797_000_000_123L),
        "scale" to BackupPrefValue.FloatValue(1.25f),
        "allowed_qualities" to BackupPrefValue.StringSet(linkedSetOf("4K", "1080p", "HDR")),
        "unicode" to BackupPrefValue.Str("Café — 日本語")
      ),
      "cinera_theme_prefs" to mapOf("theme_mode" to BackupPrefValue.Str("LIGHT")),
      "cinera_home_prefs" to mapOf("show_trending" to BackupPrefValue.Bool(false)),
      "cinera_player_prefs" to mapOf("default_audio_language" to BackupPrefValue.Str("JAPANESE")),
      "cinera_stream_prefs" to mapOf("max_per_quality" to BackupPrefValue.IntValue(0)),
      "cinera_providers" to mapOf(
        "disabled_providers" to BackupPrefValue.StringSet(setOf("Dubbindo"))
      ),
      "cinera_cast" to mapOf("phone_id" to BackupPrefValue.Str("phone-123")),
      "cinera_cast_receivers" to mapOf(
        "receivers" to BackupPrefValue.Str("[{\"id\":\"tv1\"}]")
      ),
      "cinera_onboarding_prefs" to mapOf(
        "onboarding_completed_v1" to BackupPrefValue.Bool(true)
      )
    ),
    database = BackupDatabase(
      libraryItems = listOf(
        BackupLibraryItem(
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
        BackupLibraryItem(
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
      ),
      watchHistory = listOf(
        BackupWatchHistoryItem(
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
          fileIdx = null,
          positionMs = 42_000L,
          durationMs = 8_400_000L,
          updatedAt = 1_700_000_100_000L,
          headersJson = "{\"Referer\":\"https://x\"}"
        ),
        BackupWatchHistoryItem(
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
          fileIdx = 0,
          positionMs = 1_000L,
          durationMs = 3_600_000L,
          updatedAt = 1_700_000_200_000L,
          headersJson = null
        )
      ),
      installedAddons = listOf(
        BackupInstalledAddon(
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
        BackupInstalledAddon(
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
      ),
      recentStreams = listOf(
        BackupRecentStream(1L, "Magnet Stream", "magnet:?xt=urn:btih:abc", true, 1_700_000_500_000L),
        BackupRecentStream(2L, "Direct", "https://cdn/video.mp4", false, 1_700_000_600_000L)
      )
    )
  )

  @Test
  fun `round-trips a full snapshot with every pref type and table`() {
    val snapshot = sampleSnapshot()
    val decoded = BackupCodec.decode(BackupCodec.encode(snapshot))
    assertEquals(snapshot, decoded)
  }

  @Test
  fun `encoded json is human readable and carries schema metadata`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    assertTrue(raw.contains("\"schema\": \"cineratv.backup\""))
    assertTrue(raw.contains("\"schemaVersion\": 1"))
    assertTrue(raw.contains("\"appVersion\": \"261225-0022\""))
    assertTrue(raw.contains("\"exportedAt\": \"2026-12-11T14:40:00Z\""))
    assertTrue(raw.contains("\"library_items\""))
    assertTrue(raw.contains("\"watch_history\""))
    assertTrue(raw.contains("\"installed_addons\""))
    assertTrue(raw.contains("\"recent_streams\""))
    assertTrue(raw.contains("\"cinera_prefs\""))
    assertTrue(raw.contains("\"cinera_theme_prefs\""))
    assertTrue(raw.contains("\n"))
  }

  @Test
  fun `encoded json never includes kids mode or simkl files`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    assertFalse(raw.contains("cinera_kids_mode"))
    assertFalse(raw.contains("cinera_simkl_prefs"))
    assertFalse(raw.contains("pin_hash"))
    assertFalse(raw.contains("simkl_access_token"))
  }

  @Test
  fun `pref values are encoded with explicit types`() {
    val root = Json.parseToJsonElement(BackupCodec.encode(sampleSnapshot())).jsonObject
    val prefs = root["prefs"]!!.jsonObject["cinera_prefs"]!!.jsonObject

    fun node(key: String) = prefs[key]!!.jsonObject
    assertEquals("string", node("player_subtitle_color")["type"]!!.jsonPrimitive.content)
    assertEquals("YELLOW", node("player_subtitle_color")["value"]!!.jsonPrimitive.content)
    assertEquals("boolean", node("flag")["type"]!!.jsonPrimitive.content)
    assertEquals("true", node("flag")["value"]!!.jsonPrimitive.content)
    assertEquals("int", node("max_per_quality")["type"]!!.jsonPrimitive.content)
    assertEquals("12", node("max_per_quality")["value"]!!.jsonPrimitive.content)
    assertEquals("long", node("last_sync")["type"]!!.jsonPrimitive.content)
    assertEquals("1797000000123", node("last_sync")["value"]!!.jsonPrimitive.content)
    assertEquals("float", node("scale")["type"]!!.jsonPrimitive.content)
    assertEquals("1.25", node("scale")["value"]!!.jsonPrimitive.content)
    assertEquals("string-set", node("allowed_qualities")["type"]!!.jsonPrimitive.content)
    assertEquals(
      listOf("1080p", "4K", "HDR"),
      node("allowed_qualities")["value"]!!.jsonArray.map { it.jsonPrimitive.content }
    )
    assertEquals("Café — 日本語", node("unicode")["value"]!!.jsonPrimitive.content)
  }

  @Test
  fun `every allowed prefs file is present even when empty`() {
    val empty = BackupSnapshot(
      appVersion = "1.0",
      exportedAt = "2026-01-01T00:00:00Z",
      exportedAtMs = 0L,
      prefs = BACKUP_PREFS_FILES.associateWith { emptyMap() },
      database = BackupDatabase()
    )
    val decoded = BackupCodec.decode(BackupCodec.encode(empty))
    assertEquals(BACKUP_PREFS_FILES.toSet(), decoded.prefs.keys)
    assertEquals(empty, decoded)
  }

  @Test
  fun `decode ignores excluded and unknown pref files from a tampered backup`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    val tampered = editRoot(raw) { root ->
      val prefs = root["prefs"]!!.jsonObject
      val injected = buildJsonObject {
        prefs.forEach { (key, value) -> put(key, value) }
        put(
          "cinera_kids_mode",
          Json.parseToJsonElement(
            """{"enabled":{"type":"boolean","value":true},"pin_hash":{"type":"string","value":"deadbeef"}}"""
          )
        )
        put(
          "cinera_simkl_prefs",
          Json.parseToJsonElement(
            """{"simkl_access_token":{"type":"string","value":"secret-token"}}"""
          )
        )
        put("future_prefs", Json.parseToJsonElement("""{"anything":{"type":"string","value":"x"}}"""))
      }
      JsonObject(root + ("prefs" to injected))
    }

    val decoded = BackupCodec.decode(tampered)
    assertFalse(decoded.prefs.containsKey("cinera_kids_mode"))
    assertFalse(decoded.prefs.containsKey("cinera_simkl_prefs"))
    assertFalse(decoded.prefs.containsKey("future_prefs"))
    assertFalse(BackupCodec.encode(decoded).contains("secret-token"))
    assertFalse(BackupCodec.encode(decoded).contains("deadbeef"))
  }

  @Test
  fun `default file name and timestamp helpers are deterministic in utc`() {
    assertEquals("1970-01-01T00:00:00Z", backupTimestampIso(0L))
    assertEquals("cinera-backup-19700101-000000.json", defaultBackupFileName(0L))
    assertTrue(Regex("""cinera-backup-\d{8}-\d{6}\.json""").matches(defaultBackupFileName()))
  }

  @Test
  fun `rejects an empty file`() {
    assertRejected("", "empty")
    assertRejected("   \n\t ", "empty")
  }

  @Test
  fun `rejects malformed json`() {
    assertRejected("{not json", "not valid JSON")
    assertRejected("[]", "top level")
    assertRejected("\"just a string\"", "top level")
  }

  @Test
  fun `rejects unrelated json documents`() {
    assertRejected("""{"hello":"world"}""", "format identifier is missing")
    assertRejected(
      """{"schema":"other.app","schemaVersion":1,"prefs":{},"database":{}}""",
      "not a Cinera TV backup"
    )
    assertRejected(
      """{"schema":42,"schemaVersion":1,"prefs":{},"database":{}}""",
      "must be a string"
    )
  }

  @Test
  fun `rejects missing or newer schema versions`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    assertRejected(editRoot(raw) { JsonObject(it - "schemaVersion") }, "missing its schema version")
    assertRejected(
      editRoot(raw) { JsonObject(it + ("schemaVersion" to JsonPrimitive(2))) },
      "newer version"
    )
    assertRejected(
      editRoot(raw) { JsonObject(it + ("schemaVersion" to JsonPrimitive(0))) },
      "unsupported format version"
    )
    assertRejected(
      editRoot(raw) { JsonObject(it + ("schemaVersion" to JsonPrimitive("1"))) },
      "must be an integer"
    )
  }

  @Test
  fun `rejects missing prefs or database sections`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    assertRejected(editRoot(raw) { JsonObject(it - "prefs") }, "missing its settings section")
    assertRejected(editRoot(raw) { JsonObject(it - "database") }, "missing its database section")
    assertRejected(
      editRoot(raw) { JsonObject(it + ("database" to JsonArray(emptyList()))) },
      "database section is not valid"
    )
  }

  @Test
  fun `rejects a missing allowed prefs file`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    val tampered = editRoot(raw) { root ->
      val prefs = root["prefs"]!!.jsonObject
      JsonObject(root + ("prefs" to JsonObject(prefs - "cinera_cast")))
    }
    assertRejected(tampered, "cinera_cast")
  }

  @Test
  fun `rejects unsupported or mistyped pref values`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    fun replacePref(file: String, key: String, replacement: String): String = editRoot(raw) { root ->
      val prefs = root["prefs"]!!.jsonObject
      val fileObj = prefs[file]!!.jsonObject
      val nextFile = JsonObject(fileObj + (key to Json.parseToJsonElement(replacement)))
      JsonObject(root + ("prefs" to JsonObject(prefs + (file to nextFile))))
    }

    assertRejected(
      replacePref("cinera_prefs", "flag", """{"type":"double","value":1.2}"""),
      "unsupported value type"
    )
    assertRejected(
      replacePref("cinera_prefs", "flag", """{"type":"boolean","value":"yes"}"""),
      "must be true or false"
    )
    assertRejected(
      replacePref("cinera_prefs", "max_per_quality", """{"type":"int","value":9999999999}"""),
      "outside the 32-bit integer range"
    )
    assertRejected(
      replacePref("cinera_prefs", "last_sync", """{"type":"long","value":"soon"}"""),
      "must be an integer"
    )
    assertRejected(
      replacePref("cinera_prefs", "allowed_qualities", """{"type":"string-set","value":"4K"}"""),
      "list of strings"
    )
    assertRejected(
      replacePref("cinera_prefs", "allowed_qualities", """{"type":"string-set","value":["4K",7]}"""),
      "must be a string"
    )
    assertRejected(
      replacePref("cinera_prefs", "flag", """{"type":"boolean"}"""),
      "missing its value"
    )
    assertRejected(
      replacePref("cinera_prefs", "flag", """{"value":true}"""),
      "missing its value type"
    )
    assertRejected(
      replacePref("cinera_prefs", "flag", """true"""),
      "typed value"
    )
  }

  @Test
  fun `rejects missing or invalid database tables`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    assertRejected(
      editDatabase(raw) { JsonObject(it - "recent_streams") },
      "missing the \"recent_streams\" table"
    )
    assertRejected(
      editDatabase(raw) { JsonObject(it + ("library_items" to JsonPrimitive("oops"))) },
      "library_items"
    )
  }

  @Test
  fun `rejects malformed rows`() {
    val raw = BackupCodec.encode(sampleSnapshot())

    fun mutateRows(
      table: String,
      transform: (List<JsonElement>) -> List<JsonElement>
    ): String = editDatabase(raw) { db ->
      val rows = db[table]!!.jsonArray.toList()
      JsonObject(db + (table to JsonArray(transform(rows))))
    }

    assertRejected(
      mutateRows("library_items") { rows ->
        listOf(JsonObject(rows[0].jsonObject - "title")) + rows.drop(1)
      },
      "library_items[0].title"
    )
    assertRejected(
      mutateRows("library_items") { rows ->
        listOf(JsonObject(rows[0].jsonObject + ("addedAt" to JsonPrimitive("soon")))) + rows.drop(1)
      },
      "must be an integer"
    )
    assertRejected(
      mutateRows("library_items") { rows ->
        listOf(JsonObject(rows[0].jsonObject + ("isOpenCinema" to JsonPrimitive("yes")))) + rows.drop(1)
      },
      "must be true or false"
    )
    assertRejected(
      mutateRows("watch_history") { rows ->
        listOf(JsonObject(rows[0].jsonObject + ("fileIdx" to JsonPrimitive(1.5)))) + rows.drop(1)
      },
      "must be an integer"
    )
    assertRejected(
      mutateRows("installed_addons") { rows ->
        listOf(JsonPrimitive("not an object")) + rows.drop(1)
      },
      "must be an object"
    )
    assertRejected(
      mutateRows("recent_streams") { rows ->
        listOf(JsonObject(rows[0].jsonObject + ("id" to JsonPrimitive(-1L)))) + rows.drop(1)
      },
      "negative row id"
    )
  }

  @Test
  fun `rejects duplicate or blank primary keys`() {
    val raw = BackupCodec.encode(sampleSnapshot())

    fun mutateRows(table: String, transform: (List<JsonElement>) -> List<JsonElement>): String =
      editDatabase(raw) { db ->
        JsonObject(db + (table to JsonArray(transform(db[table]!!.jsonArray.toList()))))
      }

    assertRejected(
      mutateRows("library_items") { rows ->
        listOf(rows[0], JsonObject(rows[1].jsonObject + ("id" to JsonPrimitive("tt0111161"))))
      },
      "duplicate id"
    )
    assertRejected(
      mutateRows("watch_history") { rows ->
        listOf(rows[0], JsonObject(rows[1].jsonObject + ("key" to JsonPrimitive("tt0111161"))))
      },
      "duplicate key"
    )
    assertRejected(
      mutateRows("installed_addons") { rows ->
        listOf(rows[0], JsonObject(rows[1].jsonObject + ("id" to JsonPrimitive("com.stremio.torrentio.addon"))))
      },
      "duplicate id"
    )
    assertRejected(
      mutateRows("library_items") { rows ->
        listOf(JsonObject(rows[0].jsonObject + ("id" to JsonPrimitive("")))) + rows.drop(1)
      },
      "empty id"
    )
    assertRejected(
      mutateRows("recent_streams") { rows ->
        listOf(rows[0], JsonObject(rows[1].jsonObject + ("id" to JsonPrimitive(1L))))
      },
      "duplicate id"
    )
  }

  @Test
  fun `decode ignores unknown fields in rows for forward compatibility`() {
    val raw = BackupCodec.encode(sampleSnapshot())
    val tampered = editDatabase(raw) { db ->
      val rows = db["library_items"]!!.jsonArray.toList()
      val first = JsonObject(rows[0].jsonObject + ("futureField" to JsonPrimitive("ignored")))
      JsonObject(db + ("library_items" to JsonArray(listOf(first) + rows.drop(1))))
    }
    val decoded = BackupCodec.decode(tampered)
    assertEquals(sampleSnapshot().database.libraryItems, decoded.database.libraryItems)
  }

  @Test
  fun `toPreview summarises the snapshot`() {
    val preview = sampleSnapshot().toPreview("cinera-backup.json")
    assertEquals("cinera-backup.json", preview.fileName)
    assertEquals("261225-0022", preview.appVersion)
    assertEquals(2, preview.libraryCount)
    assertEquals(2, preview.historyCount)
    assertEquals(2, preview.addonCount)
    assertEquals(2, preview.recentStreamCount)
    assertEquals(BACKUP_PREFS_FILES.size, preview.prefFileCount)
  }

  private fun editRoot(raw: String, transform: (JsonObject) -> JsonObject): String {
    val root = Json.parseToJsonElement(raw).jsonObject
    return Json.encodeToString(JsonElement.serializer(), transform(root))
  }

  private fun editDatabase(raw: String, transform: (JsonObject) -> JsonObject): String =
    editRoot(raw) { root ->
      JsonObject(root + ("database" to transform(root["database"]!!.jsonObject)))
    }

  private fun assertRejected(raw: String, expectedFragment: String) {
    try {
      BackupCodec.decode(raw)
      fail("Expected BackupFormatException containing \"$expectedFragment\"")
    } catch (err: BackupFormatException) {
      assertTrue(
        "Message was: ${err.message}",
        err.message.orEmpty().contains(expectedFragment)
      )
    }
  }
}
