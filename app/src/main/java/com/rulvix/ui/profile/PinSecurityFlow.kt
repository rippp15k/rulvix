package com.rulvix.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rulvix.core.sync.supabase.SupabaseSecurityInfo
import com.rulvix.core.sync.supabase.SupabaseSession
import com.rulvix.data.profile.UserProfile
import com.rulvix.data.sync.supabase.SupabaseSyncManager
import com.rulvix.ui.auth.LocalAccountStore
import com.rulvix.ui.auth.TwoFactorChallenge
import com.rulvix.ui.theme.LocalReduceMotion
import com.rulvix.ui.theme.Motion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PinChangeMode { SET, CHANGE, REMOVE }

private enum class PinFlowStage { CURRENT_PIN, CHECK_SECOND_STEP, SECOND_STEP, NEW_PIN, DONE, ERROR }

private val DoneGreen = Color(0xFF2EE59D)

/**
 * One guarded flow for every place a profile PIN is set, changed or removed:
 *
 *  - SET: new PIN (enter + confirm) -> animated "PIN set" check.
 *  - CHANGE / REMOVE on a profile that already has a PIN: current PIN -> 2FA code (only if the account
 *    has 2FA on) -> new PIN (CHANGE only) -> animated check.
 *
 * [currentProfile] is the stored profile (used to verify the current PIN). [onApplied] gets the new PIN,
 * or null when the PIN was removed. Nothing is changed until the flow finishes.
 */
@Composable
fun PinSecurityFlow(
    mode: PinChangeMode,
    currentProfile: UserProfile?,
    onCancel: () -> Unit,
    onApplied: (newPin: String?) -> Unit,
) {
    val context = LocalContext.current
    val gated = mode != PinChangeMode.SET && currentProfile?.isPinLocked == true
    val afterGates = if (mode == PinChangeMode.REMOVE) PinFlowStage.DONE else PinFlowStage.NEW_PIN
    var stage by remember { mutableStateOf(if (gated) PinFlowStage.CURRENT_PIN else afterGates) }
    var newPin by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf("") }
    var secSession by remember { mutableStateOf<SupabaseSession?>(null) }
    var secInfo by remember { mutableStateOf<SupabaseSecurityInfo?>(null) }
    val email = remember { LocalAccountStore.currentEmail(context).orEmpty() }

    when (stage) {
        PinFlowStage.CURRENT_PIN -> DetroitProfileUnlockDialog(
            profile = currentProfile!!,
            onDismissRequest = onCancel,
            onUnlocked = { stage = PinFlowStage.CHECK_SECOND_STEP },
        )

        PinFlowStage.CHECK_SECOND_STEP -> {
            LaunchedEffect(Unit) {
                val mgr = runCatching { SupabaseSyncManager.getInstance(context.applicationContext) }.getOrNull()
                val session = if (mgr != null && mgr.isCloudConfigured()) mgr.currentSession() else null
                if (mgr == null || session == null) {
                    stage = afterGates // not signed in to the cloud: no 2FA exists
                    return@LaunchedEffect
                }
                val info = mgr.authClient.getSecurityInfo(session.accessToken)
                val value = info.getOrNull()
                when {
                    value == null -> {
                        errorText = "Could not check your security settings. Check your connection and try again."
                        stage = PinFlowStage.ERROR
                    }
                    value.needsSecondStep -> {
                        secSession = session
                        secInfo = value
                        stage = PinFlowStage.SECOND_STEP
                    }
                    else -> stage = afterGates
                }
            }
            Dialog(onDismissRequest = onCancel) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF161616))
                        .padding(horizontal = 36.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = DoneGreen, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("Checking security\u2026", color = Color.White, fontSize = 15.sp)
                }
            }
        }

        PinFlowStage.SECOND_STEP -> {
            val session = secSession
            val info = secInfo
            if (session != null && info != null) {
                Dialog(
                    onDismissRequest = onCancel,
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                ) {
                    TwoFactorChallenge(
                        session = session,
                        info = info,
                        email = email,
                        onVerified = { stage = afterGates },
                        onCancel = onCancel,
                    )
                }
            }
        }

        PinFlowStage.NEW_PIN -> PinCreatorDialog(
            onDismissRequest = onCancel,
            onPinConfirmed = { pin ->
                newPin = pin
                stage = PinFlowStage.DONE
            },
        )

        PinFlowStage.DONE -> PinDoneDialog(
            message = when (mode) {
                PinChangeMode.SET -> "PIN set"
                PinChangeMode.CHANGE -> "PIN updated"
                PinChangeMode.REMOVE -> "PIN removed"
            },
            onFinished = { onApplied(if (mode == PinChangeMode.REMOVE) null else newPin) },
        )

        PinFlowStage.ERROR -> AlertDialog(
            onDismissRequest = onCancel,
            containerColor = Color(0xFF2B2B2B),
            title = { Text("Can't continue", color = Color.White) },
            text = { Text(errorText, color = Color(0xFFD0D0D0)) },
            confirmButton = { TextButton(onClick = onCancel) { Text("OK", color = Color.White) } },
        )
    }
}

/** Small confirmation card: a ring draws itself, then a check mark, then it closes by itself. */
@Composable
fun PinDoneDialog(message: String, onFinished: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val ring = remember { Animatable(if (reduce) 1f else 0f) }
    val check = remember { Animatable(if (reduce) 1f else 0f) }
    val pop = remember { Animatable(if (reduce) 1f else 0.7f) }

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        if (!reduce) {
            coroutineScope {
                launch { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
                launch { ring.animateTo(1f, tween(420, easing = Motion.EaseOutQuint)) }
            }
            check.animateTo(1f, tween(320, easing = Motion.EaseOutQuint))
        }
        try {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        } catch (_: Throwable) {
        }
        delay(900)
        onFinished()
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                        alpha = pop.value.coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF161616))
                    .padding(horizontal = 44.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(modifier = Modifier.size(84.dp)) {
                    val strokeW = 5.dp.toPx()
                    drawArc(
                        color = DoneGreen,
                        startAngle = -90f,
                        sweepAngle = 360f * ring.value,
                        useCenter = false,
                        topLeft = Offset(strokeW / 2, strokeW / 2),
                        size = Size(size.width - strokeW, size.height - strokeW),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                    val full = Path().apply {
                        moveTo(size.width * 0.28f, size.height * 0.52f)
                        lineTo(size.width * 0.44f, size.height * 0.68f)
                        lineTo(size.width * 0.73f, size.height * 0.36f)
                    }
                    val measure = PathMeasure().apply { setPath(full, false) }
                    val part = Path()
                    measure.getSegment(0f, measure.length * check.value, part, true)
                    drawPath(
                        path = part,
                        color = DoneGreen,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                Spacer(Modifier.height(18.dp))
                com.rulvix.ui.auth.ShinyText(text = message, color = DoneGreen, fontSize = 19)
            }
        }
    }
}
