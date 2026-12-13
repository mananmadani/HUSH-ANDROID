package app.hush.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hush.HushVm
import app.hush.Prefs
import app.hush.Moods
import app.hush.Region
import app.hush.data.SongEntity
import java.util.Calendar

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Late night"
        h < 12 -> "Good morning"
        h < 17 -> "Good afternoon"
        h < 22 -> "Good evening"
        else -> "Late night"
    }
}

@Composable
fun HomeScreen(
    vm: HushVm,
    onSettings: () -> Unit,
    onOpenLiked: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenDailyMix: () -> Unit
) {
    val haptic = rememberHaptics()
    val recent by vm.recent.collectAsState()
    val shelves = vm.shelves
    val nothing = shelves.isEmpty() && recent.isEmpty()
    val mood = vm.mood
    val trending = shelves.firstOrNull { it.title.contains("rending", ignoreCase = true) }
        ?: shelves.firstOrNull { !it.title.startsWith("Because") }
    val hero = trending?.songs?.firstOrNull()
    val others = shelves.filter { it !== trending }
    val playlists by vm.playlists.collectAsState()
    val liked by vm.liked.collectAsState()
    val thumbs by vm.playlistThumbs.collectAsState()
    val context = LocalContext.current
    val update = vm.updateAvailable
    var updateHidden by remember { mutableStateOf(false) }
    var pickFor by remember { mutableStateOf<SongEntity?>(null) }
    val likedUrls = remember(liked) { liked.map { it.url }.toSet() }
    val openArtist = LocalOpenArtist.current
    val openCollection = LocalOpenCollection.current
    val blocked by app.hush.net.Block.active.collectAsState()

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 190.dp)) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        // The big title shrinks and fades as the page scrolls up.
                        if (Motion.on) {
                            val shrink = if (listState.firstVisibleItemIndex == 0) {
                                (listState.firstVisibleItemScrollOffset / 260f).coerceIn(0f, 1f)
                            } else 1f
                            val k = 1f - 0.14f * shrink
                            scaleX = k
                            scaleY = k
                            alpha = 1f - 0.85f * shrink
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        }
                    }
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HushLogo(46.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(greeting(), fontSize = 13.sp, color = Dusk.Muted)
                    Text("Hush", style = MaterialTheme.typography.headlineMedium)
                }
                if (vm.homeLoading && !nothing) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Box(Modifier.width(12.dp))
                }
                RoundIconButton(Icons.Filled.Refresh, "Refresh", onClick = { vm.loadHome(true) })
                Box(Modifier.width(8.dp))
                RoundIconButton(Icons.Filled.Settings, "Settings", onSettings)
            }
        }

        if (update != null && !updateHidden && Prefs.dismissedTag() != update.tag) {
            item {
                UpdateBanner(
                    tag = update.tag,
                    onDownload = { openUrl(context, update.apkUrl ?: update.pageUrl) },
                    onDismiss = { Prefs.dismissTag(update.tag); updateHidden = true }
                )
            }
        }

        if (blocked) item { BlockBanner() }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { HushChip("All", mood == null) { vm.selectMood(null) } }
                items(Moods.ALL.size) { i ->
                    val m = Moods.ALL[i]
                    HushChip(m.name, mood == m) { vm.selectMood(m) }
                }
            }
        }

        if (mood != null) {
            item { SectionTitle("${mood.name} mix", Modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp)) }
            if (vm.moodLoading) {
                item {
                    Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                        LoadingSpinner(rows = 4)
                    }
                }
            } else {
                itemsIndexed(vm.moodSongs, key = { _, s -> s.url }) { i, song ->
                  Appear(delayMs = minOf(i, 8) * 45, slide = 14.dp) {
                    SongRow(
                        song,
                        onClick = { vm.player.playRelated(song) },
                        actions = buildList {
                            add("Play next" to { vm.player.playNext(song) })
                            add("Add to queue" to { vm.player.addToQueue(song) })
                            val isLiked = song.url in likedUrls
                            add((if (isLiked) "Unlike" else "Like") to {
                                vm.setLiked(song, !isLiked)
                            })
                            if (song.artist.isNotBlank()) add("Go to artist" to { openArtist(song.artist) })
                            add("Don't play this" to { hideSong(context, song) })
                        },
                        onAddToPlaylist = { pickFor = song }
                    )
                  }
                }
            }
        } else if (nothing && vm.homeLoading) {
            item {
                Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                    LoadingSpinner(rows = 4)
                }
            }
        } else if (nothing && vm.homeError != null) {
            item {
                Box(Modifier.fillMaxWidth().height(360.dp)) {
                    CenterMessage(vm.homeError ?: "") { Button(onClick = { vm.loadHome(true) }) { Text("Retry") } }
                }
            }
        } else {
            if (hero != null && trending != null) {
                item {
                    Box(Modifier.padding(top = 20.dp)) {
                        HeroCard(hero, vm, hero.url in likedUrls, { pickFor = it }) { vm.player.playRelated(hero) }
                    }
                }
            }
            if (vm.dailyMix.isNotEmpty()) {
                item {
                    Box(Modifier.padding(top = 16.dp)) {
                        DailyMixCard(
                            count = vm.dailyMix.size,
                            onOpen = { haptic(Tap.Tick); onOpenDailyMix() },
                            onPlay = { haptic(Tap.Heavy); vm.player.play(vm.dailyMix, 0, whole = true) }
                        )
                    }
                }
            }
            if (liked.isNotEmpty() || playlists.isNotEmpty()) {
                item {
                    SectionTitle("Your playlists", Modifier.padding(start = 20.dp, top = 24.dp, bottom = 10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Column(Modifier.width(132.dp).clickable(onClick = onOpenLiked)) {
                                Box(
                                    Modifier
                                        .size(132.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Brush.linearGradient(listOf(Dusk.Violet, Dusk.Pink))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(38.dp))
                                }
                                Text("Liked songs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                                Text("${liked.size} songs", fontSize = 12.sp, color = Dusk.Muted)
                            }
                        }
                        items(playlists.size) { i ->
                            val p = playlists[i]
                            Column(Modifier.width(132.dp).clickable { onOpenPlaylist(p.id) }) {
                                Collage(thumbs[p.id].orEmpty(), p.name, Modifier.size(132.dp))
                                Text(
                                    p.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                                Text("${p.cnt} songs", fontSize = 12.sp, color = Dusk.Muted)
                            }
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item { ShelfRow("Recently played", recent, vm, likedUrls) { pickFor = it } }
            }
            if (trending != null) {
                item { SectionTitle(trending.title, Modifier.padding(start = 20.dp, top = 24.dp, bottom = 6.dp)) }
                itemsIndexed(trending.songs.take(5), key = { _, s -> "rank" + s.url }) { i, song ->
                    RankedRow(i + 1, song, vm, song.url in likedUrls, { pickFor = it }) { vm.player.playRelated(song) }
                }
            }
            // These rows trade places each time Home refreshes. The two suggestion rows never take the first two spots.
            val rows = buildList {
                others.forEach { add(HomeRow("shelf:" + it.title, false, it)) }
                if (vm.suggestedArtists.isNotEmpty()) add(HomeRow("suggested-artists", true, null))
                if (vm.suggestedPlaylists.isNotEmpty()) add(HomeRow("suggested-playlists", true, null))
            }
            orderRows(rows, vm.homeSeed).forEach { row ->
                item(key = "row:" + row.key) {
                    when {
                        row.shelf != null -> ShelfRow(row.shelf.title, row.shelf.songs, vm, likedUrls) { pickFor = it }
                        row.key == "suggested-artists" -> SuggestedArtistsRow(vm, haptic, openArtist)
                        else -> SuggestedPlaylistsRow(vm, haptic, openCollection)
                    }
                }
            }
        }
        // The spinner already carries the credit line, so the footer is only for loaded pages.
        val spinnerShowing = if (mood != null) vm.moodLoading else (nothing && vm.homeLoading)
        if (!spinnerShowing) item {
            Text(
                "Developed by Manan Madani",
                fontSize = 12.sp,
                color = Dusk.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 32.dp)
            )
        }
    }

    pickFor?.let { song ->
        PlaylistPickerDialog(
            playlists = playlists,
            onPick = { vm.addToPlaylist(it, song); pickFor = null },
            onCreate = { n -> vm.createPlaylist(n, song); pickFor = null },
            onDismiss = { pickFor = null }
        )
    }
}

@Composable
private fun HeroCard(song: SongEntity, vm: HushVm, liked: Boolean, onPick: (SongEntity) -> Unit, onPlay: () -> Unit) {
    val accent = Prefs.accentDark
    val flash = rememberFlash()
    val pulse = flash.pulse()
    Box(
        Modifier
            .graphicsLayer { scaleX = pulse; scaleY = pulse }
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(28.dp))
            .pressScale(onClick = onPlay)
    ) {
        Art(song.thumb, Dp.Unspecified, Modifier.fillMaxSize(), radius = 0.dp, seed = song.title)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEB0B0B10))))
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 18.dp, end = 84.dp)
        ) {
            Text(
                "FEATURED · ${Region.countryName.uppercase()}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                letterSpacing = 1.sp
            )
            Text(
                song.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(song.artist, fontSize = 13.sp, color = Color(0xFFD2CEDF), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .size(52.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PlayArrow, "Play", tint = Color(0xFF1B1240), modifier = Modifier.size(28.dp))
        }
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { FlashBadge(flash, 56.dp) }
        SongDot(song, vm, liked, onPick, Modifier.align(Alignment.TopEnd).padding(8.dp), flash = flash)
    }
}

