package com.music.spotui.data.catalog

import android.content.Context
import app.myspoti.catalog.ApiProvider
import app.myspoti.catalog.CatalogTrackIds
import app.myspoti.catalog.ItemUri
import app.myspoti.catalog.Match
import app.myspoti.catalog.MetadataApi
import app.myspoti.catalog.MetadataProvider
import app.myspoti.catalog.ProviderChain
import app.myspoti.catalog.ScriptProvider
import app.myspoti.catalog.UpdateResult
import app.myspoti.catalog.accountlessProviders
import app.myspoti.catalog.chainOf
import app.myspoti.host.android.MyspotiRuntime
import com.music.spotui.di.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * The app's metadata catalog ([app.myspoti.catalog]): the providers in the user's order ([MetadataPref]), Spotify
 * among them while an account is signed in (through its own session, [ApiProvider]), behind the contract the UI
 * already reads ([MetadataApi] over Spotify's own implementation). Metadata scripts are always the bundled copies:
 * remote script fetching is disabled, and it also finds the Spotify id of an item from another provider.
 */
object CatalogRuntime {
    /** A generic name with a contact, as MusicBrainz asks; nothing about the user. */
    const val USER_AGENT = "Legato (https://github.com/zhatex/Legato)"

    /** The url of a song of another provider in the UI's lists ([com.music.spotui.data.entity.SongsModel.url]). */
    const val PLAY_PREFIX = "catalog:"

    private const val PREF = "catalog_scripts"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Built(val key: String, val chain: ProviderChain)
    @Volatile private var made: Map<String, MetadataProvider>? = null
    @Volatile private var built: Built? = null

    private val spotify by lazy { ApiProvider(MetadataOrder.SPOTIFY, MyspotiRuntime.spotify.search, MyspotiRuntime.spotify.catalog) }

    /** The ids of the catalog for the listen sync: a track without a Spotify id, looked up. */
    val trackIds by lazy {
        CatalogTrackIds({ chain() }, scope, onFound = { MyspotiRuntime.scope.launch { com.music.spotui.di.AccountSync.listen.refresh() } })
    }

    /** Once, after [MyspotiRuntime.start]: the UI reads its music through the catalog from then on. */
    fun install() {
        MyspotiRuntime.useApi(MetadataApi(MyspotiRuntime.spotify, ::chain, signedIn = { spotify.takeIf { chain().providerOf(it.id) === it } }))
        // Scripts are bundled: no remote fetching. Drop any downloaded set and schedule old versions kept.
        runCatching { File(Graph.app.filesDir, "catalog/scripts").deleteRecursively() }
        runCatching { Graph.app.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply() }
    }

    /** Spotify can be asked: the page is up, no sign-in page open, and the token in hand (else the last sign-in) is an account's. */
    fun signedIn(): Boolean {
        if (!MyspotiRuntime.isStarted || MyspotiRuntime.loginRequired.value) return false
        return MyspotiRuntime.spotify.signedInHint()
            ?: Graph.app.getSharedPreferences("myspoti_prefs", Context.MODE_PRIVATE).getBoolean("LoggedIn", false)
    }

    private fun country(): String = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"

    private fun providers(): Map<String, MetadataProvider> {
        made?.let { return it }
        return accountlessProviders(MyspotiRuntime.apiHttp, USER_AGENT, country(), null).also { made = it }
    }

    /** The chain in the user's order now; made again when the order or the sign-in changes. */
    fun chain(): ProviderChain {
        // The account provider's session, first while signed in: Spotify's, or YouTube Music's (in place of its accountless script).
        val withYtm = com.music.spotui.di.YtmRuntime.chosen && com.music.spotui.di.YtmRuntime.signedIn && "ytmusic" !in MetadataPref.off
        val withSpotify = signedIn() && MetadataOrder.SPOTIFY !in MetadataPref.off
        val key = "${MetadataPref.version}|$withSpotify|$withYtm"
        built?.takeIf { it.key == key }?.let { return it.chain }
        synchronized(this) {
            built?.takeIf { it.key == key }?.let { return it.chain }
            val order = MetadataPref.enabledOrder().let { if (withYtm) listOf("ytmusic") + (it - "ytmusic") else it }
            val account: MetadataProvider? = when {
                withYtm -> com.music.spotui.di.YtmRuntime.metadata
                withSpotify -> spotify
                else -> null
            }
            // Spotify's session stays at its place in the order while YouTube Music's leads.
            val all = providers().let { if (withYtm && withSpotify) it + (MetadataOrder.SPOTIFY to spotify) else it }
            val chain = ProviderChain(chainOf(all, order, account))
            built = Built(key, chain)
            return chain
        }
    }

    // ── Another provider's item, on Spotify ──

    private val spotifyIds = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 256
    }

    private fun known(uri: String): String? = synchronized(spotifyIds) { spotifyIds[uri] }
    private fun keep(uri: String, id: String) = synchronized(spotifyIds) { spotifyIds[uri] = id }

    /** Whether [uri] is an item of another provider than Spotify ("deezer:track:…"). */
    fun isCatalogUri(uri: String): Boolean =
        !uri.startsWith("${MetadataOrder.SPOTIFY}:") && runCatching { ItemUri.parse(uri) }.getOrNull()?.provider in MetadataOrder.ALL

    private fun spotifyOf(c: ProviderChain): MetadataProvider? = c.providerOf(MetadataOrder.SPOTIFY)

    /**
     * The Spotify track of [uri], a track of another provider, with its title and artists: by its ISRC, else the
     * match gate. Null when Spotify is not asked (signed out, turned off), has no such recording, or did not answer.
     */
    suspend fun spotifyTrackFor(uri: String): Pair<String, app.myspoti.api.Track>? =
        (spotifyMatchFor(uri) as? SpotifyMatch.Found)?.let { it.id to it.track }

    /**
     * [spotifyTrackFor] with why there is none. A lookup that could not be answered (the other provider's song or
     * Spotify's search failing, slow or resting) is tried again a few times ([SpotifyMatch.withRetries]) and is never
     * said to be absent from Spotify: reported, "not found on Spotify" on a search's song that played when tapped again.
     */
    suspend fun spotifyMatchFor(uri: String): SpotifyMatch = SpotifyMatch.withRetries { lookUpOnSpotify(uri) }

    private suspend fun lookUpOnSpotify(uri: String): SpotifyMatch {
        val c = chain()
        spotifyOf(c) ?: return SpotifyMatch.NotAsked
        val t = try { c.track(uri) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            return SpotifyMatch.Unavailable("$uri not read: ${e.message ?: e.javaClass.simpleName}")
        }
        known(uri)?.let { return SpotifyMatch.Found(it, t) }
        val isrc = runCatching { c.isrc(uri) }.getOrNull()
        return when (val a = c.counterpartAnswer(MetadataOrder.SPOTIFY, t.name, t.artists.firstOrNull()?.name.orEmpty(), t.durationMs, isrc)) {
            is app.myspoti.catalog.Counterpart.Found -> {
                val id = ItemUri.parse(a.hit.track.uri).id
                keep(uri, id)
                SpotifyMatch.Found(id, t)
            }
            app.myspoti.catalog.Counterpart.Absent -> SpotifyMatch.Absent
            is app.myspoti.catalog.Counterpart.Unknown -> SpotifyMatch.Unavailable(a.why)
        }
    }

    /** The Spotify album of [uri], an album of another provider: the same title by the same first artist. */
    suspend fun spotifyAlbumFor(uri: String): String? {
        known(uri)?.let { return it }
        val c = chain()
        val s = spotifyOf(c) ?: return null
        val a = runCatching { c.album(uri) }.getOrNull() ?: return null
        val artist = a.artists.firstOrNull()?.name.orEmpty()
        val hits = runCatching { s.searchAlbums(if (artist.isBlank()) a.name else "${a.name} $artist", 0, 10).items }.getOrNull().orEmpty()
        val same = hits.firstOrNull { h ->
            Match.title(h.name) == Match.title(a.name) && (artist.isBlank() || h.artists.any { Match.name(it.name) == Match.name(artist) })
        } ?: return null
        return ItemUri.parse(same.uri).id.also { keep(uri, it) }
    }

    /** The Spotify artist of [uri], an artist of another provider: the same name. */
    suspend fun spotifyArtistFor(uri: String): String? {
        known(uri)?.let { return it }
        val c = chain()
        val s = spotifyOf(c) ?: return null
        val name = runCatching { c.artist(uri).name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val same = runCatching { s.searchArtists(name, 0, 10).items }.getOrNull().orEmpty().firstOrNull { Match.name(it.name) == Match.name(name) } ?: return null
        return ItemUri.parse(same.uri).id.also { keep(uri, it) }
    }

    // ── Script updates (disabled: the bundled scripts are always used) ──

    /** Remote script updates are disabled: always null. */
    fun baseUrlOverride(): String? = null

    /** Remote script updates are disabled: refuses any source. */
    fun setBaseUrlOverride(url: String?): Boolean = false

    /** Kept for the CLI: scripts are bundled, so nothing is due. */
    suspend fun updateIfDue() {}

    /** Remote script fetching is off; the app only uses the scripts bundled in its resources. */
    suspend fun update(): UpdateResult = UpdateResult.Rejected("remote script updates are disabled")

    /** What `catalog.status` prints: the bundled scripts in use, the order asked. */
    fun status(): kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.buildJsonObject {
        val c = chain()
        put("version", kotlinx.serialization.json.JsonPrimitive(app.myspoti.catalog.BUNDLED_SCRIPTS_VERSION))
        put("source", kotlinx.serialization.json.JsonPrimitive("bundled"))
        put("bundledVersion", kotlinx.serialization.json.JsonPrimitive(app.myspoti.catalog.BUNDLED_SCRIPTS_VERSION))
        put("baseUrl", kotlinx.serialization.json.JsonPrimitive("bundled"))
        put("overridden", kotlinx.serialization.json.JsonPrimitive(false))
        put("lastCheck", kotlinx.serialization.json.JsonPrimitive("never"))
        put("lastResult", kotlinx.serialization.json.JsonPrimitive("disabled"))
        put("failures", kotlinx.serialization.json.JsonPrimitive(0))
        put("signedIn", kotlinx.serialization.json.JsonPrimitive(signedIn()))
        put("order", kotlinx.serialization.json.JsonArray(MetadataPref.order.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        put("off", kotlinx.serialization.json.JsonArray(MetadataPref.off.sorted().map { kotlinx.serialization.json.JsonPrimitive(it) }))
        put("asked", kotlinx.serialization.json.JsonArray(c.ids.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        put("scripts", kotlinx.serialization.json.buildJsonObject {
            providers().values.filterIsInstance<ScriptProvider>().forEach { s ->
                put(s.id, kotlinx.serialization.json.JsonPrimitive("bundled"))
            }
        })
    }
}
