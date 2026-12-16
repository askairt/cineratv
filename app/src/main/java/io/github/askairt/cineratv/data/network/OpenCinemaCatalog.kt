package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.OPEN_CINEMA_ADDON_ID
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource

/**
 * Built-in legal Creative Commons & Public Domain Open Cinema catalog so users can
 * immediately watch high-definition films on first launch without configuring external addons.
 */
object OpenCinemaCatalog {

  data class OpenFilm(
    val detail: MediaDetail,
    val streams: List<StreamSource>
  )

  private val films: List<OpenFilm> = listOf(
    OpenFilm(
      detail = MediaDetail(
        id = "open_big_buck_bunny",
        type = MediaType.MOVIE,
        title = "Big Buck Bunny",
        posterUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
        backdropUrl = "https://peach.blender.org/wp-content/uploads/bbb-splash.png",
        description = "A giant, gentle rabbit awakens to a bright spring morning only to find his woodland peace disrupted by a mischievous trio of bullying rodents. Created as a Creative Commons open animated film by the Blender Institute.",
        releaseInfo = "2008",
        imdbRating = "6.5",
        runtime = "10 min",
        genres = listOf("Animation", "Comedy", "Open Cinema"),
        directors = listOf("Sacha Goedegebure"),
        cast = listOf("Blender Open Movie Project", "Ton Roosendaal"),
        isOpenCinema = true
      ),
      streams = listOf(
        StreamSource(
          id = "open_bbb_1080",
          title = "Open Cinema • 1080p MP4",
          description = "Creative Commons CC-BY 3.0 • Direct Instant Stream",
          addonName = "Open Cinema",
          kind = StreamKind.DIRECT_HTTP,
          url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
          qualityBadge = "1080p"
        )
      )
    ),
    OpenFilm(
      detail = MediaDetail(
        id = "open_sintel",
        type = MediaType.MOVIE,
        title = "Sintel",
        posterUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
        backdropUrl = "https://durian.blender.org/wp-content/uploads/2010/09/sintel_trailer_1080p_still.jpg",
        description = "A lonely young warrior named Sintel searches across frozen mountains and ancient ruins for a baby dragon she once rescued and named Scales, uncovering a heartbreaking truth along her journey.",
        releaseInfo = "2010",
        imdbRating = "7.4",
        runtime = "15 min",
        genres = listOf("Fantasy", "Animation", "Open Cinema"),
        directors = listOf("Colin Levy"),
        cast = listOf("Halina Reijn", "Thom Hoffman"),
        isOpenCinema = true
      ),
      streams = listOf(
        StreamSource(
          id = "open_sintel_1080",
          title = "Open Cinema • 1080p MP4",
          description = "Blender Foundation Open Film • Direct Instant Stream",
          addonName = "Open Cinema",
          kind = StreamKind.DIRECT_HTTP,
          url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
          qualityBadge = "1080p"
        )
      )
    ),
    OpenFilm(
      detail = MediaDetail(
        id = "open_tears_of_steel",
        type = MediaType.MOVIE,
        title = "Tears of Steel",
        posterUrl = "https://mango.blender.org/wp-content/uploads/2012/09/01_thom_celia_bridge.jpg",
        backdropUrl = "https://mango.blender.org/wp-content/uploads/2013/05/07_robots_amsterdam.jpg",
        description = "In a dystopian future Amsterdam, a group of scientists and warriors gather at the Oude Kerk to stage a crucial event from the past in a desperate bid to save the world from destructive robots.",
        releaseInfo = "2012",
        imdbRating = "5.8",
        runtime = "12 min",
        genres = listOf("Sci-Fi", "Action", "Open Cinema"),
        directors = listOf("Ian Hubert"),
        cast = listOf("Derek de Lint", "Sergio Hasselbaink", "Denise Rebergen"),
        isOpenCinema = true
      ),
      streams = listOf(
        StreamSource(
          id = "open_tos_1080",
          title = "Open Cinema • 1080p MP4",
          description = "Blender Mango Open Sci-Fi Film • Direct Instant Stream",
          addonName = "Open Cinema",
          kind = StreamKind.DIRECT_HTTP,
          url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
          qualityBadge = "1080p"
        )
      )
    ),
    OpenFilm(
      detail = MediaDetail(
        id = "open_elephants_dream",
        type = MediaType.MOVIE,
        title = "Elephants Dream",
        posterUrl = "https://orange.blender.org/wp-content/themes/orange/images/media/gallery/s1_proog.jpg",
        backdropUrl = "https://orange.blender.org/wp-content/themes/orange/images/media/gallery/s3_machine.jpg",
        description = "Two companions, Proog and Emo, navigate the surreal, infinite mechanical corridors of a colossal living machine, questioning whether the labyrinth around them is salvation or illusion.",
        releaseInfo = "2006",
        imdbRating = "5.6",
        runtime = "11 min",
        genres = listOf("Sci-Fi", "Surreal", "Open Cinema"),
        directors = listOf("Bassam Kurdali"),
        cast = listOf("Tygo Gernandt", "Cas Jansen"),
        isOpenCinema = true
      ),
      streams = listOf(
        StreamSource(
          id = "open_ed_1080",
          title = "Open Cinema • HD MP4",
          description = "First Blender Open Movie • Direct Instant Stream",
          addonName = "Open Cinema",
          kind = StreamKind.DIRECT_HTTP,
          url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
          qualityBadge = "1080p"
        )
      )
    )
  )

  fun getMediaItems(): List<MediaItem> = films.map { film ->
    MediaItem(
      id = film.detail.id,
      type = film.detail.type,
      title = film.detail.title,
      posterUrl = film.detail.posterUrl,
      backdropUrl = film.detail.backdropUrl,
      releaseInfo = film.detail.releaseInfo,
      imdbRating = film.detail.imdbRating,
      description = film.detail.description,
      genres = film.detail.genres,
      sourceAddonBaseUrl = OPEN_CINEMA_ADDON_ID,
      isOpenCinema = true
    )
  }

  fun getDetailById(id: String): MediaDetail? =
    films.firstOrNull { it.detail.id == id }?.detail

  fun getStreamsForId(id: String): List<StreamSource> =
    films.firstOrNull { it.detail.id == id }?.streams.orEmpty()

  fun search(query: String): List<MediaItem> {
    val q = query.trim().lowercase()
    if (q.isBlank()) return getMediaItems()
    return getMediaItems().filter {
      it.title.lowercase().contains(q) ||
        it.description.lowercase().contains(q) ||
        it.genres.any { g -> g.lowercase().contains(q) }
    }
  }
}
