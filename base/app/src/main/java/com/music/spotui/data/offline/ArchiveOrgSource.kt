package com.music.spotui.data.offline

import android.util.Log
import app.myspoti.extensions.DownloadFile
import com.music.spotui.data.DataSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Built-in download source: free, legal recordings on Archive.org (Internet Archive).
 *
 * No extension is involved. The song's title and artist are searched on Archive.org's public
 * catalogue, the audio files of the first matching items are checked by length, and the ones
 * that fit are offered to [OfflineDownloader] as ordinary download files (MP3, FLAC or M4A),
 * where they go through the same fetch and verification as a download-source extension's files.
 * Nothing from Spotify is downloaded and no DRM is involved.
 */
internal object ArchiveOrgSource {
    private const val TAG = "Offline"
    internal const val PROVIDER = "Archive.org"
    private const val SEARCH_ROWS = 5
    private const val MAX_ITEMS = 3
    private const val MAX_FILES = 6

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(DataSaver.interceptor)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    /** Searches Archive.org for free copies of [title] by [artist]. Throws when Archive.org cannot be reached. */
    suspend fun find(title: String, artist: String, durationMs: Long): List<DownloadFile> {
        if (title.isBlank() || artist.isBlank()) return emptyList()
        var searchSucceeded = false
        var metadataOk = 0
        var metadataFailed = 0
        var lastError: Exception? = null
        for (query in queriesFor(title, artist)) {
            currentCoroutineContext().ensureActive()
            val search = try {
                getJson(searchUrl(query))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                break
            }
            searchSucceeded = true
            val ids = identifiersFromSearch(search, MAX_ITEMS)
            if (ids.isEmpty()) continue
            val files = mutableListOf<DownloadFile>()
            for (id in ids) {
                currentCoroutineContext().ensureActive()
                val metadata = try {
                    getJson(metadataUrl(id))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    metadataFailed++
                    lastError = e
                    continue
                }
                metadataOk++
                files += filesFromMetadata(id, metadata, durationMs)
                if (files.size >= MAX_FILES) break
            }
            if (files.isNotEmpty()) return files.distinctBy { it.url }.take(MAX_FILES)
        }
        if (!searchSucceeded) throw lastError ?: IOException("Archive.org search failed")
        if (metadataFailed > 0 && metadataOk == 0) throw lastError ?: IOException("Archive.org metadata failed")
        return emptyList()
    }

