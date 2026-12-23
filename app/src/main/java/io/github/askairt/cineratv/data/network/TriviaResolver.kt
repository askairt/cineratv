package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit

/** One crisp editorial note shown in the player's X-Ray trivia tab. */
data class TriviaFact(
  val category: String,
  val text: String
)

/**
 * Zero-API-key Wikipedia resolver for player X-Ray cards.
 *
 * Uses MediaWiki's public search + plaintext extract API (no key, no account)
 * with a short 4s timeout, an explicit editorial User-Agent and an in-memory
 * LRU cache. Network or parse failures resolve to an empty list so playback
 * chrome never shows an error state.
 */
object TriviaResolver {
  private const val USER_AGENT = "CineraTV/1.8 (Android; editorial media client)"
  private const val TIMEOUT_MS = 4_000L
  private const val MAX_FACTS = 6
  private const val MIN_FACTS = 3
  private const val MAX_FACT_CHARS = 240
  private const val MAX_CACHE_ENTRIES = 64

  private val HEADING_REGEX = Regex("""^(={2,6})\s*(.+?)\s*\1$""")
  private val SENTENCE_END_ABBREVIATIONS = setOf(
    "mr", "mrs", "ms", "dr", "prof", "st", "jr", "sr", "vs", "etc",
    "no", "vol", "inc", "ltd", "co", "gen", "sen", "rep", "lt", "capt", "sgt",
    "approx", "e.g", "i.e", "u.s", "u.k", "u.n", "b.c", "a.d"
  )
  private val EXCLUDED_SECTIONS = setOf(
    "plot", "synopsis", "storyline", "premise", "cast", "characters",
    "references", "external links", "further reading", "see also",
    "notes", "footnotes", "bibliography", "sources", "citations", "credits"
  )
  private val PREFERRED_SECTION_KEYWORDS = listOf(
    "production", "filming", "principal photography", "photography",
    "cinematography", "visual effects", "editing", "development", "writing",
    "script", "casting", "release", "marketing", "distribution", "promotion",
    "reception", "box office", "legacy", "impact", "influence", "background",
    "origin", "conception", "adaptation", "music", "score", "soundtrack",
    "design", "trivia", "production notes"
  )
  private val BOILERPLATE_PATTERNS = listOf(
    Regex("""\bmay refer to\b""", RegexOption.IGNORE_CASE),
    Regex("""\bis a disambiguation\b""", RegexOption.IGNORE_CASE),
    Regex("""\bThis article\b"""),
    Regex("""\bRetrieved\b"""),
    Regex("""\bArchived from the original\b"""),
    Regex("""\bISBN\b"""),
    Regex("""\bdoi:""", RegexOption.IGNORE_CASE),
    Regex("""\bcitation needed\b""", RegexOption.IGNORE_CASE),
    Regex("""^\s*List of\b""")
  )

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(4, TimeUnit.SECONDS)
      .readTimeout(4, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  private val cache: MutableMap<String, List<TriviaFact>> = Collections.synchronizedMap(
    object : LinkedHashMap<String, List<TriviaFact>>(64, 0.75f, true) {
      override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<String, List<TriviaFact>>?
      ): Boolean = size > MAX_CACHE_ENTRIES
    }
  )

  /**
   * Fetches 3-6 concise production/trivia/background cards for [title].
   * Optional [year] and [mediaType] steer the Wikipedia search query so a film
   * and a series sharing a title do not resolve to each other.
   */
  suspend fun fetchFacts(
    title: String,
    year: String? = null,
    mediaType: MediaType? = null,
    episodeTitle: String? = null
  ): List<TriviaFact> {
    val cleanTitle = title.trim()
    if (cleanTitle.isBlank()) return emptyList()
    val cleanEpisode = episodeTitle?.trim()?.takeIf { it.isNotBlank() }

    val cacheKey = listOf(
      mediaType?.apiValue.orEmpty(),
      cleanTitle.lowercase(),
      year?.trim().orEmpty(),
      cleanEpisode?.lowercase().orEmpty()
    ).joinToString("|")
    cache[cacheKey]?.let { return it }

    val resolved = withTimeoutOrNull(TIMEOUT_MS) {
      withContext(Dispatchers.IO) {
        fetchRemote(cleanTitle, year, mediaType, cleanEpisode)
      }
    } ?: emptyList()

    cache[cacheKey] = resolved
    return resolved
  }

  /**
   * Extracts the episode name from a player subtitle like `S01E02 • The Pilot`.
   * Returns null for movie stream labels without an episode marker.
   */
  internal fun parseEpisodeTitle(subtitle: String?): String? {
    val raw = subtitle?.trim().orEmpty()
    if (raw.isBlank()) return null
    val bullet = raw.indexOf('•')
    if (bullet >= 0) {
      val after = raw.substring(bullet + 1).trim()
      if (after.isNotBlank()) return after
    }
    val marker = Regex("""^S\d+\s*E\d+\s*[-–—:]\s*(.+)$""", RegexOption.IGNORE_CASE)
    return marker.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
  }

