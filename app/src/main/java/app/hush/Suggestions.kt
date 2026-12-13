package app.hush

import android.content.Context
import android.content.SharedPreferences
import app.hush.net.ArtistItem
import app.hush.net.CollectionItem
import app.hush.net.Block
import app.hush.net.NetGate
import app.hush.net.YtMusic
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Suggested artists" and "Suggested playlists" on Home. They are worked out from the artists you
 * play most (kept on your phone). Only artist names are sent to YouTube Music to find them. The
 * result is kept for the day so Home stays quick.
 */
object Suggestions {
    class Result(val artists: List<ArtistItem>, val playlists: List<CollectionItem>)

    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.getSharedPreferences("hush_suggestions", Context.MODE_PRIVATE)
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** Today's saved suggestions, or null if there are none yet. */
    fun cached(): Result? {
        if (!::sp.isInitialized || sp.getString("day", "") != today()) return null
        return runCatching {
            val a = JSONArray(sp.getString("artists", "[]"))
            val p = JSONArray(sp.getString("playlists", "[]"))
            val artists = (0 until a.length()).map {
                val o = a.getJSONObject(it)
                ArtistItem(o.getString("n"), o.optString("t").ifBlank { null }, o.optLong("s"))
            }
            val playlists = (0 until p.length()).map {
                val o = p.getJSONObject(it)
                CollectionItem(o.getString("t"), o.optString("st"), o.getString("u"), o.optString("i").ifBlank { null }, o.optLong("c"))
            }
            if (artists.isEmpty() && playlists.isEmpty()) null else Result(artists, playlists)
        }.getOrNull()
    }

    private fun save(r: Result) {
        if (!::sp.isInitialized) return
        val a = JSONArray()
        r.artists.forEach { a.put(JSONObject().put("n", it.name).put("t", it.thumb ?: "").put("s", it.subscribers)) }
        val p = JSONArray()
        r.playlists.forEach {
            p.put(JSONObject().put("t", it.title).put("st", it.subtitle).put("u", it.url).put("i", it.thumb ?: "").put("c", it.count))
        }
        sp.edit().putString("day", today()).putString("artists", a.toString()).putString("playlists", p.toString()).apply()
    }

    fun clear() {
        if (::sp.isInitialized) sp.edit().clear().apply()
    }

    private const val PHOTO_KEEP_MS = 7L * 24 * 60 * 60 * 1000

    /** An artist's photo and name found earlier, kept for a week so repeat opens ask YouTube nothing. */
    private fun cachedArtist(name: String): ArtistItem? {
        if (!::sp.isInitialized) return null
        val raw = sp.getString("a:" + name.trim().lowercase(), null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            if (System.currentTimeMillis() - o.getLong("at") > PHOTO_KEEP_MS) return null
            ArtistItem(o.getString("n"), o.optString("t").ifBlank { null }, o.optLong("s"))
        }.getOrNull()
    }

    private fun saveArtist(query: String, a: ArtistItem) {
        if (!::sp.isInitialized) return
        sp.edit().putString(
            "a:" + query.trim().lowercase(),
            JSONObject().put("n", a.name).put("t", a.thumb ?: "").put("s", a.subscribers)
                .put("at", System.currentTimeMillis()).toString()
        ).apply()
    }

    /**
     * [fallbackArtists] are artists from the Home rows already loaded; they fill in when Hush has not
     * learned your taste yet. Nothing here needs song-info requests: names come from your own listening,
     * photos are saved for a week, and at most 3 playlist searches are made per day.
     */
    suspend fun build(fallbackArtists: List<String>): Result = coroutineScope {
        val known = Affinity.topArtists(8)
        val names = (known + fallbackArtists).distinctBy { it.trim().lowercase() }
            .filter { !Taste.isArtistBlocked(it) }
            .take(8)

        val paused = Block.homePaused()
        val artists = names.map { name ->
            async {
                cachedArtist(name) ?: if (paused) null else {
                    val found = runCatching { NetGate.run { YtMusic.searchArtists(name) } }.getOrDefault(emptyList())
                    val pick = found.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: found.firstOrNull()
                    pick?.also { saveArtist(name, it) }
                }
            }
        }.awaitAll().filterNotNull().distinctBy { it.name.lowercase() }.filter { !Taste.isArtistBlocked(it.name) }

        // Playlists: found by searching for the artists you play most (at most 3 searches a day).
        val playlists = if (paused) emptyList() else {
            names.take(3).map { name ->
                async {
                    runCatching { NetGate.run { YtMusic.searchCollections("$name hits", albums = false) } }
                        .getOrDefault(emptyList()).take(3)
                }
            }.awaitAll().flatten().distinctBy { it.url }.take(8)
        }

        val rnd = kotlin.random.Random(System.currentTimeMillis() / 86_400_000L)
        val result = Result(artists, playlists.shuffled(rnd))
        if (!paused && (artists.isNotEmpty() || playlists.isNotEmpty())) save(result)
        result
    }
}
