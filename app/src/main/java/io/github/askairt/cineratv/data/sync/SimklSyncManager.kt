package io.github.askairt.cineratv.data.sync

import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.network.SimklClient
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.settings.SimklPrefs

/**
 * Coordinates two-way Library and Watch History sync with Simkl.
 *
 * One [syncNow] pass:
 *  1. pulls remote plantowatch/watching items with IMDb IDs into local Library
 *     (only missing entries are inserted, local entries are never wiped);
 *  2. pulls remote completed items into local Watch History as finished;
 *  3. pushes local Library IMDb items to Simkl's plantowatch list;
 *  4. pushes local finished Watch History IMDb items to Simkl history.
 *
 * Push batches are single POST payloads, never per-item loops, to stay well
 * inside Simkl's Free-tier rate limit (500 requests/day).
 */
class SimklSyncManager(
  private val repository: CineraRepository,
  private val client: SimklClient = SimklClient()
) {

  suspend fun syncNow(): Result<String> = runCatching {
    val settings = SimklPrefs.settings.value
    require(settings.isConnected) { "Connect Simkl first" }
    val clientId = settings.clientId.trim()
    val token = settings.accessToken.trim()

    val remote = client.fetchAllItems(clientId, token).getOrThrow()
    val localLibrary = repository.getAllLibraryItems()
    val localHistory = repository.getAllWatchHistory()

    val localLibraryIds = localLibrary.map { it.id.trim() }.filter(::isImdbId).toSet()
    val localHistoryByKey = localHistory.associateBy { it.key }
    val pulledLibraryIds = linkedSetOf<String>()

    var pulledWatchlist = 0
    var pulledWatched = 0
    val watchStatuses = setOf("plantowatch", "watching")

    remote.all.forEach { item ->
      val imdb = item.imdbId.trim()
      if (!isImdbId(imdb)) return@forEach
      if (item.status in watchStatuses) {
        if (imdb !in localLibraryIds && pulledLibraryIds.add(imdb)) {
          repository.upsertLibraryItem(
            LibraryItemEntity(
              id = imdb,
              type = if (item.mediaType == "series") "series" else "movie",
              title = item.title,
              posterUrl = item.posterUrl,
              backdropUrl = null,
              releaseInfo = item.year?.toString().orEmpty(),
              imdbRating = "",
              description = "",
              isOpenCinema = false
            )
          )
          pulledWatchlist++
        }
      } else if (item.status == "completed") {
        val existing = localHistoryByKey[imdb]
        if (existing == null || !isFinished(existing)) {
          repository.upsertWatchHistoryEntry(
            WatchHistoryEntity(
              key = imdb,
              mediaId = imdb,
              mediaType = if (item.mediaType == "series") "series" else "movie",
              episodeId = null,
              title = item.title,
              subtitle = if (item.year != null) {
                "${item.year} · Watched on Simkl"
              } else {
                "Watched on Simkl"
              },
              posterUrl = item.posterUrl,
              backdropUrl = null,
              streamUrl = null,
              magnetUri = null,
              fileIdx = null,
              positionMs = 1L,
              durationMs = 1L,
              updatedAt = item.watchedAtMs ?: System.currentTimeMillis(),
              headersJson = null
            )
          )
          pulledWatched++
        }
      }
    }

    // Push local library IMDb ids to the Simkl plantowatch list.
    val libraryMovies = linkedSetOf<String>()
    val libraryShows = linkedSetOf<String>()
    localLibrary.forEach { entry ->
      val id = entry.id.trim()
      if (!isImdbId(id)) return@forEach
      if (entry.type.equals("series", ignoreCase = true)) {
        libraryShows.add(id)
      } else {
        libraryMovies.add(id)
      }
    }
    val pushedWatchlist = libraryMovies.size + libraryShows.size
    if (libraryMovies.isNotEmpty() || libraryShows.isNotEmpty()) {
      client.pushWatchlist(clientId, token, libraryMovies.toList(), libraryShows.toList())
        .getOrThrow()
    }

    // Push local finished watch history to Simkl history.
    val watchedMovies = linkedSetOf<String>()
    val watchedShows = linkedSetOf<String>()
    localHistory.filter(::isFinished).forEach { entry ->
      val id = entry.mediaId.trim()
      if (!isImdbId(id)) return@forEach
      if (entry.mediaType.equals("series", ignoreCase = true)) {
        watchedShows.add(id)
      } else {
        watchedMovies.add(id)
      }
    }
    val pushedWatched = watchedMovies.size + watchedShows.size
    if (watchedMovies.isNotEmpty() || watchedShows.isNotEmpty()) {
      client.pushHistory(clientId, token, watchedMovies.toList(), watchedShows.toList())
        .getOrThrow()
    }

    val summary = "Pulled $pulledWatchlist watchlist, $pulledWatched watched · " +
      "Pushed $pushedWatchlist watchlist, $pushedWatched watched"
    SimklPrefs.recordSync(summary)
    summary
  }

  /**
   * Lightweight auto-push used when a title is explicitly marked watched.
   * Silent on non-IMDb local items / ids; callers swallow failures.
   */
  suspend fun pushWatchedEntry(entry: WatchHistoryEntity): Result<Unit> {
    val settings = SimklPrefs.settings.value
    if (!settings.isConnected) {
      return Result.failure(IllegalStateException("Not connected to Simkl"))
    }
    val id = entry.mediaId.trim()
    if (!isImdbId(id)) return Result.success(Unit)
    val isSeries = entry.mediaType.equals("series", ignoreCase = true)
    return client.pushHistory(
      clientId = settings.clientId.trim(),
      accessToken = settings.accessToken.trim(),
      imdbMovieIds = if (isSeries) emptyList() else listOf(id),
      imdbShowIds = if (isSeries) listOf(id) else emptyList()
    )
  }

  private fun isFinished(entry: WatchHistoryEntity): Boolean =
    entry.durationMs > 0L && entry.positionMs >= (entry.durationMs * 9L) / 10L

  private fun isImdbId(value: String): Boolean = IMDB_ID.matches(value)

  private companion object {
    val IMDB_ID = Regex("^tt\\d+$", RegexOption.IGNORE_CASE)
  }
}
