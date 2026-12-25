package io.github.askairt.cineratv.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Thrown when an imported file is not a valid, supported Cinera TV backup. */
class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Thrown when writing a validated snapshot back to the device fails. */
class BackupRestoreException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Pure JSON codec for [BackupSnapshot]. Uses kotlinx.serialization's JSON tree
 * (already a dependency) rather than org.json so round-trip and validation tests
 * run on a plain JVM with no Android runtime.
 */
object BackupCodec {
  private val json = Json { prettyPrint = true }

  fun encode(snapshot: BackupSnapshot): String {
    val root = buildJsonObject {
      put("schema", snapshot.schema)
      put("schemaVersion", snapshot.schemaVersion)
      put("appVersion", snapshot.appVersion)
      put("exportedAt", snapshot.exportedAt)
      put("exportedAtMs", snapshot.exportedAtMs)
      putJsonObject("prefs") {
        for (file in BACKUP_PREFS_FILES) {
          putJsonObject(file) {
            val values = snapshot.prefs[file].orEmpty()
            for (key in values.keys.sorted()) {
              put(key, encodePrefValue(values.getValue(key)))
            }
          }
        }
      }
      putJsonObject("database") {
        putJsonArray("library_items") {
          snapshot.database.libraryItems.forEach { add(encodeLibraryItem(it)) }
        }
        putJsonArray("watch_history") {
          snapshot.database.watchHistory.forEach { add(encodeWatchHistory(it)) }
        }
        putJsonArray("installed_addons") {
          snapshot.database.installedAddons.forEach { add(encodeInstalledAddon(it)) }
        }
        putJsonArray("recent_streams") {
          snapshot.database.recentStreams.forEach { add(encodeRecentStream(it)) }
        }
      }
    }
    return json.encodeToString(JsonElement.serializer(), root) + "\n"
  }

  @Throws(BackupFormatException::class)
  fun decode(raw: String): BackupSnapshot {
    if (raw.isBlank()) throw BackupFormatException("The selected backup file is empty.")
    val rootElement = try {
      json.parseToJsonElement(raw)
    } catch (err: Exception) {
      throw BackupFormatException(
        "This file is not a valid Cinera TV backup: it is not valid JSON.",
        err
      )
    }
    val root = rootElement as? JsonObject
      ?: throw BackupFormatException(
        "This file is not a Cinera TV backup: expected a JSON object at the top level."
      )

    val schemaElement = root["schema"]
    if (schemaElement == null || schemaElement is JsonNull) {
      throw BackupFormatException(
        "This file is not a Cinera TV backup: the format identifier is missing."
      )
    }
    val schema = schemaElement.requireString("schema")
    if (schema != BACKUP_SCHEMA) {
      throw BackupFormatException(
        "This file is not a Cinera TV backup (unexpected format \"$schema\")."
      )
    }

    val versionElement = root["schemaVersion"]
      ?: throw BackupFormatException("This backup is missing its schema version.")
    val version = versionElement.requireInt("schemaVersion")
    when {
      version > BACKUP_SCHEMA_VERSION -> throw BackupFormatException(
        "This backup was created by a newer version of Cinera TV " +
          "(format v$version; this build supports v$BACKUP_SCHEMA_VERSION). " +
          "Update the app, then try again."
      )
      version < 1 -> throw BackupFormatException(
        "This backup uses an unsupported format version ($version)."
      )
    }

    val appVersion = root.optionalString("appVersion", "backup") ?: "unknown"
    val exportedAtMs = root.optionalLong("exportedAtMs", "backup") ?: 0L
    val exportedAt = root.optionalString("exportedAt", "backup") ?: backupTimestampIso(exportedAtMs)

    return BackupSnapshot(
      schema = schema,
      schemaVersion = version,
      appVersion = appVersion,
      exportedAt = exportedAt,
      exportedAtMs = exportedAtMs,
      prefs = decodePrefs(root),
      database = decodeDatabase(root)
    )
  }

  // --- Encoding helpers ---

