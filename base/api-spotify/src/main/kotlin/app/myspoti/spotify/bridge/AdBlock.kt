package app.myspoti.spotify.bridge

import app.myspoti.spotify.AccountPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * The ad blocker.
 *
 * On a free account the Web Player page is refused the ad media and third-party ad servers of
 * the bundled list ([isBlocked]), Spotify's own track-playback replies have their ads left out
 * ([withoutAds]) and the page's ad managers are switched off by the bridge. The ad blocker for
 * Spotify Connect devices is the other half: while the app sends the music to another device the
 * device is muted for the break (RemoteAdMute), and [active] records that it is the chosen device.
 *
 * A Premium account ([AccountPlan]) has no ads: the ad hosts are let through and nothing of the
 * player's is changed; the audience trackers of the page stay refused.
 */
object AdBlock {
    /**
     * Whether the Connect-device blocker acts: another device of the account plays ([elsewhere]),
     * and it is the one the user sent the music to from the app ([activeId] == [chosenId]); not a
     * Jam's device (`social-connect`) nor a Jam joined as a member ([jamMember], the host's device
     * plays), and never on a Premium account.
     */
    fun activeFor(
        elsewhere: Boolean, activeId: String?, chosenId: String?, jamMember: Boolean,
        premium: Boolean = AccountPlan.isPremium,
    ): Boolean =
        !premium && elsewhere && activeId != null && activeId == chosenId &&
            !activeId.startsWith("social-connect") && !jamMember

    private val _active = MutableStateFlow(false)

    /** The Connect-device blocker acts now (see [activeFor]); set by the app as the device that plays changes. */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    /** Sets [active]: [on] is [activeFor] of the device that plays now. */
    fun setActive(on: Boolean) { _active.value = on && !AccountPlan.isPremium }

    /** One rule of the list: [host] and its subdomains, and only the paths starting with [path] when set. */
    internal data class Rule(val host: String, val path: String?) {
        fun matches(urlHost: String, urlPath: String): Boolean =
            (urlHost == host || urlHost.endsWith(".$host")) && (path == null || urlPath.startsWith(path))
    }

    /** The bundled list, read once: its ad rules and its tracker rules. */
    internal class Rules(val ads: List<Rule>, val trackers: List<Rule>)

    internal val rules: Rules by lazy {
        parse(AdBlock::class.java.getResourceAsStream(LIST)!!.bufferedReader().use { it.readText() })
    }

