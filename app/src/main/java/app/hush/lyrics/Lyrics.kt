package app.hush.lyrics

import android.content.Context
import app.hush.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** One line of lyrics. [timeMs] is when it starts; it is -1 for text without timing. */
data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val source: String)

/** What the lyrics card shows. */
sealed interface LyricsUi {
    object Loading : LyricsUi
    object None : LyricsUi
    data class Found(val lyrics: Lyrics) : LyricsUi
}

/**
 * Finds lyrics for the song that is playing. Only used when "Show lyrics" is turned on in Settings.
 *
 * Sources are tried one after another and each has a short time limit, so a slow or broken one
 * cannot hold up the next:
 *   1. LRCLIB (open lyrics database, has timing)
 *   2. NetEase Music (unofficial, has timing, good for regional songs)
 *   3. lyrics.ovh (plain text, no timing, last resort)
 * Each source only gets the song title, artist and length. Results are saved on the phone, so a song
 * is looked up once.
 */
object LyricsRepo {

    private lateinit var dir: File

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    private const val UA = "Hush (https://github.com/mananmadani/HUSH-ANDROID)"
    private const val NONE_RETRY_MS = 3L * 24 * 60 * 60 * 1000
    private const val MAX_FILES = 400

    fun init(context: Context) {
        dir = File(context.filesDir, "lyrics").also { it.mkdirs() }
    }

    /** Remove every saved lyric. */
    fun clearCache() {
        if (::dir.isInitialized) dir.listFiles()?.forEach { it.delete() }
    }

    suspend fun load(mediaId: String, title: String, artist: String, durationSec: Long): Lyrics? =
        withContext(Dispatchers.IO) {
            if (!::dir.isInitialized || title.isBlank()) return@withContext null
            val file = File(dir, key(mediaId))
            readCache(file)?.let { return@withContext if (it.none) null else it.lyrics }

            val t = cleanTitle(title)
            val a = cleanArtist(artist)
            var plainFallback: Lyrics? = null
            val sources: List<Pair<String, () -> Lyrics?>> = listOf(
                "LRCLIB" to { fromLrclib(t, a, durationSec) },
                "NetEase Music" to { fromNetease(t, a, durationSec) },
                "lyrics.ovh" to { fromOvh(t, a) }
            )
            for ((_, fetch) in sources) {
                val found = runCatching { fetch() }.getOrNull() ?: continue
                if (found.synced) {
                    save(file, found)
                    return@withContext found
                }
                if (plainFallback == null) plainFallback = found
            }
            if (plainFallback != null) {
                save(file, plainFallback)
            } else {
                // Remember "nothing found" for a few days, so the sources are not asked every play.
                runCatching { file.writeText(JSONObject().put("none", true).put("at", System.currentTimeMillis()).toString()) }
            }
            plainFallback
        }

    // --- Sources -----------------------------------------------------------

