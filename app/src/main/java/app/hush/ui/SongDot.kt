package app.hush.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hush.HushVm
import app.hush.data.SongEntity

/**
 * The tiny three-dot button on Home songs. [onCover] puts a dark, see-through circle behind it so it
 * can sit on top of cover art; without it the dots are drawn plain (for rows). The touch area is
 * bigger than the circle so it is easy to hit.
 */
@Composable
fun SongDot(
    song: SongEntity,
    vm: HushVm,
    liked: Boolean,
    onAddToPlaylist: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
    onCover: Boolean = true,
    circle: Dp = 26.dp,
    flash: Flash? = null,
    menu: androidx.compose.runtime.MutableState<Boolean>? = null
) {
    val context = LocalContext.current
    val openArtist = LocalOpenArtist.current
    val haptic = rememberHaptics()
    val ownOpen = remember { mutableStateOf(false) }
    var open by (menu ?: ownOpen)

    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable { haptic(Tap.Tick); open = true },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(circle)
                .clip(CircleShape)
                .background(if (onCover) Color(0x8C0A0A10) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "More",
                tint = if (onCover) Color.White else Dusk.Muted,
                modifier = Modifier.size(16.dp)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SongMenuItem("Play next", Icons.Filled.SkipNext, haptic = haptic, close = { open = false }) { vm.player.playNext(song); flash?.show(Icons.Filled.Check) }
            SongMenuItem("Add to queue", Icons.Filled.Add, haptic = haptic, close = { open = false }) { vm.player.addToQueue(song); flash?.show(Icons.Filled.Check) }
            SongMenuItem(
                if (liked) "Unlike" else "Like",
                if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                haptic = haptic,
                close = { open = false }
            ) {
                vm.setLiked(song, !liked)
                if (!liked) flash?.show(Icons.Filled.Favorite)
            }
            SongMenuItem("Add to playlist", Icons.AutoMirrored.Filled.PlaylistAdd, haptic = haptic, close = { open = false }) { onAddToPlaylist(song) }
            if (song.artist.isNotBlank()) SongMenuItem("Go to artist", Icons.Filled.Person, haptic = haptic, close = { open = false }) { openArtist(song.artist) }
            SongMenuItem("Share", Icons.Filled.Share, haptic = haptic, close = { open = false }) { shareSong(context, song.title, song.artist, song.url) }
            SongMenuItem("Don't play this", Icons.Filled.Block, tint = Color(0xFFFF8A9B), haptic = haptic, close = { open = false }) { hideSong(context, song) }
        }
    }
}

@Composable
private fun SongMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    haptic: (Tap) -> Unit,
    close: () -> Unit,
    tint: Color = Dusk.Text,
    run: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label, color = tint) },
        leadingIcon = {
            Icon(icon, null, tint = if (tint == Dusk.Text) Dusk.Muted else tint, modifier = Modifier.size(18.dp))
        },
        onClick = { haptic(Tap.Click); close(); run() }
    )
}
