package com.rulvix.ui.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rulvix.ui.theme.LocalReduceMotion
import com.rulvix.ui.theme.Motion
import kotlinx.coroutines.delay

/*
 * Small shared pieces for the sign-in / security screens so every step feels the same:
 * a staggered fade-up entrance, a shiny confirmation text, a "method" tile and a ghost pill button.
 * All of them respect the Reduce Motion setting.
 */

private val TileGrey = Color(0xFF9A9A9A)

/** Fades in and rises a few dp. Give each element on a screen the next [index] for a gentle stagger. */
fun Modifier.fadeUpIn(index: Int = 0, rise: Dp = 14.dp): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            delay(index * 60L)
            progress.animateTo(1f, tween(360, easing = Motion.EaseOutQuint))
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise.toPx()
    }
}

/** Text with a soft highlight that sweeps across it, used for short success messages. */
@Composable
fun ShinyText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    fontSize: Int = 18,
    fontWeight: FontWeight = FontWeight.SemiBold,
) {
    val reduce = LocalReduceMotion.current
    val sweep = if (reduce) {
        0f
    } else {
        val t = rememberInfiniteTransition(label = "shiny")
        val v by t.animateFloat(
            initialValue = -160f,
            targetValue = 520f,
            animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
            label = "shinyX",
        )
        v
    }
    val brush = if (reduce) {
        Brush.linearGradient(listOf(color, color))
    } else {
        Brush.linearGradient(
            colors = listOf(color, Color.White, color),
            start = Offset(sweep, 0f),
            end = Offset(sweep + 180f, 0f),
        )
    }
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(brush = brush, fontSize = fontSize.sp, fontWeight = fontWeight),
    )
}

/** A tappable card for choosing between sign-in methods: icon badge, title, short hint, chevron. */
@Composable
fun AuthMethodTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduce) 0.98f else 1f,
        animationSpec = if (reduce) snap() else spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "tileScale",
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) Color(0x24FFFFFF) else Color(0x14FFFFFF),
        animationSpec = tween(120),
        label = "tileBg",
    )
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, Color(0x1FFFFFFF), shape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(NetflixRed.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = NetflixRed, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(2.dp))
            Text(subtitle, color = TileGrey, fontSize = 13.sp)
        }
        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = TileGrey)
    }
}

/** Small outlined pill with an icon, for secondary actions such as "Paste code" and "Resend code". */
@Composable
fun GhostPillButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Color.White,
) {
    val reduce = LocalReduceMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduce) 0.95f else 1f,
        animationSpec = if (reduce) snap() else spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "pillScale",
    )
    val tint = if (enabled) color else color.copy(alpha = 0.38f)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(20.dp))
            .border(BorderStroke(1.dp, tint.copy(alpha = 0.35f)), RoundedCornerShape(20.dp))
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** "john.smith@gmail.com" -> "j*****h@gmail.com", so the hint says where a code goes without exposing it. */
fun maskEmail(email: String): String {
    val at = email.indexOf('@')
    if (at <= 1) return email
    val name = email.substring(0, at)
    val masked = name.first() + "*".repeat((name.length - 2).coerceIn(1, 6)) + name.last()
    return masked + email.substring(at)
}

private val GoogleGPaths: List<Pair<Color, String>> = listOf(
    Color(0xFFEA4335) to "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z",
    Color(0xFF4285F4) to "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z",
    Color(0xFFFBBC05) to "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z",
    Color(0xFF34A853) to "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z",
)

/** The multicolor Google "G" (48 x 48 artwork), drawn as vectors so it stays sharp at any size. */
@Composable
fun GoogleLogo(modifier: Modifier = Modifier) {
    val parsed = remember {
        GoogleGPaths.map { (color, data) -> color to androidx.compose.ui.graphics.vector.PathParser().parsePathString(data).toPath() }
    }
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val k = size.minDimension / 48f
        scale(k, k, pivot = Offset.Zero) {
            parsed.forEach { (color, path) -> drawPath(path, color) }
        }
    }
}