    private suspend fun getJson(url: String): JSONObject = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", OfflineDownloader.DownloadUa)
            .header("Accept", "application/json")
            .build()
        InterruptibleHttp.read(http.newCall(request)) { res ->
            if (!res.isSuccessful) throw IOException("Archive.org HTTP ${res.code}")
            val text = res.body.string()
            if (text.length > 2_000_000) throw IOException("Archive.org answer too large")
            JSONObject(text)
        }
    }

    // ── Pure helpers (unit-tested) ──

    internal fun normalizeSpace(s: String): String = s.replace(Regex("\\s+"), " ").trim()

    /** Removes common edition suffixes ("(Remastered 2011)", "- Live") from a title for a wider search. */
    internal fun cleanTitle(title: String): String {
        var t = normalizeSpace(title)
        t = t.replace(Regex("(?i)\\s*[\\(\\[][^\\)\\]]*(remaster(?:ed)?|version|edit|mix|mono|stereo|deluxe|bonus|live|acoustic)[^\\)\\]]*[\\)\\]]"), "")
        t = t.replace(Regex("(?i)\\s+-\\s+.*(remaster(?:ed)?|version|edit|mix|mono|stereo|deluxe|bonus|live|acoustic).*$"), "")
        return normalizeSpace(t).ifBlank { normalizeSpace(title) }
    }

    /** The first artist of a credit ("A, B" / "A feat. B" → "A"). */
    internal fun primaryArtist(artist: String): String =
        artist.split(Regex("(?i)\\s*(?:,|;|\\bfeat\\.?\\s+|\\bft\\.?\\s+|\\bfeaturing\\s+)"))
            .map(::normalizeSpace).firstOrNull { it.isNotEmpty() } ?: normalizeSpace(artist)

    private fun queryTerm(s: String): String =
        normalizeSpace(s.replace("\"", " ").replace("\\", " ").filter { !it.isISOControl() })

    internal fun queriesFor(title: String, artist: String): List<String> {
        val titles = listOf(queryTerm(title), queryTerm(cleanTitle(title))).filter { it.isNotEmpty() }.distinct()
        val artists = listOf(queryTerm(primaryArtist(artist)), queryTerm(artist)).filter { it.isNotEmpty() }.distinct()
        val out = mutableListOf<String>()
        for (t in titles) {
            if (artists.isEmpty()) {
                out += "title:(\"$t\") AND mediatype:audio"
            } else {
                for (a in artists) out += "title:(\"$t\") AND creator:(\"$a\") AND mediatype:audio"
            }
        }
        return out.distinct().take(3)
    }

    internal fun searchUrl(query: String, rows: Int = SEARCH_ROWS): String =
        "https://archive.org".toHttpUrl().newBuilder()
            .addPathSegment("advancedsearch.php")
            .addQueryParameter("q", query)
            .addQueryParameter("fl[]", "identifier")
            .addQueryParameter("rows", rows.toString())
            .addQueryParameter("output", "json")
            .build().toString()

    internal fun metadataUrl(identifier: String): String =
        "https://archive.org".toHttpUrl().newBuilder()
            .addPathSegment("metadata")
            .addPathSegment(identifier)
            .build().toString()

    internal fun downloadUrl(identifier: String, name: String): String {
        val b = "https://archive.org".toHttpUrl().newBuilder()
            .addPathSegment("download")
            .addPathSegment(identifier)
        for (part in name.split('/')) if (part.isNotEmpty()) b.addPathSegment(part)
        return b.build().toString()
    }

    internal fun identifiersFromSearch(json: JSONObject, max: Int = MAX_ITEMS): List<String> {
        val docs = json.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until docs.length()) {
            val id = docs.optJSONObject(i)?.optString("identifier")?.trim().orEmpty()
            if (id.isNotEmpty() && id !in out) out += id
            if (out.size >= max) break
        }
        return out
    }

    /** "245.32", "4:05" and "1:02:03" → milliseconds; null when absent or not a positive length. */
    internal fun parseLengthMs(raw: String?): Long? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s == "null") return null
        if (s.contains(':')) {
            val parts = s.split(':')
            if (parts.size !in 2..3) return null
            var total = 0.0
            for (p in parts) {
                val v = p.trim().toDoubleOrNull() ?: return null
                if (v < 0) return null
                total = total * 60 + v
            }
            return (total * 1000).toLong().takeIf { it > 0 }
        }
        val sec = s.toDoubleOrNull() ?: return null
        return (sec * 1000).toLong().takeIf { it > 0 }
    }

    internal fun filesFromMetadata(identifier: String, metadata: JSONObject, durationMs: Long): List<DownloadFile> {
        val arr = metadata.optJSONArray("files") ?: return emptyList()
        val ranked = mutableListOf<Pair<Long, DownloadFile>>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (name.isEmpty() || name.startsWith("__") || name.startsWith(".") || f.optBoolean("private", false)) continue
            val format = when (name.substringAfterLast('.', "").lowercase()) {
                "flac" -> "flac"
                "mp3" -> "mp3"
                "m4a" -> "m4a"
                else -> continue
            }
            val lengthMs = parseLengthMs(f.opt("length")?.toString())
            val gap = if (durationMs > 0 && lengthMs != null) abs(lengthMs - durationMs) else Long.MAX_VALUE / 2
            if (durationMs > 0 && lengthMs != null && gap > maxOf(10_000L, durationMs * 10 / 100)) continue
            val size = f.opt("size")?.toString()?.trim()?.toLongOrNull() ?: f.optLong("size").takeIf { it > 0 }
            val file = DownloadFile(
                url = downloadUrl(identifier, name),
                manifest = null,
                headers = emptyMap(),
                format = format,
                bitDepth = null,
                sampleRate = null,
                sizeHint = size,
                provider = PROVIDER,
                isrcMatched = false,
            )
            ranked += gap to file
        }
        return ranked.sortedWith(compareBy<Pair<Long, DownloadFile>> { it.first }.thenBy { if (it.second.lossless) 0 else 1 })
            .map { it.second }
    }
}
