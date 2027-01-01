package com.music.spotui.data.api

import com.music.spotui.data.entity.SongsModel
import com.music.spotui.di.Graph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The tags a playlist's songs can be filtered by, as the playlist page shows them when its
 * "Filter" action is open. Spotify does not send its own playlist tags through the endpoints the
 * app reads, so they are built from the genres of each track's artists (the same public metadata
 * Spotify shows on an artist's page), grouped into a small set of readable labels.
 */
data class PlaylistFilterIndex(
    val tagsByTrack: Map<String, Set<String>>,
    val chips: List<String>,
) {
    fun tagsOf(song: SongsModel): Set<String> =
        tagsByTrack[song.spotifyTrackId.ifBlank { song.url }].orEmpty()

    /** No chip picked shows everything; otherwise a song needs one of the picked tags. */
    fun matches(song: SongsModel, selected: Set<String>): Boolean =
        selected.isEmpty() || tagsOf(song).any { it in selected }
}

object PlaylistGenres {
    private const val PREFS = "playlist_filter_genres"
    private const val API = "https://api.spotify.com/v1"
    private const val BATCH = 50
    private const val MAX_ARTISTS = 300
    private const val MAX_CHIPS = 14
    private const val REQUEST_TIMEOUT_MS = 5_000L
    private const val TOTAL_TIMEOUT_MS = 12_000L
    private const val SEPARATOR = "\u001F"
    private val ID = Regex("^[A-Za-z0-9]{22}$")
    private val memory = ConcurrentHashMap<String, List<String>>()

    private data class Rule(val label: String, val keywords: List<String>)

    /**
     * Spotify's artist genres are fine-grained ("dance pop", "contemporary r&b", "lo-fi"); the
     * filter offers the broad labels listeners recognise, in this order when counts tie.
     */
    private val rules = listOf(
        Rule("Chill", listOf(
            "chill", "chillhop", "chillout", "chillwave", "ambient", "lo-fi", "lofi", "downtempo",
            "acoustic", "singer-songwriter", "easy listening", "sleep", "relaxation", "dream pop",
            "bedroom pop",
        )),
        Rule("Hip Hop", listOf("hip hop", "hip-hop", "rap", "trap", "drill", "grime", "phonk", "mumble rap")),
        Rule("Beats", listOf("beat", "beats", "instrumental", "hip hop", "hip-hop", "rap", "trap", "drill", "grime", "phonk")),
        Rule("Pop", listOf("pop")),
        Rule("R&B", listOf("r&b", "rnb", "soul", "funk", "neo soul", "motown")),
        Rule("Rock", listOf("rock", "metal", "punk", "grunge", "emo", "hardcore", "shoegaze")),
        Rule("Indie", listOf("indie", "alternative")),
        Rule("Electronic", listOf(
            "electronic", "edm", "house", "techno", "trance", "dubstep", "electro", "synth",
            "eurodance", "hardstyle", "drum and bass", "dnb", "garage", "breakbeat",
        )),
        Rule("Latin", listOf("latin", "reggaeton", "salsa", "bachata", "cumbia", "merengue", "corrido", "norteño")),
        Rule("Country", listOf("country", "folk", "americana", "bluegrass", "honky tonk")),
        Rule("Jazz", listOf("jazz", "blues", "swing", "bossa", "bebop")),
        Rule("Classical", listOf("classical", "orchestra", "opera", "piano", "soundtrack", "score", "chamber music")),
        Rule("New Age", listOf("new age", "meditation", "yoga", "spa", "healing")),
        Rule("Spiritual", listOf("spiritual", "gospel", "christian", "worship", "devotional", "religious")),
        Rule("Afrobeats", listOf("afro", "amapiano", "highlife", "afrobeats", "afropop")),
        Rule("K-Pop", listOf("k-pop")),
        Rule("J-Pop", listOf("j-pop", "anime")),
    )
    private val order = rules.withIndex().associate { it.value.label to it.index }

