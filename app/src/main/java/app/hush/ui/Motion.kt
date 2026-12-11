package app.hush.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hush.Prefs
import kotlinx.coroutines.delay

/** Settings → Animations: 0 = off, 1 = reduced, 2 = full. */
object Motion {
    val on: Boolean get() = Prefs.animations > 0
    val full: Boolean get() = Prefs.animations >= 2
}

/** A tap that presses the thing in, then lets it spring back. */
fun Modifier.pressScale(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && Motion.on) 0.94f else 1f,
        if (Motion.full) spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium) else tween(120),
        label = "press"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

/**
 * Fades, slides up and grows into place the first time it appears (use [delayMs] to make a row of
 * these arrive one after another), then stays put.
 */
@Composable
fun Appear(
    delayMs: Int = 0,
    slide: Dp = 24.dp,
    scaleFrom: Float = 1f,
    content: @Composable () -> Unit
) {
    if (!Motion.on) {
        content()
        return
    }
    var shown by rememberSaveable { mutableStateOf(false) }
    val t by animateFloatAsState(
        if (shown) 1f else 0f,
        if (Motion.full) spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow)
        else tween(260, easing = FastOutSlowInEasing),
        label = "appear"
    )
    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs.toLong())
        shown = true
    }
    Box(
        Modifier.graphicsLayer {
            alpha = (t * 2.2f).coerceIn(0f, 1f)
            translationY = (1f - t) * slide.toPx()
            val s = scaleFrom + (1f - scaleFrom) * t
            scaleX = s
            scaleY = s
        }
    ) { content() }
}

/** A heart that pops when it turns from not liked to liked. */
@Composable
fun LikeHeart(liked: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked && !previous && Motion.on) {
            scale.animateTo(1.5f, tween(110))
            scale.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMedium))
        }
        previous = liked
    }
    Icon(
        if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        contentDescription = if (liked) "Unlike" else "Like",
        tint = tint,
        modifier = modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
    )
}

/** Play and pause icons that turn into each other. */
@Composable
fun PlayPauseIcon(playing: Boolean, tint: Color, size: Dp) {
    val t by animateFloatAsState(
        if (playing) 1f else 0f,
        if (Motion.on) tween<Float>(280, easing = FastOutSlowInEasing) else snap<Float>(),
        label = "playPause"
    )
    Box(Modifier.size(size)) {
        Icon(
            Icons.Filled.Pause, null, tint = tint,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = t
                val s = 0.5f + 0.5f * t
                scaleX = s; scaleY = s
                rotationZ = (1f - t) * -70f
            }
        )
        Icon(
            Icons.Filled.PlayArrow, null, tint = tint,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = 1f - t
                val s = 0.5f + 0.5f * (1f - t)
                scaleX = s; scaleY = s
                rotationZ = t * 70f
            }
        )
    }
}

/**
 * Feedback that happens on the song itself instead of a pop-up message: the cover pulses and a
 * small badge (a check, a heart) pops on it for a moment.
 */
class Flash {
    var icon by mutableStateOf<ImageVector?>(null)
        private set
    var last: ImageVector = Icons.Filled.Favorite
        private set

    fun show(icon: ImageVector) {
        last = icon
        this.icon = icon
    }

    fun clear() {
        icon = null
    }
}

@Composable
fun rememberFlash(): Flash = remember { Flash() }

/** The grow-and-settle pulse to put on the cover while a [Flash] is showing. */
@Composable
fun Flash.pulse(): Float {
    val v by animateFloatAsState(
        if (icon != null && Motion.on) 1.07f else 1f,
        spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium),
        label = "pulse"
    )
    return v
}

/** The round badge that pops in the middle of a cover. Place inside a Box on top of the cover. */
@Composable
fun FlashBadge(flash: Flash, size: Dp = 46.dp) {
    val icon = flash.icon
    LaunchedEffect(icon) {
        if (icon != null) {
            delay(950)
            flash.clear()
        }
    }
    AnimatedVisibility(
        visible = icon != null,
        enter = if (Motion.on) scaleIn(spring(0.4f, Spring.StiffnessMedium), initialScale = 0.2f) + fadeIn(tween(120)) else fadeIn(snap()),
        exit = if (Motion.on) scaleOut(tween(220), targetScale = 1.25f) + fadeOut(tween(220)) else fadeOut(snap())
    ) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(flash.last, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size * 0.55f))
        }
    }
}