@Composable
private fun RankedRow(rank: Int, song: SongEntity, vm: HushVm, liked: Boolean, onPick: (SongEntity) -> Unit, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$rank",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = if (rank == 1) MaterialTheme.colorScheme.primary else Dusk.Muted,
            modifier = Modifier.width(34.dp)
        )
        val flash = rememberFlash()
        val pulse = flash.pulse()
        Box(Modifier.graphicsLayer { scaleX = pulse; scaleY = pulse }, contentAlignment = Alignment.Center) {
            Art(song.thumb, 48.dp, radius = 12.dp, seed = song.title)
            FlashBadge(flash, 28.dp)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Dusk.Muted)
        }
        SongDot(song, vm, liked, onPick, onCover = false, circle = 24.dp, flash = flash)
    }
}

@Composable
private fun ShelfRow(title: String, songs: List<SongEntity>, vm: HushVm, likedUrls: Set<String>, onPick: (SongEntity) -> Unit) {
    Column {
    SectionTitle(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp))
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(songs, key = { _, s -> s.url }) { i, song ->
            Appear(delayMs = minOf(i, 6) * 70, slide = 30.dp, scaleFrom = 0.86f) {
                val flash = rememberFlash()
                val pulse = flash.pulse()
                val haptic = rememberHaptics()
                // Press and hold a cover: it lifts and the same menu as the dot opens.
                val menuOpen = remember { mutableStateOf(false) }
                val lift by androidx.compose.animation.core.animateFloatAsState(
                    if (menuOpen.value && Motion.on) 1.06f else 1f,
                    androidx.compose.animation.core.spring(0.5f, androidx.compose.animation.core.Spring.StiffnessMedium),
                    label = "lift"
                )
                Column(
                    Modifier
                        .width(148.dp)
                        .pressScale(onLongClick = { haptic(Tap.Heavy); menuOpen.value = true }) { vm.player.playRelated(song) }
                ) {
                    Box(Modifier.graphicsLayer { scaleX = pulse * lift; scaleY = pulse * lift }) {
                        Art(song.thumb, 148.dp, radius = 20.dp, seed = song.title)
                        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { FlashBadge(flash) }
                        SongDot(
                            song, vm, song.url in likedUrls, onPick,
                            Modifier.align(Alignment.BottomEnd).padding(2.dp),
                            flash = flash,
                            menu = menuOpen
                        )
                    }
                    Text(
                        song.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Dusk.Muted)
                }
            }
        }
    }
    }
}