  private fun encodePrefValue(value: BackupPrefValue): JsonObject = buildJsonObject {
    when (value) {
      is BackupPrefValue.Str -> {
        put("type", "string")
        put("value", JsonPrimitive(value.value))
      }
      is BackupPrefValue.Bool -> {
        put("type", "boolean")
        put("value", JsonPrimitive(value.value))
      }
      is BackupPrefValue.IntValue -> {
        put("type", "int")
        put("value", JsonPrimitive(value.value))
      }
      is BackupPrefValue.LongValue -> {
        put("type", "long")
        put("value", JsonPrimitive(value.value))
      }
      is BackupPrefValue.FloatValue -> {
        put("type", "float")
        put("value", JsonPrimitive(value.value))
      }
      is BackupPrefValue.StringSet -> {
        put("type", "string-set")
        putJsonArray("value") {
          value.value.sorted().forEach { add(JsonPrimitive(it)) }
        }
      }
    }
  }

  private fun encodeLibraryItem(item: BackupLibraryItem): JsonObject = buildJsonObject {
    put("id", item.id)
    put("type", item.type)
    put("title", item.title)
    put("posterUrl", item.posterUrl)
    put("backdropUrl", item.backdropUrl)
    put("releaseInfo", item.releaseInfo)
    put("imdbRating", item.imdbRating)
    put("description", item.description)
    put("isOpenCinema", item.isOpenCinema)
    put("addedAt", item.addedAt)
  }

  private fun encodeWatchHistory(item: BackupWatchHistoryItem): JsonObject = buildJsonObject {
    put("key", item.key)
    put("mediaId", item.mediaId)
    put("mediaType", item.mediaType)
    put("episodeId", item.episodeId)
    put("title", item.title)
    put("subtitle", item.subtitle)
    put("posterUrl", item.posterUrl)
    put("backdropUrl", item.backdropUrl)
    put("streamUrl", item.streamUrl)
    put("magnetUri", item.magnetUri)
    put("fileIdx", item.fileIdx)
    put("positionMs", item.positionMs)
    put("durationMs", item.durationMs)
    put("updatedAt", item.updatedAt)
    put("headersJson", item.headersJson)
  }

  private fun encodeInstalledAddon(item: BackupInstalledAddon): JsonObject = buildJsonObject {
    put("id", item.id)
    put("manifestUrl", item.manifestUrl)
    put("baseUrl", item.baseUrl)
    put("name", item.name)
    put("description", item.description)
    put("version", item.version)
    put("logoUrl", item.logoUrl)
    put("resourcesCsv", item.resourcesCsv)
    put("typesCsv", item.typesCsv)
    put("enabled", item.enabled)
    put("installedAt", item.installedAt)
  }

  private fun encodeRecentStream(item: BackupRecentStream): JsonObject = buildJsonObject {
    put("id", item.id)
    put("label", item.label)
    put("uri", item.uri)
    put("isMagnet", item.isMagnet)
    put("playedAt", item.playedAt)
  }

  // --- Decoding helpers ---

  private fun decodePrefs(root: JsonObject): Map<String, Map<String, BackupPrefValue>> {
    val prefsElement = root["prefs"]
      ?: throw BackupFormatException("This backup is missing its settings section.")
    val prefsObject = prefsElement as? JsonObject
      ?: throw BackupFormatException("The backup's settings section is not valid.")
    // Unknown keys (including the excluded Kids Mode and Simkl files) are
    // ignored on purpose: restore must never write a file outside the allow-list.
    val out = LinkedHashMap<String, Map<String, BackupPrefValue>>()
    for (file in BACKUP_PREFS_FILES) {
      val fileElement = prefsObject[file]
        ?: throw BackupFormatException("This backup is missing the \"$file\" settings file.")
      val fileObject = fileElement as? JsonObject
        ?: throw BackupFormatException("The \"$file\" settings file in this backup is not valid.")
      val values = LinkedHashMap<String, BackupPrefValue>()
      for ((key, valueElement) in fileObject) {
        values[key] = decodePrefValue(valueElement, file, key)
      }
      out[file] = values
    }
    return out
  }