    private fun fromLrclib(title: String, artist: String, durationSec: Long): Lyrics? {
        val urls = listOf(
            "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title).addQueryParameter("artist_name", artist).build(),
            "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", "$title $artist".trim()).build()
        )
        var plain: Lyrics? = null
        for (url in urls) {
            val body = get(Request.Builder().url(url).header("User-Agent", UA).build()) ?: continue
            val arr = JSONArray(body)
            var best: JSONObject? = null
            var bestScore = Int.MAX_VALUE
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optBoolean("instrumental")) continue
                val dur = o.optDouble("duration", 0.0)
                val gap = if (durationSec > 0 && dur > 0) abs(dur - durationSec).toInt() else 0
                if (durationSec > 0 && dur > 0 && gap > 6) continue
                if (!sameSong(o.optString("trackName"), title)) continue
                val hasSynced = o.optString("syncedLyrics").isNotBlank()
                val score = gap * 2 + if (hasSynced) 0 else 100
                if (score < bestScore) { best = o; bestScore = score }
            }
            val o = best ?: continue
            parseLrc(o.optString("syncedLyrics"), "LRCLIB")?.let { return it }
            if (plain == null) plain = parsePlain(o.optString("plainLyrics"), "LRCLIB")
        }
        return plain
    }

    private fun fromNetease(title: String, artist: String, durationSec: Long): Lyrics? {
        val search = "https://music.163.com/api/search/get/web".toHttpUrl().newBuilder()
            .addQueryParameter("s", "$title $artist".trim())
            .addQueryParameter("type", "1")
            .addQueryParameter("offset", "0")
            .addQueryParameter("limit", "6")
            .build()
        val body = get(neteaseRequest(search)) ?: return null
        val songs = JSONObject(body).optJSONObject("result")?.optJSONArray("songs") ?: return null
        var bestId = 0L
        var bestScore = Int.MAX_VALUE
        for (i in 0 until songs.length()) {
            val s = songs.optJSONObject(i) ?: continue
            if (!sameSong(s.optString("name"), title)) continue
            val dur = s.optLong("duration", 0L) / 1000.0
            val gap = if (durationSec > 0 && dur > 0) abs(dur - durationSec).toInt() else 0
            if (durationSec > 0 && dur > 0 && gap > 6) continue
            val artists = s.optJSONArray("artists")
            var artistOk = artist.isBlank()
            if (artists != null) for (j in 0 until artists.length()) {
                if (sameArtist(artists.optJSONObject(j)?.optString("name").orEmpty(), artist)) artistOk = true
            }
            val score = gap * 2 + if (artistOk) 0 else 60
            if (score < bestScore) { bestId = s.optLong("id"); bestScore = score }
        }
        if (bestId == 0L || bestScore >= 60) return null
        val lyricUrl = "https://music.163.com/api/song/lyric".toHttpUrl().newBuilder()
            .addQueryParameter("id", bestId.toString())
            .addQueryParameter("lv", "1")
            .addQueryParameter("kv", "1")
            .addQueryParameter("tv", "-1")
            .build()
        val lyricBody = get(neteaseRequest(lyricUrl)) ?: return null
        val lrc = JSONObject(lyricBody).optJSONObject("lrc")?.optString("lyric").orEmpty()
        return parseLrc(lrc, "NetEase Music") ?: parsePlain(lrc, "NetEase Music")
    }

    private fun neteaseRequest(url: okhttp3.HttpUrl) = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0")
        .header("Referer", "https://music.163.com/")
        .header("Cookie", "appver=2.0.2")
        .build()

    private fun fromOvh(title: String, artist: String): Lyrics? {
        if (artist.isBlank()) return null
        val url = "https://api.lyrics.ovh/v1/".toHttpUrl().newBuilder()
            .addPathSegment(artist).addPathSegment(title).build()
        val body = get(Request.Builder().url(url).header("User-Agent", UA).build()) ?: return null
        return parsePlain(JSONObject(body).optString("lyrics"), "lyrics.ovh")
    }

    private fun get(request: Request): String? =
        http.newCall(request).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }

    // --- Parsing -----------------------------------------------------------

    private val STAMP = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /** Parse LRC text. Returns null when there is not enough timed text. */
    internal fun parseLrc(text: String, source: String): Lyrics? {
        if (text.isBlank()) return null
        val out = ArrayList<LyricLine>()
        for (raw in text.lines()) {
            val stamps = STAMP.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val line = raw.substring(stamps.last().range.last + 1).trim()
            if (line.isEmpty()) continue
            for (m in stamps) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                out.add(LyricLine((min * 60 + sec) * 1000 + ms, line))
            }
        }
        if (out.size < 5) return null
        return Lyrics(out.sortedBy { it.timeMs }, synced = true, source = source)
    }

    /** Plain text lyrics, with any timing tags removed. */
    internal fun parsePlain(text: String, source: String): Lyrics? {
        val lines = text.lines()
            .map { STAMP.replace(it, "").trim() }
            .filterNot { it.startsWith("[") && it.endsWith("]") && it.contains(":") }
        if (lines.count { it.isNotBlank() } < 4) return null
        // Keep single blank lines between verses, drop runs of them.
        val out = ArrayList<LyricLine>()
        for (l in lines) {
            if (l.isBlank() && (out.isEmpty() || out.last().text.isBlank())) continue
            out.add(LyricLine(-1, l))
        }
        while (out.isNotEmpty() && out.last().text.isBlank()) out.removeAt(out.lastIndex)
        return Lyrics(out, synced = false, source = source)
    }

    // --- Cleaning and matching --------------------------------------------

    private val NOISE = Regex(
        """(?i)\s*[(\[][^)\]]*(official|video|audio|lyric|visuali[sz]er|hd|4k|full song|from\s|music video|slowed|reverb)[^)\]]*[)\]]"""
    )

    internal fun cleanTitle(title: String): String =
        NOISE.replace(title, "")
            .replace(Regex("""(?i)\s*-\s*(official|lyric|audio|video).*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    internal fun cleanArtist(artist: String): String =
        artist.split(",", "&", " x ", " X ", " feat.", " feat ", " ft.", " ft ", " with ")
            .first().trim()

    private fun norm(s: String): String =
        s.lowercase().replace(Regex("""[(\[].*?[)\]]"""), " ").replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    private fun sameSong(found: String, wanted: String): Boolean {
        val a = norm(found)
        val b = norm(wanted)
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    private fun sameArtist(found: String, wanted: String): Boolean {
        val a = norm(found)
        val b = norm(wanted)
        if (a.isEmpty() || b.isEmpty()) return true
        return a == b || a.contains(b) || b.contains(a)
    }

    // --- Saved results -----------------------------------------------------

    private class Cached(val none: Boolean, val lyrics: Lyrics?)

    private fun key(mediaId: String): String =
        MessageDigest.getInstance("SHA-1").digest(mediaId.toByteArray()).joinToString("") { "%02x".format(it) } + ".json"

    private fun readCache(file: File): Cached? = runCatching {
        if (!file.exists()) return null
        val o = JSONObject(file.readText())
        if (o.optBoolean("none")) {
            return if (System.currentTimeMillis() - o.optLong("at") < NONE_RETRY_MS) Cached(true, null) else null
        }
        val arr = o.getJSONArray("lines")
        val lines = (0 until arr.length()).map {
            val l = arr.getJSONObject(it)
            LyricLine(l.getLong("t"), l.getString("x"))
        }
        Cached(false, Lyrics(lines, o.getBoolean("synced"), o.getString("source")))
    }.getOrNull()

    private fun save(file: File, l: Lyrics) {
        runCatching {
            val arr = JSONArray()
            l.lines.forEach { arr.put(JSONObject().put("t", it.timeMs).put("x", it.text)) }
            file.writeText(JSONObject().put("synced", l.synced).put("source", l.source).put("lines", arr).toString())
            prune()
        }
    }

    private fun prune() {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }
}