    /**
     * The list's text: `[ads]` and `[trackers]` sections, one rule a line (`host` or `host/path`),
     * `#` starting a comment. A line before any section, or a section of another name, is ignored.
     */
    internal fun parse(text: String): Rules {
        val ads = ArrayList<Rule>()
        val trackers = ArrayList<Rule>()
        var into: MutableList<Rule>? = null
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            if (line.startsWith('[') && line.endsWith(']')) {
                into = when (line) { "[ads]" -> ads; "[trackers]" -> trackers; else -> null }
                continue
            }
            val slash = line.indexOf('/')
            val rule = if (slash < 0) Rule(line.lowercase(), null) else Rule(line.substring(0, slash).lowercase(), line.substring(slash))
            into?.add(rule)
        }
        return Rules(ads, trackers)
    }

    /** Every host a rule names, for a host that filters by URL pattern before asking [isBlocked] (the desktop one). */
    val hosts: List<String> get() = (rules.ads + rules.trackers).map { it.host }.distinct()

    /**
     * Whether the page is refused [url]: on a free account an ad or tracker host of the list;
     * on Premium only the trackers (Spotify sends no ads there and nothing else is interfered with).
     */
    fun isBlocked(url: String): Boolean {
        val rest = url.substringAfter("://")
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = authority.substringAfterLast('@').substringBefore(':').lowercase()
        val path = rest.drop(authority.length).substringBefore('?').substringBefore('#').ifEmpty { "/" }
        val trackers = rules.trackers.any { it.matches(host, path) }
        if (AccountPlan.isPremium) return trackers
        return trackers || rules.ads.any { it.matches(host, path) }
    }

    /**
     * A track-playback reply (a state machine) with its ads left out, or null when it leads to no
     * ad. Measured on 20/10 (desktop, free account): a refused ad now stays current for good, and
     * every skip or play is refused while it is ("ad_disallow"); only a reload left it. Spotify's
     * state machine ties the ad to the song before it: that song's `advance` (its natural end)
     * goes to the ad, and then `advance` is sent where its `skip_next` goes, so the page plays the
     * next song at the end of this one, as after a skip. Measured: the next song started 60 ms
     * after the end, and Spotify accepted every state the page reported (200). When `skip_next`
     * leads to the ad as well (an ad already left out once), nothing here can help and the reply
     * is left as it is; an ad that is already the current state cannot be left out either.
     */
    fun withoutAds(body: String): Pair<String, List<String>>? {
        if (AccountPlan.isPremium || !AD_HINT.containsMatchIn(body)) return null
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val notes = mutableListOf<String>()
        val out = root.toMutableMap()
        for (key in listOf("state_machine", "previous_state_machine")) {
            val machine = root[key] as? JsonObject ?: continue
            machineWithoutAds(machine, notes)?.let { out[key] = it }
        }
        if (out == root) return null
        return JsonObject(out).toString() to notes
    }

    /**
     * A song whose two ways on — its end and its skip — both lead to an ad: Spotify does that once
     * an ad was left out by [withoutAds]. [nextUri] (the song the page shows as next) is then
     * played just before the song ends: a plain play command, which Spotify answers with a new
     * queue the ad is no longer reached from. Measured on 20/10 (desktop, free account): played
     * 1 s before the end, the next song started at once, every report was answered 200, and the
     * songs after it went on without an ad.
     */
    data class AdAhead(val songUid: String?, val songUri: String?, val nextUri: String)

    /** The last [AdAhead] the host saw in Spotify's replies; the player plays on and clears it. */
    val ahead = MutableStateFlow<AdAhead?>(null)

    /** The [AdAhead] in a track-playback reply (after [withoutAds]), or null. */
    fun adAhead(body: String): AdAhead? = runCatching {
        if (AccountPlan.isPremium || !AD_HINT.containsMatchIn(body)) return null
        val root = Json.parseToJsonElement(body).jsonObject
        val machine = root["state_machine"] as? JsonObject ?: return null
        val tracks = machine["tracks"] as? JsonArray ?: return null
        val states = machine["states"] as? JsonArray ?: return null
        fun index(o: JsonObject?, key: String) = (o?.get(key) as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        fun trackOf(state: Int) = index(states.getOrNull(state) as? JsonObject, "track")?.let { tracks.getOrNull(it) as? JsonObject }
        fun isAd(state: Int) = isAdTrack(trackOf(state))
        fun uriOf(state: Int) = ((trackOf(state)?.get("metadata") as? JsonObject)?.get("uri") as? JsonPrimitive)?.contentOrNull
        val current = index(root["updated_state_ref"] as? JsonObject, "state_index") ?: return null
        if (isAd(current)) return null
        val state = states.getOrNull(current) as? JsonObject ?: return null
        val transitions = state["transitions"] as? JsonObject ?: return null
        fun to(key: String) = index(transitions[key] as? JsonObject, "state_index")
        val end = to("advance") ?: return null
        if (!isAd(end) || to("skip_next")?.let { !isAd(it) } == true) return null
        val next = to("show_next")?.takeIf { !isAd(it) }?.let(::uriOf) ?: return null
        AdAhead((state["track_uid"] as? JsonPrimitive)?.contentOrNull, uriOf(current), next)
    }.getOrNull()

    /**
     * Something in a reply that may be an ad: Spotify's `content_type` "AD", or the markers its
     * metadata carries (the same ones the host's relay and the bridge's `isAd` look for). Only a
     * pre-check: [isAdTrack] decides, on the track itself.
     */
    private val AD_HINT = Regex("\"AD\"|spotify:ad:|\"is_advertisement\"|\"ad_id\"")

    /**
     * A track of a state machine that is an ad: `content_type` "AD", or metadata flagging it
     * (`is_advertisement` true, a `spotify:ad:` uri, an `ad_id`). Seen in every capture so far:
     * all four on each ad, none on a song; a song whose name or album merely says "ad" is no ad.
     */
    fun isAdTrack(track: JsonObject?): Boolean {
        track ?: return false
        if ((track["content_type"] as? JsonPrimitive)?.contentOrNull == "AD") return true
        val metadata = track["metadata"] as? JsonObject ?: return false
        val flag = (metadata["is_advertisement"] as? JsonPrimitive)?.contentOrNull
        if (flag.equals("true", ignoreCase = true)) return true
        if ((metadata["uri"] as? JsonPrimitive)?.contentOrNull?.startsWith("spotify:ad:") == true) return true
        return !(metadata["ad_id"] as? JsonPrimitive)?.contentOrNull.isNullOrBlank()
    }

    /**
     * Why [withoutAds] left a reply that looks like it holds an ad as it was, for the log: what
     * marked it, and what kept it (the ad is the song now, no song to send its way to, no ad track
     * at all). Null when it does not look like one.
     */
    fun whyKept(body: String): String? = runCatching {
        if (AccountPlan.isPremium) return null
        val marker = AD_HINT.find(body)?.value?.trim('"') ?: return null
        val root = Json.parseToJsonElement(body).jsonObject
        val machine = root["state_machine"] as? JsonObject ?: return "$marker: no state machine in the reply"
        val tracks = machine["tracks"] as? JsonArray ?: return "$marker: no tracks"
        val states = machine["states"] as? JsonArray ?: return "$marker: no states"
        fun index(o: JsonObject?, key: String) = (o?.get(key) as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        fun isAd(state: Int) = isAdTrack(index(states.getOrNull(state) as? JsonObject, "track")?.let { tracks.getOrNull(it) as? JsonObject })
        if (tracks.none { isAdTrack(it as? JsonObject) }) return "$marker: no ad track (the marker is elsewhere in the reply)"
        index(root["updated_state_ref"] as? JsonObject, "state_index")?.let { if (isAd(it)) return "$marker: the ad is the current song" }
        val blocked = states.indices.any { i ->
            val t = (states[i] as? JsonObject)?.get("transitions") as? JsonObject ?: return@any false
            !isAd(i) && listOf("advance", "skip_next").all { k -> index(t[k] as? JsonObject, "state_index")?.let(::isAd) == true }
        }
        if (blocked) "$marker: the song before the ad has no other way on (its skip leads to the ad too)"
        else "$marker: no song leads to the ad"
    }.getOrElse { "not readable: ${it.javaClass.simpleName}" }

    private fun machineWithoutAds(machine: JsonObject, notes: MutableList<String>): JsonObject? {
        val tracks = machine["tracks"] as? JsonArray ?: return null
        val states = machine["states"] as? JsonArray ?: return null
        fun trackOf(state: Int) = ((states.getOrNull(state) as? JsonObject)?.get("track") as? JsonPrimitive)
            ?.contentOrNull?.toIntOrNull()?.let { tracks.getOrNull(it) as? JsonObject }
        fun isAd(state: Int) = isAdTrack(trackOf(state))
        fun nameOf(state: Int) = ((trackOf(state)?.get("metadata") as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
        fun indexOf(transition: JsonObject) = (transition["state_index"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        fun uriOf(state: Int) = (trackOf(state)?.get("metadata") as? JsonObject)?.get("uri")?.let { (it as? JsonPrimitive)?.contentOrNull }
        fun repeatsTrack(state: Int) = ((states.getOrNull(state) as? JsonObject)?.get("options") as? JsonObject)
            ?.get("repeating_track")?.let { (it as? JsonPrimitive)?.contentOrNull } == "true"
        // Repeat one: the song's `advance` is its own repeat (the same song, still repeating), and its
        // `skip_next` is the next song with repeat off (captured 21/10). An ad in between leaves the
        // song's end going to the ad: sent to the skip's target it ended the repeat after a few loops
        // (reported: "loops 2-3 times then plays the next song"). The repeat's own state is the playable
        // one of the same song (it has a show_next; the display-only ones have none).
        fun repeatOf(i: Int): Int? = states.indices.firstOrNull { j ->
            j != i && !isAd(j) && repeatsTrack(j) && uriOf(j) != null && uriOf(j) == uriOf(i) &&
                ((states[j] as? JsonObject)?.get("transitions") as? JsonObject)?.get("show_next") is JsonObject
        }
        var changed = false
        val rewritten = states.mapIndexed { i, element ->
            val state = element as? JsonObject ?: return@mapIndexed element
            val transitions = state["transitions"] as? JsonObject ?: return@mapIndexed element
            if (isAd(i)) return@mapIndexed element
            // Only a skip is a state the server knows: `show_next` points at a display-only state,
            // and a page sent there had every report refused (502 unknown_state_ref) and stopped.
            val target = (transitions["skip_next"] as? JsonObject)?.takeIf { t -> indexOf(t)?.let { !isAd(it) } == true }
            val next = transitions.toMutableMap()
            for (key in listOf("advance", "skip_next")) {
                val t = transitions[key] as? JsonObject ?: continue
                if (indexOf(t)?.let(::isAd) != true) continue
                val again = if (key == "advance" && repeatsTrack(i)) repeatOf(i) else null
                if (again != null) {
                    next[key] = JsonObject(t.toMutableMap().apply { put("state_index", JsonPrimitive(again)) })
                    notes += "$key after ${nameOf(i)}: repeated instead of an ad"
                    continue
                }
                // Repeat one: the ad is the song's only way round when Spotify sends no repeat state
                // of it. Sent to the skip's target instead, the repeat ended there (reported: "loops
                // 2-3 times then plays the next song"); left as it is, the ad plays and Spotify's own
                // way on from it is the same song again (the player plays it again otherwise, see
                // SpotifyPlayer.playOn).
                if (key == "advance" && repeatsTrack(i)) continue
                if (target == null) { notes += "$key after ${nameOf(i)}: an ad, and no song to send it to"; continue }
                next[key] = JsonObject(target.toMutableMap().apply { t["paused"]?.let { put("paused", it) } })
                notes += "$key after ${nameOf(i)}: ${indexOf(target)?.let(::nameOf)} instead of an ad"
            }
            if (next == transitions) element else { changed = true; JsonObject(state.toMutableMap().apply { put("transitions", JsonObject(next)) }) }
        }
        return if (changed) JsonObject(machine.toMutableMap().apply { put("states", JsonArray(rewritten)) }) else null
    }

    private const val LIST = "/bridge/page-filter.txt"
}