  private fun decodePrefValue(
    element: JsonElement,
    file: String,
    key: String
  ): BackupPrefValue {
    val path = "$file.$key"
    val obj = element as? JsonObject
      ?: throw BackupFormatException("Preference \"$key\" in \"$file\" is not encoded as a typed value.")
    val type = obj.optionalString("type", path)
      ?: throw BackupFormatException("Preference \"$key\" in \"$file\" is missing its value type.")
    val value = obj["value"]
      ?: throw BackupFormatException("Preference \"$key\" in \"$file\" is missing its value.")
    return when (type) {
      "string" -> BackupPrefValue.Str(value.requireString(path))
      "boolean" -> BackupPrefValue.Bool(value.requireBoolean(path))
      "int" -> BackupPrefValue.IntValue(value.requireInt(path))
      "long" -> BackupPrefValue.LongValue(value.requireLong(path))
      "float" -> BackupPrefValue.FloatValue(value.requireFloat(path))
      "string-set" -> {
        val array = value as? JsonArray
          ?: throw BackupFormatException(
            "Preference \"$key\" in \"$file\" must be a list of strings."
          )
        BackupPrefValue.StringSet(
          array.mapIndexed { index, item -> item.requireString("$path[$index]") }.toSet()
        )
      }
      else -> throw BackupFormatException(
        "Preference \"$key\" in \"$file\" has an unsupported value type \"$type\"."
      )
    }
  }

  private fun decodeDatabase(root: JsonObject): BackupDatabase {
    val databaseElement = root["database"]
      ?: throw BackupFormatException("This backup is missing its database section.")
    val database = databaseElement as? JsonObject
      ?: throw BackupFormatException("The backup's database section is not valid.")

    val libraryItems = database.requireArray("library_items").mapIndexed { index, element ->
      decodeLibraryItem(element, "library_items[$index]")
    }
    val watchHistory = database.requireArray("watch_history").mapIndexed { index, element ->
      decodeWatchHistoryItem(element, "watch_history[$index]")
    }
    val installedAddons = database.requireArray("installed_addons").mapIndexed { index, element ->
      decodeInstalledAddon(element, "installed_addons[$index]")
    }
    val recentStreams = database.requireArray("recent_streams").mapIndexed { index, element ->
      decodeRecentStream(element, "recent_streams[$index]")
    }

    checkUniqueKeys(libraryItems.map { it.id }, "library_items", "id")
    checkUniqueKeys(watchHistory.map { it.key }, "watch_history", "key")
    checkUniqueKeys(installedAddons.map { it.id }, "installed_addons", "id")
    if (recentStreams.any { it.id < 0L }) {
      throw BackupFormatException("The \"recent_streams\" table contains a negative row id.")
    }
    checkUniqueKeys(recentStreams.map { it.id.toString() }, "recent_streams", "id")

    return BackupDatabase(
      libraryItems = libraryItems,
      watchHistory = watchHistory,
      installedAddons = installedAddons,
      recentStreams = recentStreams
    )
  }

  private fun checkUniqueKeys(keys: List<String>, table: String, label: String) {
    val seen = HashSet<String>()
    for (key in keys) {
      if (key.isBlank()) {
        throw BackupFormatException("The \"$table\" table contains a row with an empty $label.")
      }
      if (!seen.add(key)) {
        throw BackupFormatException(
          "The \"$table\" table contains a duplicate $label (\"$key\")."
        )
      }
    }
  }

  private fun decodeLibraryItem(element: JsonElement, path: String): BackupLibraryItem {
    val obj = element.requireObject(path)
    return BackupLibraryItem(
      id = obj.requiredString("id", path),
      type = obj.requiredString("type", path),
      title = obj.requiredString("title", path),
      posterUrl = obj.optionalString("posterUrl", path),
      backdropUrl = obj.optionalString("backdropUrl", path),
      releaseInfo = obj.requiredString("releaseInfo", path),
      imdbRating = obj.requiredString("imdbRating", path),
      description = obj.requiredString("description", path),
      isOpenCinema = obj.requiredBoolean("isOpenCinema", path),
      addedAt = obj.requiredLong("addedAt", path)
    )
  }

  private fun decodeWatchHistoryItem(element: JsonElement, path: String): BackupWatchHistoryItem {
    val obj = element.requireObject(path)
    return BackupWatchHistoryItem(
      key = obj.requiredString("key", path),
      mediaId = obj.requiredString("mediaId", path),
      mediaType = obj.requiredString("mediaType", path),
      episodeId = obj.optionalString("episodeId", path),
      title = obj.requiredString("title", path),
      subtitle = obj.requiredString("subtitle", path),
      posterUrl = obj.optionalString("posterUrl", path),
      backdropUrl = obj.optionalString("backdropUrl", path),
      streamUrl = obj.optionalString("streamUrl", path),
      magnetUri = obj.optionalString("magnetUri", path),
      fileIdx = obj.optionalInt("fileIdx", path),
      positionMs = obj.requiredLong("positionMs", path),
      durationMs = obj.requiredLong("durationMs", path),
      updatedAt = obj.requiredLong("updatedAt", path),
      headersJson = obj.optionalString("headersJson", path)
    )
  }

