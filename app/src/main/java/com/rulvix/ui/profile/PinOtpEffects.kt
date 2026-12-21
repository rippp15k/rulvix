package com.rulvix.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rulvix.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Phases of the "PIN accepted" effect used when a PIN unlocks a profile / account:
 * ENTER (4 boxes, digits pop in) -> SCATTER (boxes spin and collapse to the centre) ->
 * VERIFY (progress ring with a 0..100 counter) -> SUCCESS (green orb, check mark and particles).
 */
enum class PinPhase { ENTER, SCATTER, VERIFY, SUCCESS }

private val PinAccent = Color(0xFFE50914)
private val PinGreen = Color(0xFF2EE59D)
private val PinGreenDark = Color(0xFF0F8F63)

/**
 * The animated stage that replaces the four PIN dots. Everything is drawn with graphicsLayer / Canvas
 * (no layout changes per frame) so it stays smooth on low-RAM phones.
 */
@Composable
fun PinOtpStage(
    pin: String,
    isError: Boolean,
    phase: PinPhase,
    modifier: Modifier = Modifier,
    boxSize: Dp = 52.dp,
    stageHeight: Dp = 112.dp,
    count: Int = 4,
    gap: Dp = 12.dp,
    maskDigits: Boolean = true,
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val gapPx = with(density) { gap.toPx() }
    val boxPx = with(density) { boxSize.toPx() }
    val stepPx = boxPx + gapPx
    val bulgePx = with(density) { 40.dp.toPx() }
    val shakePx = with(density) { 10.dp.toPx() }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(isError) {
        if (isError && !reduceMotion) {
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 260
                    0f at 0
                    -shakePx at 40
                    shakePx at 90
                    (-shakePx * 0.7f) at 140
                    (shakePx * 0.4f) at 200
                    0f at 260
                },
            )
        }
    }

    val scatter = remember { Animatable(0f) }
    LaunchedEffect(phase) {
        when (phase) {
            PinPhase.SCATTER -> scatter.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
            PinPhase.ENTER -> scatter.snapTo(0f)
            else -> scatter.snapTo(1f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        contentAlignment = Alignment.Center,
    ) {
        if (phase == PinPhase.ENTER || phase == PinPhase.SCATTER) {
            val t = scatter.value
            for (i in 0 until count) {
                val startX = (i - (count - 1) / 2f) * stepPx
                val theta = i * (PI.toFloat() / 2f) + t * 2f * PI.toFloat() * 1.25f
                val bulge = sin(PI.toFloat() * t) * bulgePx
                val spin = if (i % 2 == 0) 1f else -1f
                PinOtpBox(
                    char = pin.getOrNull(i),
                    masked = maskDigits && (i != pin.length - 1 || phase != PinPhase.ENTER),
                    active = phase == PinPhase.ENTER && i == pin.length && pin.length < count,
                    isError = isError,
                    size = boxSize,
                    modifier = Modifier.graphicsLayer {
                        translationX = startX * (1f - t) + cos(theta) * bulge + (if (phase == PinPhase.ENTER) shake.value else 0f)
                        translationY = sin(theta) * bulge
                        rotationZ = 300f * t * spin
                        val sc = 1f - 0.75f * t
                        scaleX = sc
                        scaleY = sc
                        alpha = if (t < 0.85f) 1f else (1f - (t - 0.85f) / 0.15f).coerceIn(0f, 1f)
                    },
                )
            }
        }
        if (phase == PinPhase.VERIFY) {
            PinVerifyRing()
        }
        if (phase == PinPhase.SUCCESS) {
            PinSuccessBurst()
        }
    }
}

@Composable
private fun PinOtpBox(
    char: Char?,
    masked: Boolean,
    active: Boolean,
    isError: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val pop = remember { Animatable(1f) }
    val filled = char != null
    LaunchedEffect(filled) {
        if (filled && !reduceMotion) {
            pop.snapTo(0.78f)
            pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
        } else {
            pop.snapTo(1f)
        }
    }
    val borderColor = when {
        isError -> Color(0xFFFF5A5F)
        active -> PinAccent
        filled -> Color.White.copy(alpha = 0.65f)
        else -> Color.White.copy(alpha = 0.22f)
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = if (filled) 0.10f else 0.05f))
            .border(1.5.dp, borderColor, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (char != null) {
            Text(
                text = if (masked) "\u2022" else char.toString(),
                color = Color.White,
                fontSize = if (masked) 28.sp else 24.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PinVerifyRing() {
    val progress = remember { Animatable(0f) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(200))
    }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1000, easing = FastOutSlowInEasing))
    }
    val p = progress.value
    Box(
        modifier = Modifier
            .size(84.dp)
            .graphicsLayer {
                alpha = appear.value
                val s = 0.8f + 0.2f * appear.value
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = arcSize.width / 2f,
                style = Stroke(width = stroke),
            )
            drawArc(
                color = PinAccent,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            text = (p * 100f).toInt().coerceIn(0, 100).toString(),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PinSuccessBurst() {
    val orb = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        orb.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 320f))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(180)
        burst.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(260)
        check.animateTo(1f, tween(320, easing = LinearEasing))
    }
    Canvas(modifier = Modifier.size(132.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = 28.dp.toPx() * orb.value
        // soft glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(PinGreen.copy(alpha = 0.35f), Color.Transparent),
                center = c,
                radius = (r * 2.1f).coerceAtLeast(1f),
            ),
            radius = (r * 2.1f).coerceAtLeast(1f),
            center = c,
        )
        // orb
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(PinGreen, PinGreenDark),
                center = c,
                radius = r.coerceAtLeast(1f),
            ),
            radius = r,
            center = c,
        )
        // particles
        val b = burst.value
        if (b > 0f && b < 1f) {
            for (k in 0 until 12) {
                val ang = k * (2f * PI.toFloat() / 12f) + (if (k % 2 == 0) 0f else 0.2f)
                val dist = 30.dp.toPx() + 34.dp.toPx() * b * (if (k % 3 == 0) 1.15f else 0.9f)
                val pr = 3.dp.toPx() * (1f - b)
                drawCircle(
                    color = PinGreen.copy(alpha = (1f - b).coerceIn(0f, 1f)),
                    radius = pr.coerceAtLeast(0f),
                    center = Offset(c.x + cos(ang) * dist, c.y + sin(ang) * dist),
                )
            }
        }
        // check mark (two segments drawn in sequence)
        val q = check.value
        if (q > 0f) {
            val a = Offset(c.x - 10.dp.toPx(), c.y + 1.dp.toPx())
            val m = Offset(c.x - 3.dp.toPx(), c.y + 8.dp.toPx())
            val e = Offset(c.x + 12.dp.toPx(), c.y - 8.dp.toPx())
            val w = 4.dp.toPx()
            val first = (q / 0.45f).coerceIn(0f, 1f)
            drawLine(
                color = Color.White,
                start = a,
                end = Offset(a.x + (m.x - a.x) * first, a.y + (m.y - a.y) * first),
                strokeWidth = w,
                cap = StrokeCap.Round,
            )
            val second = ((q - 0.45f) / 0.55f).coerceIn(0f, 1f)
            if (second > 0f) {
                drawLine(
                    color = Color.White,
                    start = m,
                    end = Offset(m.x + (e.x - m.x) * second, m.y + (e.y - m.y) * second),
                    strokeWidth = w,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
