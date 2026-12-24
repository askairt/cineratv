package io.github.askairt.cineratv.data.provider

import android.content.Context
import io.github.askairt.cineratv.model.ProviderOutcome
import io.github.askairt.cineratv.model.ProviderReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ProviderHealth(
  val providerName: String,
  val lastQueryAtMs: Long = 0L,
  val lastDurationMs: Long = 0L,
  val averageDurationMs: Long = 0L,
  val queryCount: Int = 0,
  val successCount: Int = 0,
  val lastSuccessAtMs: Long = 0L,
  val lastOutcome: ProviderOutcome? = null,
  val lastMessage: String = "",
  val lastMatchedTitle: String? = null,
  val lastMatchedYear: Int? = null,
  val lastResultCount: Int = 0
)

@Serializable
private data class HealthSnapshot(
  val providers: Map<String, ProviderHealth> = emptyMap()
)

/**
 * Last known health of each CloudStream provider. Updated by the resolver on
 * every real query/test and persisted so the diagnostics screen survives a
 * restart.
 */
object ProviderHealthStore {
  private const val PREFS = "cinera_provider_health"
  private const val KEY_SNAPSHOT = "snapshot"
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private var appContext: Context? = null
  private val _health = MutableStateFlow<Map<String, ProviderHealth>>(emptyMap())
  val health: StateFlow<Map<String, ProviderHealth>> = _health.asStateFlow()

  fun attach(context: Context) {
    appContext = context.applicationContext
    val stored = prefs()?.getString(KEY_SNAPSHOT, null) ?: return
    val loaded = runCatching {
      json.decodeFromString(HealthSnapshot.serializer(), stored).providers
    }.getOrDefault(emptyMap())
    if (loaded.isNotEmpty()) _health.value = loaded
  }

  fun record(report: ProviderReport, nowMs: Long = System.currentTimeMillis()) {
    _health.update { current ->
      val previous = current[report.providerName]
      val queries = (previous?.queryCount ?: 0) + 1
      val average = (
        (previous?.averageDurationMs ?: 0L) * (previous?.queryCount ?: 0) +
          report.durationMs
        ) / queries
      val succeeded = report.outcome == ProviderOutcome.SUCCESS &&
        report.resultCount > 0
      val updated = ProviderHealth(
        providerName = report.providerName,
        lastQueryAtMs = nowMs,
        lastDurationMs = report.durationMs,
        averageDurationMs = average,
        queryCount = queries,
        successCount = (previous?.successCount ?: 0) + if (succeeded) 1 else 0,
        lastSuccessAtMs = if (succeeded) nowMs else previous?.lastSuccessAtMs ?: 0L,
        lastOutcome = report.outcome,
        lastMessage = report.message,
        lastMatchedTitle = report.matchedTitle,
        lastMatchedYear = report.matchedYear,
        lastResultCount = report.resultCount
      )
      current + (report.providerName to updated)
    }
    persist()
  }

  fun clear() {
    _health.value = emptyMap()
    prefs()?.edit()?.remove(KEY_SNAPSHOT)?.apply()
  }

  /** Simulates a fresh process with the same persisted SharedPreferences. */
  internal fun clearInMemoryOnlyForTest() {
    _health.value = emptyMap()
  }

  private fun persist() {
    val text = runCatching {
      json.encodeToString(HealthSnapshot.serializer(), HealthSnapshot(_health.value))
    }.getOrNull() ?: return
    prefs()?.edit()?.putString(KEY_SNAPSHOT, text)?.apply()
  }

  private fun prefs() =
    appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