@Composable
private fun DailyMixCard(count: Int, onOpen: () -> Unit, onPlay: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3B2A6B), Color(0xFFE26A8D))))
            .clickable(onClickLabel = "Open Daily Mix", onClick = onOpen)
            .padding(start = 22.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Daily Mix", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "$count songs · made on your phone",
                fontSize = 12.sp,
                color = Color(0xE6FFFFFF)
            )
        }
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0x33FFFFFF))
                .clickable(onClickLabel = "Play Daily Mix", onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PlayArrow, "Play Daily Mix", tint = Color.White)
        }
    }
}

@Composable
private fun UpdateBanner(tag: String, onDownload: () -> Unit, onDismiss: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(accent.copy(alpha = 0.16f))
            .padding(start = 18.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Update available", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Hush $tag is ready", fontSize = 12.sp, color = Dusk.Muted)
        }
        TextButton(onClick = onDownload) { Text("Download") }
        TextButton(onClick = onDismiss) { Text("Later", color = Dusk.Muted) }
    }
}

private class HomeRow(val key: String, val isSuggestion: Boolean, val shelf: app.hush.Shelf?)

/** Shuffles the movable rows with [seed]; the first two spots always go to ordinary shelves. */
private fun orderRows(rows: List<HomeRow>, seed: Long): List<HomeRow> {
    val sorted = rows.sortedBy { kotlin.random.Random(seed xor it.key.hashCode().toLong()).nextLong() }
    val firstTwo = sorted.filter { !it.isSuggestion }.take(2)
    return firstTwo + sorted.filter { it !in firstTwo }
}

@Composable
private fun SuggestedArtistsRow(vm: HushVm, haptic: (Tap) -> Unit, openArtist: (String) -> Unit) {
    Appear(80) {
        Column {
            SectionTitle("Suggested artists", Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(vm.suggestedArtists.size) { i ->
                    val a = vm.suggestedArtists[i]
                    Column(
                        Modifier.width(88.dp).pressScale { haptic(Tap.Tick); openArtist(a.name) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Art(a.thumb, 88.dp, radius = 44.dp, seed = a.name)
                        Text(
                            a.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Text("Artist", fontSize = 11.sp, color = Dusk.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedPlaylistsRow(vm: HushVm, haptic: (Tap) -> Unit, openCollection: (app.hush.net.CollectionItem) -> Unit) {
    Appear(120) {
        Column {
            SectionTitle("Suggested playlists", Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(vm.suggestedPlaylists.size) { i ->
                    val c = vm.suggestedPlaylists[i]
                    Column(Modifier.width(140.dp).pressScale { haptic(Tap.Tick); openCollection(c) }) {
                        Art(c.thumb, 140.dp, radius = 22.dp, seed = c.title)
                        Text(
                            c.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Text(
                            c.subtitle.ifBlank { "Playlist" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            color = Dusk.Muted
                        )
                    }
                }
            }
        }
    }
}
