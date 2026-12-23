package io.github.askairt.cineratv.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "library_items")
data class LibraryItemEntity(
  @PrimaryKey val id: String,
  val type: String,
  val title: String,
  val posterUrl: String?,
  val backdropUrl: String?,
  val releaseInfo: String,
  val imdbRating: String,
  val description: String,
  val isOpenCinema: Boolean = false,
  val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
  @PrimaryKey val key: String,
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
  val updatedAt: Long = System.currentTimeMillis(),
  /** Serialized HTTP headers (Referer/Origin/User-Agent/Cookie) needed to resume CloudStream/CDN URLs. */
  val headersJson: String? = null
)

fun encodeHeadersJson(headers: Map<String, String>): String? {
  if (headers.isEmpty()) return null
  val obj = org.json.JSONObject()
  headers.forEach { (k, v) ->
    if (k.isNotBlank() && v.isNotBlank()) obj.put(k, v)
  }
  return if (obj.length() == 0) null else obj.toString()
}

fun decodeHeadersJson(json: String?): Map<String, String> {
  if (json.isNullOrBlank()) return emptyMap()
  return runCatching {
    val obj = org.json.JSONObject(json)
    val out = LinkedHashMap<String, String>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      val v = obj.optString(k)
      if (k.isNotBlank() && v.isNotBlank()) out[k] = v
    }
    out
  }.getOrDefault(emptyMap())
}

@Entity(tableName = "installed_addons")
data class InstalledAddonEntity(
  @PrimaryKey val id: String,
  val manifestUrl: String,
  val baseUrl: String,
  val name: String,
  val description: String,
  val version: String,
  val logoUrl: String?,
  val resourcesCsv: String,
  val typesCsv: String,
  val enabled: Boolean = true,
  val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_streams")
data class RecentStreamEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val label: String,
  val uri: String,
  val isMagnet: Boolean,
  val playedAt: Long = System.currentTimeMillis()
)
