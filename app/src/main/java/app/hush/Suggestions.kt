package app.hush

import android.content.Context
import android.content.SharedPreferences
import app.hush.net.ArtistItem
import app.hush.net.CollectionItem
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

    /**
     * [fallbackArtists] are used when Hush has not learned your taste yet (for example the artists in
     * your region's trending row).
     */
    suspend fun build(fallbackArtists: List<String>): Result = coroutineScope {
        val known = Affinity.topArtists(8)
        val knownKeys = known.map { it.trim().lowercase() }.toSet()
        val seeds = (known + fallbackArtists).distinctBy { it.trim().lowercase() }
            .filter { !Taste.isArtistBlocked(it) }
            .take(5)

        // Artists: those that show up most among songs related to what you love, new ones first.
        val seedSongs = Affinity.topSongs(4)
        val counts = LinkedHashMap<String, Int>()
        val related = seedSongs.map { s -> async { runCatching { YtMusic.related(s.url) }.getOrDefault(emptyList()) } }.awaitAll()
        related.flatten().forEach { song ->
            val name = song.artist.trim()
            if (name.isNotBlank() && !Taste.isArtistBlocked(name)) counts[name] = (counts[name] ?: 0) + 1
        }
        val newOnes = counts.entries.sortedByDescending { it.value }.map { it.key }
            .filter { it.lowercase() !in knownKeys }
        val names = (newOnes.take(6) + known.take(3) + fallbackArtists).distinctBy { it.trim().lowercase() }
            .filter { !Taste.isArtistBlocked(it) }
            .take(8)
        val artists = names.map { name ->
            async {
                val found = runCatching { YtMusic.searchArtists(name) }.getOrDefault(emptyList())
                found.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: found.firstOrNull()
            }
        }.awaitAll().filterNotNull().distinctBy { it.name.lowercase() }.filter { !Taste.isArtistBlocked(it.name) }

        // Playlists: found by searching for the artists you play most.
        val playlists = seeds.map { name ->
            async { runCatching { YtMusic.searchCollections("$name hits", albums = false) }.getOrDefault(emptyList()).take(2) }
        }.awaitAll().flatten().distinctBy { it.url }.take(8)

        val rnd = kotlin.random.Random(System.currentTimeMillis() / 86_400_000L)
        val result = Result(artists, playlists.shuffled(rnd))
        if (artists.isNotEmpty() || playlists.isNotEmpty()) save(result)
        result
    }
}