  private fun decodeInstalledAddon(element: JsonElement, path: String): BackupInstalledAddon {
    val obj = element.requireObject(path)
    return BackupInstalledAddon(
      id = obj.requiredString("id", path),
      manifestUrl = obj.requiredString("manifestUrl", path),
      baseUrl = obj.requiredString("baseUrl", path),
      name = obj.requiredString("name", path),
      description = obj.requiredString("description", path),
      version = obj.requiredString("version", path),
      logoUrl = obj.optionalString("logoUrl", path),
      resourcesCsv = obj.requiredString("resourcesCsv", path),
      typesCsv = obj.requiredString("typesCsv", path),
      enabled = obj.requiredBoolean("enabled", path),
      installedAt = obj.requiredLong("installedAt", path)
    )
  }

  private fun decodeRecentStream(element: JsonElement, path: String): BackupRecentStream {
    val obj = element.requireObject(path)
    return BackupRecentStream(
      id = obj.requiredLong("id", path),
      label = obj.requiredString("label", path),
      uri = obj.requiredString("uri", path),
      isMagnet = obj.requiredBoolean("isMagnet", path),
      playedAt = obj.requiredLong("playedAt", path)
    )
  }

  // --- Primitive validation helpers ---

  private fun JsonObject.requireArray(key: String): JsonArray {
    val element = this[key]
      ?: throw BackupFormatException("This backup is missing the \"$key\" table.")
    return element as? JsonArray
      ?: throw BackupFormatException("The \"$key\" table in this backup is not valid.")
  }

  private fun JsonElement.requireObject(path: String): JsonObject =
    this as? JsonObject
      ?: throw BackupFormatException("The backup file is invalid: \"$path\" must be an object.")

  private fun JsonObject.requiredString(key: String, path: String): String =
    (this[key] ?: throw missingField(key, path)).requireString("$path.$key")

  private fun JsonObject.requiredBoolean(key: String, path: String): Boolean =
    (this[key] ?: throw missingField(key, path)).requireBoolean("$path.$key")

  private fun JsonObject.requiredLong(key: String, path: String): Long =
    (this[key] ?: throw missingField(key, path)).requireLong("$path.$key")

  private fun JsonObject.optionalString(key: String, path: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    return element.requireString("$path.$key")
  }

  private fun JsonObject.optionalInt(key: String, path: String): Int? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    return element.requireInt("$path.$key")
  }

  private fun JsonObject.optionalLong(key: String, path: String): Long? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    return element.requireLong("$path.$key")
  }

  private fun missingField(key: String, path: String): BackupFormatException =
    BackupFormatException("The backup file is invalid: \"$path.$key\" is missing.")

  private fun JsonElement.requireString(path: String): String {
    if (this !is JsonPrimitive || !isString) {
      throw BackupFormatException("The backup file is invalid: \"$path\" must be a string.")
    }
    return content
  }

  private fun JsonElement.requireBoolean(path: String): Boolean {
    if (this !is JsonPrimitive || isString) {
      throw BackupFormatException("The backup file is invalid: \"$path\" must be true or false.")
    }
    return when (content) {
      "true" -> true
      "false" -> false
      else -> throw BackupFormatException(
        "The backup file is invalid: \"$path\" must be true or false."
      )
    }
  }

  private fun JsonElement.requireInt(path: String): Int {
    val value = requireLong(path)
    if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
      throw BackupFormatException(
        "The backup file is invalid: \"$path\" is outside the 32-bit integer range."
      )
    }
    return value.toInt()
  }

  private fun JsonElement.requireLong(path: String): Long {
    if (this !is JsonPrimitive || isString) {
      throw BackupFormatException("The backup file is invalid: \"$path\" must be an integer.")
    }
    return content.toLongOrNull()
      ?: throw BackupFormatException("The backup file is invalid: \"$path\" must be an integer.")
  }

  private fun JsonElement.requireFloat(path: String): Float {
    if (this !is JsonPrimitive || isString) {
      throw BackupFormatException("The backup file is invalid: \"$path\" must be a number.")
    }
    val value = content.toFloatOrNull()
    if (value == null || !value.isFinite()) {
      throw BackupFormatException("The backup file is invalid: \"$path\" must be a finite number.")
    }
    return value
  }
}
