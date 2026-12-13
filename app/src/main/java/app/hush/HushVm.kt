package app.hush

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.hush.data.SongEntity
import app.hush.net.ArtistItem
import app.hush.net.CollectionItem
import app.hush.net.Block
import app.hush.net.Failures
import app.hush.net.HomeCache
import app.hush.net.NetGate
import app.hush.net.Spotify
import app.hush.net.Updater
import app.hush.net.YtMusic
import app.hush.data.BackupCrypto
import java.io.IOException
import java.security.GeneralSecurityException
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SearchKind(val label: String) {
    Songs("Songs"), Artists("Artists"), Albums("Albums"), Playlists("Playlists")
}

data class Shelf(val title: String, val songs: List<SongEntity>)

/** One Home row and how to fetch it. */
private class ShelfSource(val title: String, val online: Boolean = false, val load: suspend () -> List<SongEntity>)

class HushVm(app: Application) : AndroidViewModel(app) {

    private val hush = app as HushApp
    val repo = hush.repo
    val player = hush.player
    val dj = hush.dj

    // Library and history (local only)
    val liked = repo.liked()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val playlists = repo.playlists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recent = repo.recent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Up to four cover images per playlist, for the collage in Library. */
    val playlistThumbs = repo.playlistThumbs()
        .map { rows ->
            rows.groupBy { it.playlistId }
                .mapValues { (_, list) -> list.mapNotNull { it.thumb }.distinct().take(4) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Home
    var shelves by mutableStateOf<List<Shelf>>(emptyList()); private set
    var homeLoading by mutableStateOf(false); private set
    var homeError by mutableStateOf<String?>(null); private set
    private var homeJob: Job? = null

    // Home mood chips
    var mood by mutableStateOf<Mood?>(null); private set
    var moodSongs by mutableStateOf<List<SongEntity>>(emptyList()); private set
    var moodLoading by mutableStateOf(false); private set
    private var moodJob: Job? = null

    // Daily Mix (built on the phone from your likes and plays)
    var dailyMix by mutableStateOf<List<SongEntity>>(emptyList()); private set
    var suggestedArtists by mutableStateOf<List<ArtistItem>>(emptyList()); private set
    var suggestedPlaylists by mutableStateOf<List<CollectionItem>>(emptyList()); private set
    private var homeSuggestJob: Job? = null
    private var mixJob: Job? = null

    // App updates
    var updateAvailable by mutableStateOf<Updater.Release?>(null); private set
    var checkingUpdate by mutableStateOf(false); private set

    // Search
    var query by mutableStateOf("")
        private set
    var results by mutableStateOf<List<SongEntity>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchError by mutableStateOf<String?>(null); private set
    var searched by mutableStateOf(false); private set
    var searchKind by mutableStateOf(SearchKind.Songs); private set
    var artistResults by mutableStateOf<List<ArtistItem>>(emptyList()); private set
    var collectionResults by mutableStateOf<List<CollectionItem>>(emptyList()); private set
    var suggestions by mutableStateOf<List<String>>(emptyList()); private set
    var recentSearches by mutableStateOf(Prefs.loadRecentSearches()); private set
    private var suggestJob: Job? = null

    // These must be declared before init: init calls loadHome(), which uses them.
    /** Changes on every Home load, so the order of the movable rows is reshuffled but stays put while you scroll. */
    var homeSeed by mutableStateOf(System.nanoTime()); private set
    private var lastForced = 0L

    init {
        loadHome()
        if (Prefs.autoUpdate && System.currentTimeMillis() - Prefs.lastCheckAt() > 30L * 60 * 1000) {
            checkForUpdate(manual = false)
        }
    }

    // --- Updates -------------------------------------------------------------------------

    private fun currentVersion(): String = runCatching {
        val app = getApplication<Application>()
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private var lastOpenCheck = 0L

    /** Called whenever the app comes to the front. */
    fun checkUpdateOnOpen() {
        val now = System.currentTimeMillis()
        if (!Prefs.autoUpdate || now - lastOpenCheck < 10L * 60 * 1000) return
        lastOpenCheck = now
        checkForUpdate(manual = false)
    }

    /** Ask GitHub for the newest release. [done] is only called for a manual check. */
    fun checkForUpdate(manual: Boolean, done: (String) -> Unit = {}) {
        if (checkingUpdate) return
        viewModelScope.launch {
            checkingUpdate = true
            val message = try {
                val release = Updater.latest()
                Prefs.markChecked()
                val current = currentVersion()
                if (Updater.isNewer(release.tag, current)) {
                    updateAvailable = release
                    "Update available: ${release.tag}"
                } else {
                    updateAvailable = null
                    "You're up to date (v$current)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Couldn't check for updates"
            }
            checkingUpdate = false
            if (manual) done(message)
        }
    }

    // --- Daily Mix -----------------------------------------------------------------------

    /**
     * A mix that stays the same for the whole day: a few songs you love, plus new songs related to
     * a handful of them. Only the related-songs lookups touch the network.
     */
    private fun buildDailyMix(liked: List<SongEntity>, recent: List<SongEntity>) {
        mixJob?.cancel()
        val loved = Affinity.topSongs(30)
        val pool = Taste.filterBlocked((loved + liked + recent).distinctBy { it.url })
        if (pool.isEmpty()) {
            dailyMix = emptyList()
            return
        }
        mixJob = viewModelScope.launch {
            val rnd = kotlin.random.Random(System.currentTimeMillis() / 86_400_000L)
            val lovedSeeds = Taste.filterBlocked(loved).shuffled(rnd).take(3)
            val seeds = (lovedSeeds + pool.filter { !Taste.isSkippedOften(it.artist) }.ifEmpty { pool }.shuffled(rnd))
                .distinctBy { it.url }.take(4)
            val related = coroutineScope {
                seeds.map { s ->
                    async { runCatching { YtMusic.related(s.url) }.getOrDefault(emptyList()) }
                }.awaitAll()
            }
            val knownUrls = pool.map { it.url }.toSet()
            val fresh = Taste.filterSuggestions(related.flatten()).filter { it.url !in knownUrls }.distinctBy { it.url }
            val familiar = pool.shuffled(rnd).take(8)
            val mix = (fresh.shuffled(rnd).take(22) + familiar).distinctBy { it.url }.shuffled(rnd)
            ensureActive()
            dailyMix = mix
        }
    }

    // --- Home ----------------------------------------------------------------------------

    /**
     * Builds Home: up to two "Because you liked ..." rows from your liked songs (on-device),
     * then rows for your region. Rows appear as soon as each one arrives.
     */
    /**
     * [force] is the Refresh button: it throws away the saved rows and asks YouTube again. It is held
     * back if it was used less than 30 seconds ago, so tapping it repeatedly cannot flood YouTube.
     */
    fun loadHome(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val fresh = force && now - lastForced > 30_000L
        if (fresh) {
            lastForced = now
            HomeCache.clear()
            Block.clear()
        }
        homeSeed = System.nanoTime()
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            homeLoading = true
            homeError = null
            shelves = emptyList()
            // A refresh also refreshes the open mood mix.
            mood?.let { selectMood(it) }

            val likedSongs = runCatching { repo.liked().first() }.getOrDefault(emptyList())
            val likedUrls = likedSongs.map { it.url }.toSet()
            // One pick, chosen the same way all through a 6 hour window so the saved row can be reused.
            val picks = Taste.filterBlocked(likedSongs).filter { !Taste.isSkippedOften(it.artist) }
                .sortedBy { it.url }
                .shuffled(kotlin.random.Random(if (fresh) now else HomeCache.windowSeed()))
                .take(1)
            val recentSongs = runCatching { repo.recent().first() }.getOrDefault(emptyList())
            buildDailyMix(likedSongs, recentSongs)

            val topSongs = Taste.filterBlocked(Affinity.topSongs(6))
            val bucket = Affinity.bucketNow()
            val dayPicks = Taste.filterBlocked(Affinity.forTimeOfDay(bucket, 15))
            val rediscover = Taste.filterBlocked(Affinity.rediscover(20))
            val knownUrls = (likedUrls + topSongs.map { it.url }).toSet()

            val sources = buildList {
                if (topSongs.size >= 3) {
                    add(
                        ShelfSource("Made for you", online = true) {
                            val seeds = topSongs.take(3)
                            val lists = coroutineScope {
                                seeds.map { seed ->
                                    async { runCatching { NetGate.run { YtMusic.related(seed.url) } }.getOrDefault(emptyList()) }
                                }.awaitAll()
                            }
                            // Songs by artists you listen to most come first.
                            Taste.filterSuggestions(lists.flatten())
                                .filter { it.url !in knownUrls }
                                .distinctBy { it.url }
                                .sortedByDescending { Affinity.artistScore(it.artist) }
                                .take(25)
                        }
                    )
                }
                if (rediscover.size >= 4) {
                    add(ShelfSource("Rediscover") { rediscover })
                }
                if (dayPicks.size >= 3) {
                    add(ShelfSource(Affinity.bucketTitle(bucket)) { dayPicks })
                }
                picks.forEach { song ->
                    add(
                        ShelfSource("Because you liked ${song.title}", online = true) {
                            Taste.filterSuggestions(NetGate.run { YtMusic.related(song.url) }).filter { it.url !in likedUrls }
                        }
                    )
                }
                Shelves.forRegion(Region.countryCode, Region.countryName).forEach { spec ->
                    val trendingRow = spec.title.startsWith("Trending")
                    add(ShelfSource(spec.title, online = true) {
                        val found = Taste.filterBlocked(NetGate.run { YtMusic.search(Variety.query(spec.query)) })
                        if (trendingRow) found else found.shuffled()
                    })
                }
            }

            val slots = arrayOfNulls<Shelf>(sources.size)
            coroutineScope {
                sources.forEachIndexed { index, source ->
                    launch {
                        val songs = loadShelf(source)
                        ensureActive() // a newer refresh may have replaced this one
                        if (songs.isNotEmpty()) {
                            slots[index] = Shelf(source.title, songs)
                            shelves = slots.filterNotNull()
                        }
                    }
                }
            }

            homeLoading = false
            loadSuggestions()
            if (shelves.isEmpty()) {
                homeError = if (Block.homePaused()) {
                    "YouTube is temporarily blocking this connection. Wait a little, switch between Wi-Fi and mobile data, then try again."
                } else {
                    "Couldn't load music. Check your connection and try again."
                }
            }
        }
    }

    /** Rows built on the phone are free. The ones that need YouTube are saved for 6 hours, and not asked for while blocked. */
    private suspend fun loadShelf(source: ShelfSource): List<SongEntity> {
        if (!source.online) return runCatching { source.load() }.getOrDefault(emptyList())
        HomeCache.get(source.title)?.let { return it }
        if (Block.homePaused()) return HomeCache.get(source.title, allowStale = true).orEmpty()
        return try {
            val songs = source.load()
            HomeCache.put(source.title, songs)
            songs
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (Failures.isBlock(e)) Block.flag()
            HomeCache.get(source.title, allowStale = true).orEmpty()
        }
    }

    /** Suggested artists and playlists for Home: today's saved ones if there are any, otherwise worked out now. */
    private fun loadSuggestions() {
        homeSuggestJob?.cancel()
        Suggestions.cached()?.let {
            suggestedArtists = it.artists
            suggestedPlaylists = it.playlists
            return
        }
        homeSuggestJob = viewModelScope.launch {
            // Artists seen in the rows already on screen, most common first. No extra requests needed.
            val fallback = shelves.flatMap { it.songs }.map { it.artist.trim() }.filter { it.isNotBlank() }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(12)
            val result = runCatching { Suggestions.build(fallback) }.getOrNull() ?: return@launch
            ensureActive()
            suggestedArtists = result.artists
            suggestedPlaylists = result.playlists
        }
    }

    /** Pick a mood chip on Home (null = All). */
    fun selectMood(selected: Mood?) {
        moodJob?.cancel()
        mood = selected
        moodSongs = emptyList()
        if (selected == null) {
            moodLoading = false
            return
        }
        moodJob = viewModelScope.launch {
            moodLoading = true
            moodSongs = Taste.filterBlocked(
                runCatching { YtMusic.search(Variety.query(selected.query)) }.getOrDefault(emptyList())
            ).shuffled()
            ensureActive()
            moodLoading = false
        }
    }

    // --- Search --------------------------------------------------------------------------

    /** Called on every keystroke in the search field. */
    fun onQueryChange(text: String) {
        query = text
        suggestJob?.cancel()
        if (text.isBlank() || text.length < 2 || !Prefs.suggestionsEnabled) {
            suggestions = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(250) // wait for a pause in typing
            suggestions = runCatching { YtMusic.suggestions(text.trim()) }.getOrDefault(emptyList())
        }
    }

    fun search(remember: Boolean = true) {
        val q = query.trim()
        if (q.isEmpty()) return
        suggestJob?.cancel()
        suggestions = emptyList()
        if (remember) rememberSearch(q)
        viewModelScope.launch {
            searching = true
            searchError = null
            try {
                when (searchKind) {
                    SearchKind.Songs -> results = YtMusic.search(q)
                    SearchKind.Artists -> artistResults = YtMusic.searchArtists(q)
                    SearchKind.Albums -> collectionResults = YtMusic.searchCollections(q, albums = true)
                    SearchKind.Playlists -> collectionResults = YtMusic.searchCollections(q, albums = false)
                }
                searched = true
            } catch (e: Exception) {
                searchError = "Search failed. Check your connection and try again."
            } finally {
                searching = false
            }
        }
    }

    /** Switch between Songs / Artists / Albums / Playlists; re-runs the search if there is one. */
    fun selectKind(kind: SearchKind) {
        if (kind == searchKind) return
        searchKind = kind
        searched = false
        searchError = null
        if (query.isNotBlank()) search(remember = false)
    }

    /** Search for [text] (a tapped suggestion or recent search). */
    fun searchFor(text: String) {
        query = text
        search()
    }

    /** Search for a mood tile; not added to recent searches. */
    fun searchMood(m: Mood) {
        query = m.query
        searchKind = SearchKind.Songs
        search(remember = false)
    }

    fun clearQuery() {
        suggestJob?.cancel()
        query = ""
        suggestions = emptyList()
        searched = false
        results = emptyList()
        artistResults = emptyList()
        collectionResults = emptyList()
        searchError = null
    }

    private fun rememberSearch(q: String) {
        recentSearches = (listOf(q) + recentSearches.filterNot { it.equals(q, ignoreCase = true) })
            .take(8)
        Prefs.saveRecentSearches(recentSearches)
    }

    fun removeRecentSearch(text: String) {
        recentSearches = recentSearches.filterNot { it == text }
        Prefs.saveRecentSearches(recentSearches)
    }

    fun clearRecentSearches() {
        recentSearches = emptyList()
        Prefs.saveRecentSearches(recentSearches)
    }

    // --- Library -------------------------------------------------------------------------

    fun setLiked(song: SongEntity, like: Boolean) {
        viewModelScope.launch { repo.setLiked(song, like) }
    }

    fun createPlaylist(name: String, thenAdd: SongEntity? = null) {
        viewModelScope.launch {
            val id = repo.createPlaylist(name)
            if (thenAdd != null) repo.addToPlaylist(id, thenAdd)
        }
    }

    fun addToPlaylist(playlistId: Long, song: SongEntity) {
        viewModelScope.launch { repo.addToPlaylist(playlistId, song) }
    }

    fun removeFromPlaylist(playlistId: Long, song: SongEntity) {
        viewModelScope.launch { repo.removeFromPlaylist(playlistId, song.url) }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch { repo.deletePlaylist(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { repo.clearHistory() }
    }

    // --- Import and save -----------------------------------------------------------------

    /** Progress text while an import runs, null when idle. */
    var importStatus by mutableStateOf<String?>(null); private set

    /** Import a YouTube, YouTube Music or (public) Spotify playlist link as a local playlist. */
    fun importPlaylist(link: String, done: (String) -> Unit) {
        if (importStatus != null) return
        viewModelScope.launch {
            importStatus = "Reading the link..."
            val message = try {
                withContext(Dispatchers.IO) { runImport(link.trim()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message?.takeIf { it.isNotBlank() } ?: "Couldn't import that link"
            }
            importStatus = null
            done(message)
        }
    }

    private suspend fun runImport(link: String): String {
        val lower = link.lowercase()
        val name: String
        val songs: List<SongEntity>
        if ("spotify" in lower) {
            val sp = Spotify.read(link)
            name = sp.name
            val found = ArrayList<SongEntity>()
            var checked = 0
            for (chunk in sp.tracks.chunked(5)) {
                val part = coroutineScope {
                    chunk.map { t ->
                        async { runCatching { YtMusic.search("${t.title} ${t.artist}").firstOrNull() }.getOrNull() }
                    }.awaitAll()
                }
                found.addAll(part.filterNotNull())
                checked += chunk.size
                importStatus = "Matching songs $checked/${sp.tracks.size}"
            }
            songs = found
        } else if ("youtu" in lower) {
            importStatus = "Loading playlist..."
            val list = try {
                YtMusic.collection(link)
            } catch (e: Exception) {
                throw IOException("Couldn't read that playlist. Use a public playlist link.")
            }
            name = list.title
            songs = list.songs
        } else {
            throw IOException("Paste a YouTube, YouTube Music or Spotify playlist link")
        }
        if (songs.isEmpty()) throw IOException("No songs could be imported from that link")
        repo.createPlaylistWithSongs(name, songs)
        return "Imported \"$name\" (${songs.size} songs)"
    }

    /** Save an online album or playlist as a local playlist. */
    fun saveCollection(title: String, songs: List<SongEntity>, done: (String) -> Unit) {
        viewModelScope.launch {
            repo.createPlaylistWithSongs(title, songs)
            done("Saved \"$title\" to your playlists")
        }
    }

    // --- Backup and restore --------------------------------------------------------------

    /** Saves everything (library, taste, stats, settings) to [uri], locked with [password]. */
    fun exportBackup(uri: Uri, password: String, done: (String) -> Unit) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val root = JSONObject(repo.exportBackup())
                    root.put("stores", BackupExtras.dump(app))
                    val locked = BackupCrypto.encrypt(root.toString().toByteArray(Charsets.UTF_8), password.toCharArray())
                    app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(locked) }
                    "Backup saved and locked with your password"
                }.getOrElse { "Couldn't save the backup" }
            }
            done(message)
        }
    }

    /**
     * Restores a backup. For a locked file, [password] is needed: with none, [NEEDS_PASSWORD] comes back
     * so the screen can ask. Older backups (plain files from before v1.0.16) still restore.
     */
    fun importBackup(uri: Uri, password: String?, done: (String) -> Unit) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val bytes = try {
                    app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                } catch (e: Exception) {
                    return@withContext "Couldn't open that file"
                }
                val json = if (BackupCrypto.isEncrypted(bytes)) {
                    if (password == null) return@withContext NEEDS_PASSWORD
                    try {
                        BackupCrypto.decrypt(bytes, password.toCharArray()).toString(Charsets.UTF_8)
                    } catch (e: GeneralSecurityException) {
                        return@withContext WRONG_PASSWORD
                    }
                } else {
                    bytes.toString(Charsets.UTF_8)
                }
                try {
                    val summary = repo.importBackup(json)
                    val stores = JSONObject(json).optJSONObject("stores")
                    val extras = withContext(Dispatchers.Main) { BackupExtras.restore(app, stores) }
                    if (extras) "$summary, plus your taste, stats and settings" else summary
                } catch (e: Exception) {
                    "That file isn't a Hush backup"
                }
            }
            done(message)
        }
    }

    companion object {
        const val NEEDS_PASSWORD = "needs-password"
        const val WRONG_PASSWORD = "Wrong password, or the backup is damaged"
    }
}