    /** The readable labels a raw Spotify genre belongs to, in [rules] order, without repeats. */
    fun bucketsForGenre(genre: String): List<String> {
        val text = genre.lowercase(Locale.ROOT).trim()
        if (text.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        for (rule in rules) {
            if (rule.keywords.any { containsWord(text, it) }) out += rule.label
        }
        return out.toList()
    }

    /** Whole-word match, so "beat" does not fire on "afrobeats" and "rap" not on "trap"? (trap is its own keyword). */
    private fun containsWord(text: String, word: String): Boolean {
        var at = text.indexOf(word)
        while (at >= 0) {
            val before = text.getOrNull(at - 1)
            val after = text.getOrNull(at + word.length)
            if ((before == null || !before.isLetterOrDigit()) && (after == null || !after.isLetterOrDigit())) return true
            at = text.indexOf(word, at + 1)
        }
        return false
    }

    private fun artistId(raw: String): String? =
        raw.substringAfterLast(':').takeIf { ID.matches(it) }

    /**
     * Builds the filter for [songs]. Artist genres already on the phone are used at once; the
     * missing ones are read from Spotify in batches of 50, with a short overall time limit so a
     * slow network never keeps the filter waiting. Failures just leave those songs untagged.
     */
    suspend fun load(songs: List<SongsModel>): PlaylistFilterIndex = withContext(Dispatchers.IO) {
        if (songs.isEmpty()) return@withContext PlaylistFilterIndex(emptyMap(), emptyList())
        val prefs = Graph.app.getSharedPreferences(PREFS, 0)
        val artistIdsBySong = songs.associateWith { song ->
            song.artistIds.mapNotNull(::artistId).distinct()
        }
        val frequency = HashMap<String, Int>()
        for (ids in artistIdsBySong.values) for (id in ids) frequency[id] = (frequency[id] ?: 0) + 1
        val missing = frequency.keys
            .filter { !prefs.contains(it) && !memory.containsKey(it) }
            .sortedByDescending { frequency[it] ?: 0 }
            .take(MAX_ARTISTS)
        if (missing.isNotEmpty()) {
            val raw = runCatching { app.myspoti.host.android.MyspotiRuntime.spotify.raw }.getOrNull()
            if (raw != null) {
                val get: suspend (String) -> kotlinx.serialization.json.JsonElement? = { raw.get(it) }
                withTimeoutOrNull(TOTAL_TIMEOUT_MS) {
                    for (batch in missing.chunked(BATCH)) {
                        val fetched = fetchBatch(get, batch) ?: break
                        val found = HashSet<String>()
                        for ((id, genres) in fetched) {
                            found += id
                            remember(prefs, id, genres)
                        }
                        // An artist Spotify did not return has no usable genres; remember that so
                        // the same dead ids are not asked for again on every open.
                        for (id in batch) if (id !in found) remember(prefs, id, emptyList())
                    }
                }
            }
        }
        val buckets = HashMap<String, Set<String>>()
        for (id in frequency.keys) {
            val genres = cachedGenres(prefs, id)
            buckets[id] = genres.flatMap(::bucketsForGenre).toSet()
        }
        val tagsByTrack = HashMap<String, Set<String>>()
        val counts = HashMap<String, Int>()
        for (song in songs) {
            val key = song.spotifyTrackId.ifBlank { song.url }
            val tags = tagsByTrack.getOrPut(key) {
                artistIdsBySong[song].orEmpty().flatMap { buckets[it].orEmpty() }.toSet()
            }
            for (tag in tags) counts[tag] = (counts[tag] ?: 0) + 1
        }
        val chips = counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { order[it.key] ?: Int.MAX_VALUE }
                    .thenBy { it.key }
            )
            .map { it.key }
            .take(MAX_CHIPS)
        PlaylistFilterIndex(tagsByTrack, chips)
    }

    private suspend fun fetchBatch(
        get: suspend (String) -> kotlinx.serialization.json.JsonElement?,
        ids: List<String>,
    ): List<Pair<String, List<String>>>? {
        val url = "$API/artists?ids=${ids.joinToString(",")}"
        val root = try {
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) { get(url) } as? JsonObject
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        val out = ArrayList<Pair<String, List<String>>>()
        for (el in (root["artists"] as? JsonArray).orEmpty()) {
            val obj = el as? JsonObject ?: continue
            val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: continue
            val genres = (obj["genres"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            out += id to genres
        }
        return out
    }

    private fun cachedGenres(prefs: android.content.SharedPreferences, id: String): List<String> {
        memory[id]?.let { return it }
        val value = prefs.getString(id, null) ?: return emptyList()
        val genres = if (value.isEmpty()) emptyList() else value.split(SEPARATOR)
        memory[id] = genres
        return genres
    }

    private fun remember(prefs: android.content.SharedPreferences, id: String, genres: List<String>) {
        memory[id] = genres
        prefs.edit().putString(id, genres.joinToString(SEPARATOR)).apply()
    }
}
