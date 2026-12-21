package com.rulvix.ui.auth

import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rulvix.ui.profile.PinOtpStage
import com.rulvix.ui.profile.PinPhase
import com.rulvix.ui.theme.LocalReduceMotion
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val OTP_LENGTH = 6

/**
 * Six-digit code entry with the same effect as the PIN unlock (boxes pop in, spin into the centre,
 * progress ring, green check). The digits come from the system keyboard (Gboard also offers a copied
 * code as a suggestion chip), or from the **Paste code** button.
 *
 * [onVerify] returns an error message, or null when the code is right. [onSuccess] runs after the
 * success animation. [onResend] (optional) sends a new code and returns an error message or null.
 */
@Composable
fun OtpCodeEntry(
    title: String,
    subtitle: String,
    onVerify: suspend (code: String) -> String?,
    onSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    onResend: (suspend () -> String?)? = null,
) {
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(PinPhase.ENTER) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(if (onResend != null) 30 else 0) }
    var resending by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(250)
        try {
            focus.requestFocus()
            keyboard?.show()
        } catch (_: Exception) {
        }
    }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown -= 1
        }
    }

    fun submit(value: String) {
        if (phase != PinPhase.ENTER) return
        error = null
        scope.launch {
            if (reduce) {
                val err = onVerify(value)
                if (err == null) {
                    onSuccess()
                } else {
                    error = err
                    code = ""
                }
                return@launch
            }
            phase = PinPhase.SCATTER
            val started = System.currentTimeMillis()
            val result = async { onVerify(value) }
            delay(600)
            phase = PinPhase.VERIFY
            val err = result.await()
            val elapsed = System.currentTimeMillis() - started
            if (elapsed < 1600L) delay(1600L - elapsed)
            if (err == null) {
                phase = PinPhase.SUCCESS
                delay(950)
                onSuccess()
            } else {
                error = err
                code = ""
                phase = PinPhase.ENTER
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fadeUpIn(0),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            color = Color(0xFFB3B3B3),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fadeUpIn(1).padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(20.dp))

        BasicTextField(
            value = code,
            onValueChange = { raw ->
                if (phase == PinPhase.ENTER) {
                    val digits = raw.filter { it.isDigit() }.take(OTP_LENGTH)
                    code = digits
                    error = null
                    if (digits.length == OTP_LENGTH) submit(digits)
                }
            },
            modifier = Modifier
                .size(1.dp)
                .graphicsLayer { alpha = 0f }
                .focusRequester(focus),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            singleLine = true,
        )
        Box(
            modifier = Modifier.fadeUpIn(2).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                try {
                    focus.requestFocus()
                    keyboard?.show()
                } catch (_: Exception) {
                }
            },
        ) {
            PinOtpStage(
                pin = code,
                isError = error != null,
                phase = phase,
                boxSize = 44.dp,
                gap = 8.dp,
                count = OTP_LENGTH,
                maskDigits = false,
                stageHeight = 120.dp,
            )
        }

        val status = when (phase) {
            PinPhase.SCATTER, PinPhase.VERIFY -> "Verifying\u2026"
            PinPhase.SUCCESS -> "Verified"
            PinPhase.ENTER -> error ?: info ?: " "
        }
        Text(
            text = status,
            color = when {
                phase == PinPhase.SUCCESS -> Color(0xFF2EE59D)
                phase == PinPhase.ENTER && error != null -> Color(0xFFFF6B6B)
                else -> Color(0xFFB3B3B3)
            },
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fadeUpIn(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GhostPillButton(
                text = "Paste code",
                icon = Icons.Outlined.ContentPaste,
                enabled = phase == PinPhase.ENTER,
                onClick = {
                    val pasted = clipboard.getText()?.text.orEmpty().filter { it.isDigit() }.take(OTP_LENGTH)
                    if (pasted.length == OTP_LENGTH) {
                        code = pasted
                        submit(pasted)
                    } else {
                        error = "No 6-digit code found in your clipboard."
                    }
                },
            )
            if (onResend != null) {
                GhostPillButton(
                    text = if (cooldown > 0) "Resend in ${cooldown}s" else "Resend code",
                    icon = Icons.Outlined.Refresh,
                    enabled = phase == PinPhase.ENTER && cooldown == 0 && !resending,
                    color = NetflixRed,
                    onClick = {
                        resending = true
                        scope.launch {
                            val err = onResend()
                            resending = false
                            if (err == null) {
                                info = "A new code is on its way."
                                error = null
                                cooldown = 30
                            } else {
                                error = err
                            }
                        }
                    },
                )
            }
        }
    }
}
