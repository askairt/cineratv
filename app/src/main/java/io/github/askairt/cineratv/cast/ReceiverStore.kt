package io.github.askairt.cineratv.cast

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PairedReceiver(
  val id: String,
  val name: String,
  val host: String,
  val port: Int,
  val token: String,
  val lastSeenAtMs: Long = 0L
)

data class DiscoveredReceiver(
  val name: String,
  val host: String,
  val port: Int,
  val id: String? = null
)

/** Paired receivers are local to this phone. Pairing itself is one-time; the token is reusable. */
class ReceiverStore(context: Context) {
  private val prefs = context.applicationContext
    .getSharedPreferences("cinera_cast_receivers", Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  @Synchronized
  fun all(): List<PairedReceiver> {
    val raw = prefs.getString(KEY_RECEIVERS, null) ?: return emptyList()
    return runCatching {
      json.decodeFromString<List<PairedReceiver>>(raw)
    }.getOrDefault(emptyList())
  }

  @Synchronized
  fun upsert(receiver: PairedReceiver) {
    val next = all().filterNot { it.id == receiver.id } + receiver
    prefs.edit().putString(KEY_RECEIVERS, json.encodeToString(next)).apply()
  }

  @Synchronized
  fun remove(id: String) {
    val next = all().filterNot { it.id == id }
    prefs.edit().putString(KEY_RECEIVERS, json.encodeToString(next)).apply()
  }

  @Synchronized
  fun find(id: String): PairedReceiver? = all().firstOrNull { it.id == id }

  private companion object {
    const val KEY_RECEIVERS = "receivers"
  }
}
