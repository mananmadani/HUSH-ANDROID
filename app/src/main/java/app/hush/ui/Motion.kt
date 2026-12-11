package app.hush.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** A tap that gently presses the thing in, then lets it spring back. */
fun Modifier.pressScale(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

/** Fades and slides its content up the first time it appears, then stays put. */
@Composable
fun Appear(delayMs: Int = 0, content: @Composable () -> Unit) {
    var shown by rememberSaveable { mutableStateOf(false) }
    val t by animateFloatAsState(
        if (shown) 1f else 0f,
        tween(420, delayMillis = delayMs, easing = FastOutSlowInEasing),
        label = "appear"
    )
    LaunchedEffect(Unit) { shown = true }
    Box(
        Modifier.graphicsLayer {
            alpha = t
            translationY = (1f - t) * 24.dp.toPx()
        }
    ) { content() }
}

/** A heart that pops when it turns from not liked to liked. */
@Composable
fun LikeHeart(liked: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked && !previous) {
            scale.animateTo(1.4f, tween(110))
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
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

/** A short message that slides up from the bottom, for things like "Added to queue". */
object Feedback {
    var message by mutableStateOf<String?>(null)
        private set
    private var tick by mutableStateOf(0)
    val version: Int get() = tick

    fun show(text: String) {
        message = text
        tick++
    }

    fun clear() {
        message = null
    }
}

@Composable
fun FeedbackHost(modifier: Modifier = Modifier) {
    val msg = Feedback.message
    var last by remember { mutableStateOf("") }
    LaunchedEffect(msg) { if (msg != null) last = msg }
    LaunchedEffect(Feedback.version) {
        if (Feedback.message != null) {
            delay(1800)
            Feedback.clear()
        }
    }
    val shape = RoundedCornerShape(22.dp)
    AnimatedVisibility(
        visible = msg != null,
        modifier = modifier,
        enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 }
    ) {
        Box(
            Modifier
                .clip(shape)
                .background(Dusk.Raised)
                .border(1.dp, Dusk.Line, shape)
                .padding(horizontal = 18.dp, vertical = 11.dp)
        ) {
            Text(msg ?: last, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Dusk.Text)
        }
    }
}
