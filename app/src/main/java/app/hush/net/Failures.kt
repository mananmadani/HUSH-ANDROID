package app.hush.net

import androidx.media3.common.PlaybackException
import app.hush.data.SongEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class FailKind { BLOCKED, STALE_LINK, UNAVAILABLE, OFFLINE, OTHER }

/** Why a song did not play, in words a person can act on. [details] is for "Copy details". */
data class PlayFailure(val kind: FailKind, val message: String, val details: String)

object Failures {

    fun classify(e: Throwable): PlayFailure {
        val code = e as? PlaybackException
        val chain = buildString {
            var t: Throwable? = e
            var n = 0
            while (t != null && n < 6) {
                append(t.javaClass.simpleName).append(": ").append(t.message.orEmpty()).append(" | ")
                t = t.cause
                n++
            }
        }
        val text = chain.lowercase()
        val errorCode = code?.errorCode ?: 0

        fun has(vararg words: String) = words.any { text.contains(it) }

        val kind = when {
            has(
                "not a bot", "sign in to confirm", "signinconfirm", "recaptcha",
                "too many requests", "unusual traffic", "response code: 429", "http 429"
            ) -> FailKind.BLOCKED

            has(
                "contentnotavailable", "privatecontent", "agerestricted", "age-restricted",
                "geographicrestriction", "paidcontent", "premiumcontent", "accountterminated",
                "no audio stream", "video unavailable", "has been removed", "is private"
            ) -> FailKind.UNAVAILABLE

            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                has("unknownhostexception", "unable to resolve host", "network is unreachable") -> FailKind.OFFLINE

            errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                has("response code: 403", "response code: 410") -> FailKind.STALE_LINK

            else -> FailKind.OTHER
        }

        val message = when (kind) {
            FailKind.BLOCKED -> "YouTube is temporarily blocking this connection. Nothing is wrong with Hush or your phone."
            FailKind.STALE_LINK -> "Couldn't load this song. Trying again didn't help."
            FailKind.UNAVAILABLE -> "This song isn't available (removed or restricted)."
            FailKind.OFFLINE -> "No internet connection. Check it and try again."
            FailKind.OTHER -> "Something went wrong playing this song."
        }
        val details = "kind=$kind code=${code?.errorCodeName ?: "none"} | ${chain.take(500)}"
        return PlayFailure(kind, message, details)
    }

    /** True if [e] looks like YouTube's bot check. Used by Home to back off. */
    fun isBlock(e: Throwable): Boolean = classify(e).kind == FailKind.BLOCKED
}

/** Set when YouTube blocks this connection. Home stops its background requests for a while. */
object Block {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    @Volatile private var pausedUntil = 0L
    private const val PAUSE_MS = 15L * 60 * 1000
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)

    fun flag() {
        pausedUntil = System.currentTimeMillis() + PAUSE_MS
        _active.value = true
        // Lifts by itself once the pause is over, unless a later block pushed it further out.
        scope.launch {
            delay(PAUSE_MS + 1000)
            if (System.currentTimeMillis() >= pausedUntil) _active.value = false
        }
    }

    fun clear() {
        pausedUntil = 0L
        _active.value = false
    }

    fun homePaused(): Boolean = System.currentTimeMillis() < pausedUntil
}

/** Home asks YouTube a few things at a time, with a short gap, instead of everything at once. */
object NetGate {
    private val permits = Semaphore(3)

    suspend fun <T> run(block: suspend () -> T): T = permits.withPermit {
        delay(150)
        block()
    }
}

/** Songs for each Home row are kept on the phone for a while, so opening Home again costs no requests. */
object HomeCache {
    const val WINDOW_MS = 6L * 60 * 60 * 1000
    private const val KEEP_MS = 2L * 24 * 60 * 60 * 1000

    private var sp: android.content.SharedPreferences? = null

    fun init(context: android.content.Context) {
        val p = context.getSharedPreferences("hush_home_cache", android.content.Context.MODE_PRIVATE)
        sp = p
        val now = System.currentTimeMillis()
        val old = p.all.keys.filter { key ->
            val at = runCatching { org.json.JSONObject(p.getString(key, "") ?: "").optLong("t") }.getOrDefault(0L)
            now - at > KEEP_MS
        }
        if (old.isNotEmpty()) p.edit().apply { old.forEach { remove(it) } }.apply()
    }

    /** The saved songs for [title]. [allowStale] also returns rows older than the window (used while blocked). */
    fun get(title: String, allowStale: Boolean = false): List<SongEntity>? {
        val p = sp ?: return null
        val raw = p.getString(title, null) ?: return null
        return runCatching {
            val o = org.json.JSONObject(raw)
            if (!allowStale && System.currentTimeMillis() - o.getLong("t") > WINDOW_MS) return null
            val a = o.getJSONArray("l")
            (0 until a.length()).map {
                val s = a.getJSONObject(it)
                SongEntity(s.getString("u"), s.getString("t"), s.getString("a"), s.optString("i").ifBlank { null }, s.optLong("d"))
            }.ifEmpty { null }
        }.getOrNull()
    }

    fun put(title: String, songs: List<SongEntity>) {
        val p = sp ?: return
        if (songs.isEmpty()) return
        val a = org.json.JSONArray()
        songs.forEach {
            a.put(
                org.json.JSONObject().put("u", it.url).put("t", it.title).put("a", it.artist)
                    .put("i", it.thumb ?: "").put("d", it.durationSec)
            )
        }
        p.edit().putString(title, org.json.JSONObject().put("t", System.currentTimeMillis()).put("l", a).toString()).apply()
    }

    fun clear() {
        sp?.edit()?.clear()?.apply()
    }

    /** Stays the same inside one window, so picks like "Because you liked ..." do not change on every open. */
    fun windowSeed(): Long = System.currentTimeMillis() / WINDOW_MS
}