  internal fun clearCache() {
    cache.clear()
  }

  private fun fetchRemote(
    title: String,
    year: String?,
    mediaType: MediaType?,
    episodeTitle: String?
  ): List<TriviaFact> {
    if (!episodeTitle.isNullOrBlank() && mediaType == MediaType.SERIES) {
      val episodeFacts = requestFacts(buildSearchQuery(title, year, mediaType, episodeTitle))
      if (episodeFacts.size >= MIN_FACTS) return episodeFacts
      val seriesQuery = buildSearchQuery(title, year, mediaType)
      val seriesFacts = requestFacts(seriesQuery)
      if (seriesFacts.isNotEmpty()) {
        return (episodeFacts + seriesFacts)
          .distinctBy { it.text.lowercase() }
          .take(MAX_FACTS)
      }
      if (episodeFacts.isNotEmpty()) return episodeFacts
    }
    val query = buildSearchQuery(title, year, mediaType)
    val primary = requestFacts(query)
    if (primary.isNotEmpty()) return primary
    return if (query != title) requestFacts(title) else emptyList()
  }

  private fun requestFacts(query: String): List<TriviaFact> {
    return runCatching {
      val request = Request.Builder()
        .url(buildSearchUrl(query))
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json")
        .build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@use emptyList<TriviaFact>()
        parseResponseJson(response.body?.string().orEmpty())
      }
    }.getOrDefault(emptyList())
  }

  internal fun buildSearchQuery(
    title: String,
    year: String?,
    mediaType: MediaType?,
    episodeTitle: String? = null
  ): String {
    val cleanEpisode = episodeTitle?.trim()?.takeIf { it.isNotBlank() }
    if (cleanEpisode != null && mediaType == MediaType.SERIES) {
      return listOf(title.trim(), cleanEpisode, "TV episode")
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    }
    val parts = mutableListOf(title.trim())
    val cleanYear = year?.trim()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
    if (cleanYear != null) parts.add(cleanYear)
    when (mediaType) {
      MediaType.MOVIE -> parts.add("film")
      MediaType.SERIES -> parts.add("TV series")
      null -> Unit
    }
    return parts.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
  }

  internal fun buildSearchUrl(query: String): String {
    val params = linkedMapOf(
      "action" to "query",
      "format" to "json",
      "formatversion" to "2",
      "generator" to "search",
      "gsrsearch" to query,
      "gsrlimit" to "1",
      "gsrnamespace" to "0",
      "prop" to "extracts",
      "explaintext" to "1",
      "exsectionformat" to "wiki",
      "exlimit" to "1",
      "redirects" to "1",
      "variant" to "en"
    )
    val encoded = params.entries.joinToString("&") { (key, value) ->
      "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
    }
    return "https://en.wikipedia.org/w/api.php?$encoded"
  }

  /** Parses a MediaWiki query/extract JSON payload into editorial fact cards. */
  internal fun parseResponseJson(body: String): List<TriviaFact> {
    if (body.isBlank()) return emptyList()
    return runCatching {
      val root = JSONObject(body)
      val extract = extractFromRoot(root)
      if (extract.isBlank()) emptyList() else extractFactsFromExtract(extract)
    }.getOrDefault(emptyList())
  }

  private fun extractFromRoot(root: JSONObject): String {
    root.optString("extract").takeIf { it.isNotBlank() }?.let { return it }

    val query = root.optJSONObject("query") ?: return ""
    val pages = query.opt("pages") ?: return ""
    val page = when (pages) {
      is JSONArray -> (0 until pages.length())
        .mapNotNull { pages.optJSONObject(it) }
        .firstOrNull { it.has("extract") }
        ?: pages.optJSONObject(0)
      is JSONObject -> pages.keys().asSequence()
        .mapNotNull { pages.optJSONObject(it) }
        .firstOrNull { it.has("extract") }
        ?: pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }.firstOrNull()
      else -> null
    } ?: return ""
    return page.optString("extract")
  }

  /**
   * Pure section/sentence extractor used by the resolver and unit tests.
   * Prefers lead "background" plus Production/Filming/Release/Reception/Legacy
   * sections, skips Plot/Cast/References boilerplate, and returns 3-6 cards.
   */
  internal fun extractFactsFromExtract(plainText: String): List<TriviaFact> {
    val cleaned = plainText.replace("\r\n", "\n").replace('\r', '\n').trim()
    if (cleaned.isBlank()) return emptyList()

    val sections = splitSections(cleaned)
    val facts = mutableListOf<TriviaFact>()
    val seen = mutableSetOf<String>()

    fun addCandidates(candidates: List<TriviaFact>, maxToAdd: Int) {
      var added = 0
      for (fact in candidates) {
        if (added >= maxToAdd || facts.size >= MAX_FACTS) break
        val key = dedupeKey(fact.text)
        if (key.length >= 12 && seen.add(key)) {
          facts.add(fact)
          added++
        }
      }
    }

    val introBody = sections.firstOrNull { it.first == null }?.second.orEmpty()
    val introCandidates = if (introBody.isNotBlank()) {
      factsFromBody(null, introBody, maxFacts = 3)
    } else {
      emptyList()
    }
    addCandidates(introCandidates, 1)

    val preferredSections = sections.filter { (heading, _) ->
      heading != null && !isExcludedSection(heading) && isPreferredSection(heading)
    }
    for ((heading, body) in preferredSections) {
      if (facts.size >= MAX_FACTS) break
      val candidates = factsFromBody(heading, body, maxFacts = 2)
      addCandidates(candidates, minOf(2, MAX_FACTS - facts.size))
    }

    if (facts.size < MIN_FACTS) {
      addCandidates(introCandidates, MIN_FACTS - facts.size)
    }

    if (facts.size < MIN_FACTS) {
      val preferredHeadings = preferredSections.mapNotNull { it.first }.toSet()
      val fallbackSections = sections.filter { (heading, _) ->
        heading != null && heading !in preferredHeadings && !isExcludedSection(heading)
      }
      for ((heading, body) in fallbackSections) {
        if (facts.size >= MIN_FACTS) break
        addCandidates(factsFromBody(heading, body, maxFacts = 1), 1)
      }
    }

    return facts.take(MAX_FACTS)
  }

  private fun splitSections(plainText: String): List<Pair<String?, String>> {
    val lines = plainText.split('\n')
    val sections = mutableListOf<Pair<String?, StringBuilder>>()
    var currentHeading: String? = null
    var currentBody = StringBuilder()

    fun flush() {
      if (currentHeading != null || currentBody.isNotBlank()) {
        sections.add(currentHeading to currentBody)
      }
    }

    for (line in lines) {
      val match = HEADING_REGEX.matchEntire(line.trim())
      if (match != null) {
        flush()
        currentHeading = match.groupValues[2].trim()
        currentBody = StringBuilder()
      } else {
        currentBody.append(line).append('\n')
      }
    }
    flush()
    return sections.map { it.first to it.second.toString().trim() }
  }

  private fun factsFromBody(
    heading: String?,
    body: String,
    maxFacts: Int
  ): List<TriviaFact> {
    val out = mutableListOf<TriviaFact>()
    val category = categoryForHeading(heading)
    val paragraphs = body.split(Regex("""\n\s*\n"""))
      .map { it.replace('\n', ' ').trim() }
      .filter { it.isNotBlank() }

    for (paragraph in paragraphs) {
      if (out.size >= maxFacts) break
      val sentences = splitSentences(paragraph).filterNot(::isBoilerplate)
      var index = 0
      while (index < sentences.size && out.size < maxFacts) {
        val first = sentences[index]
        if (first.length < 35) {
          index++
          continue
        }
        var factText = first
        if (index + 1 < sentences.size) {
          val second = sentences[index + 1]
          if (second.length >= 25 && factText.length + 1 + second.length <= MAX_FACT_CHARS) {
            factText = "$first $second"
            index += 2
          } else {
            index++
          }
        } else {
          index++
        }
        toCrispFact(factText)?.let { out.add(TriviaFact(category, it)) }
      }
    }
    return out
  }

  private fun toCrispFact(raw: String): String? {
    val clean = sanitizeFactText(raw)
    if (clean.length < 35 || isBoilerplate(clean)) return null
    if (clean.length <= MAX_FACT_CHARS) return clean
    val cut = clean.take(MAX_FACT_CHARS)
    val boundary = cut.lastIndexOfAny(charArrayOf(' ', ',', ';'))
    val sliced = if (boundary > 80) cut.substring(0, boundary) else cut
    return sliced.trimEnd(' ', ',', ';', ':', '-', '—') + "…"
  }

  internal fun sanitizeFactText(raw: String): String {
    var text = raw
    text = text.replace(Regex("""<ref[^>]*>.*?</ref>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
    text = text.replace(Regex("""<[^>]+>"""), " ")
    text = decodeEntities(text)
    text = text.replace(
      Regex("""\[(?:\d+|nb\s*\d+|citation needed|note \d+|[a-e])\]""", RegexOption.IGNORE_CASE),
      ""
    )
    text = text.replace(Regex("""\{\{[^{}]*\}\}"""), " ")
    text = text.replace('\u00A0', ' ')
    text = text.replace(Regex("""[\u200B-\u200D\uFEFF]"""), "")
    text = text.replace(Regex("""\s+"""), " ").trim()
    text = text.replace(Regex("""\s+([,.;:!?])"""), "$1")
    text = text.replace(Regex("""^[•*\-–—]\s*"""), "")
    return text.trim()
  }

  private fun decodeEntities(raw: String): String {
    var text = raw
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&apos;", "'")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
    text = Regex("""&#(x?[0-9A-Fa-f]+);""").replace(text) { found ->
      val body = found.value.drop(2).dropLast(1)
      val hex = body.startsWith("x", ignoreCase = true)
      val code = body.removePrefix("x").removePrefix("X").toIntOrNull(if (hex) 16 else 10)
      if (code == null || code <= 0 || code > 0x10FFFF) {
        found.value
      } else {
        runCatching { String(Character.toChars(code)) }.getOrDefault(found.value)
      }
    }
    return text
  }

  internal fun splitSentences(paragraph: String): List<String> {
    val text = sanitizeFactText(paragraph)
    if (text.isBlank()) return emptyList()
    val out = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < text.length) {
      val ch = text[i]
      current.append(ch)
      if (ch == '.' || ch == '!' || ch == '?') {
        var j = i + 1
        while (j < text.length && (text[j] == '"' || text[j] == '”' || text[j] == ')' || text[j] == '\'')) {
          current.append(text[j])
          j++
        }
        var k = j
        while (k < text.length && text[k].isWhitespace()) k++
        val nextChar = if (k < text.length) text[k] else null
        val startsSentence = nextChar != null &&
          (nextChar.isUpperCase() || nextChar.isDigit() || nextChar == '"' || nextChar == '“' || nextChar == '\'')
        val separator = j >= text.length || (j < text.length && text[j].isWhitespace() && startsSentence)
        if (separator && !endsWithAbbreviation(current.toString())) {
          out.add(current.toString().trim())
          current.clear()
          i = k - 1
        }
      }
      i++
    }
    if (current.isNotBlank()) out.add(current.toString().trim())
    return out.filter { it.isNotBlank() }
  }

  private fun endsWithAbbreviation(text: String): Boolean {
    val trimmed = text.trimEnd()
    if (!trimmed.endsWith(".")) return false
    val builder = StringBuilder()
    var idx = trimmed.length - 1
    while (idx >= 0) {
      val c = trimmed[idx]
      if (!c.isLetter() && c != '.') break
      builder.append(c)
      idx--
    }
    val token = builder.reverse().toString()
    val lowerToken = token.lowercase()
    val core = lowerToken.removeSuffix(".")
    if (core.isBlank()) return false
    if (core in SENTENCE_END_ABBREVIATIONS) return true
    // Initialisms such as "U.S." or single initials ("J.") do not end a sentence.
    val letters = core.filter { it.isLetter() }
    if (letters.length == 1) return true
    return lowerToken.count { it == '.' } >= 2 && letters.length <= 4
  }

  internal fun categoryForHeading(heading: String?): String {
    if (heading.isNullOrBlank()) return "BACKGROUND"
    val key = heading.lowercase()
    return when {
      key.contains("casting") -> "CASTING"
      key.contains("music") || key.contains("score") || key.contains("soundtrack") -> "MUSIC"
      key.contains("production") || key.contains("filming") || key.contains("photography") ||
        key.contains("visual effects") || key.contains("cinematography") ||
        key.contains("editing") || key.contains("design") -> "PRODUCTION"
      key.contains("development") || key.contains("writing") || key.contains("script") ||
        key.contains("origin") || key.contains("conception") || key.contains("adaptation") ||
        key.contains("background") -> "BACKGROUND"
      key.contains("release") || key.contains("marketing") || key.contains("distribution") ||
        key.contains("promotion") -> "RELEASE"
      key.contains("reception") || key.contains("box office") || key.contains("accolade") ||
        key.contains("award") || key.contains("critical") || key.contains("review") -> "RECEPTION"
      key.contains("legacy") || key.contains("impact") || key.contains("influence") ||
        key.contains("cultural") -> "LEGACY"
      else -> "TRIVIA"
    }
  }

  private fun isExcludedSection(heading: String): Boolean {
    val key = heading.lowercase().trim()
    if (key in EXCLUDED_SECTIONS) return true
    return key.startsWith("plot") ||
      key.startsWith("cast ") ||
      key.startsWith("see also") ||
      key.contains("references") ||
      key.contains("external links") ||
      key.contains("further reading")
  }

  private fun isPreferredSection(heading: String): Boolean {
    val key = heading.lowercase()
    return PREFERRED_SECTION_KEYWORDS.any { key.contains(it) }
  }

  private fun isBoilerplate(text: String): Boolean = BOILERPLATE_PATTERNS.any { it.containsMatchIn(text) }

  private fun dedupeKey(text: String): String =
    text.lowercase().replace(Regex("""[^a-z0-9]"""), "").take(160)
}
