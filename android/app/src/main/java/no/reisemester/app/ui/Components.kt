package no.reisemester.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import kotlinx.coroutines.delay
import java.io.File
import kotlin.random.Random

/** Chunky enamel-sign card: white surface with a navy outline (.signCard()). */
@Composable
fun Modifier.signCard(fill: Color = Theme.surface, radius: Dp = Theme.radius): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape).background(fill, shape).border(2.dp, Theme.outline, shape)
}

/** Big rounded button (SignButtonStyle). */
@Composable
fun SignButton(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = Theme.alpineDeep,
    foreground: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(Theme.radius)
    Box(
        modifier
            .fillMaxWidth()
            .scale(if (pressed) 0.97f else 1f)
            .clip(shape)
            .background(if (enabled) tint else tint.copy(alpha = 0.5f), shape)
            .border(2.dp, Theme.outline, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) foreground else foreground.copy(alpha = 0.6f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun StarBadge(count: Int) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Theme.surface, CircleShape)
            .border(2.dp, Theme.outline, CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Icons.Filled.Star, null, tint = Theme.sign, modifier = Modifier.size(16.dp))
        Text("$count", color = Theme.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
    }
}

@Composable
/**
 * Round avatar: [photo] (cropped to the circle) if given and readable, otherwise the emoji.
 * For a local player use AvatarBubble(member); remote players and QR are always emoji-only.
 */
fun AvatarBubble(avatar: String, size: Dp = 56.dp, tint: Color = Theme.sign, photo: File? = null) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.35f), CircleShape)
            .border(2.dp, Theme.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val emoji: @Composable () -> Unit = { Text(avatar, fontSize = (size.value * 0.5f).sp) }
        if (photo != null) ProfilePhotoImage(photo, Modifier.fillMaxSize(), fallback = emoji) else emoji()
    }
}

/** Friendly fox mascot that bobs up and down. */
@Composable
fun MascotView(size: Dp = 72.dp) {
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = -4f, targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "bob",
    )
    Box(
        Modifier
            .offset(y = bob.dp)
            .size(size)
            .clip(CircleShape)
            .background(Color.White, CircleShape)
            .border(2.dp, Theme.fixedInk, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("🦊", fontSize = (size.value * 0.55f).sp)
    }
}

/** Yellow pill at the top that disappears by itself (store.toast). */
@Composable
fun ToastOverlay() {
    val store = LocalStore.current
    val toast = store.toast
    var shown by remember { mutableStateOf(toast) }
    if (toast != null) shown = toast
    LaunchedEffect(toast?.id) {
        val id = toast?.id ?: return@LaunchedEffect
        delay(1800)
        if (store.toast?.id == id) store.toast = null
    }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = toast != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            Text(
                shown?.text ?: "",
                color = Theme.fixedInk, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(LocalAppColors.current.sign, CircleShape)
                    .border(2.dp, Theme.fixedInk, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

private class Piece(val x: Float, val size: Float, val drift: Float, val color: Color, val delay: Float, val dur: Float, val spin: Float)

/** Confetti that rains down each time [token] changes. Also gives a haptic tick. */
@Composable
fun ConfettiOverlay(token: Int) {
    val colors = LocalAppColors.current.let { listOf(it.sign, it.coral, it.sky, it.mint, it.grape, Color.White) }
    var pieces by remember { mutableStateOf<List<Piece>>(emptyList()) }
    val clock = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(token) {
        if (first) { first = false; return@LaunchedEffect }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        pieces = List(46) {
            Piece(
                x = Random.nextFloat(), size = 6f + Random.nextFloat() * 5f, drift = -60f + Random.nextFloat() * 120f,
                color = colors.random(), delay = Random.nextFloat() * 0.5f, dur = 1.4f + Random.nextFloat(),
                spin = -540f + Random.nextFloat() * 1080f,
            )
        }
        clock.snapTo(0f)
        clock.animateTo(3.2f, tween(3200, easing = LinearEasing))
        pieces = emptyList()
    }
    if (pieces.isEmpty()) return
    Canvas(Modifier.fillMaxSize()) {
        val now = clock.value
        pieces.forEach { p ->
            val prog = ((now - p.delay) / p.dur).coerceIn(0f, 1f)
            val eased = prog * prog
            val w = p.size.dp.toPx()
            val h = w * 1.6f
            val x = p.x * size.width + p.drift * eased
            val y = -40f + (size.height + 80f) * eased
            rotate(p.spin * eased, pivot = Offset(x + w / 2, y + h / 2)) {
                drawRect(p.color.copy(alpha = 1f - prog), topLeft = Offset(x, y), size = Size(w, h))
            }
        }
    }
}
