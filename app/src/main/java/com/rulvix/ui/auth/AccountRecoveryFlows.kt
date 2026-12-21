package com.rulvix.ui.auth

import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.Icons
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rulvix.core.sync.supabase.SupabaseSecurityInfo
import com.rulvix.core.sync.supabase.SupabaseSession
import com.rulvix.data.sync.supabase.SupabaseSyncManager
import kotlinx.coroutines.launch

private val GreyText = Color(0xFFB3B3B3)

private fun manager(context: android.content.Context): SupabaseSyncManager? =
    try {
        SupabaseSyncManager.getInstance(context.applicationContext)
    } catch (_: Throwable) {
        null
    }

@Composable
private fun FlowScaffold(
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
        Text(
            text = "Back",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clickable(onClick = onBack)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/**
 * Reset the password of a Rulvix account. Two ways:
 *  1. **Google**: the Google account must have the same e-mail as the Rulvix account. Google proves who you are,
 *     then you choose a new password (this never touches your Google password).
 *  2. **E-mail code**: a 6-digit code is sent to the account's e-mail (needs SMTP set up in Supabase).
 */
@Composable
fun PasswordResetFlow(
    initialEmail: String,
    onDone: (email: String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mgr = remember { manager(context) }
    var step by remember { mutableIntStateOf(0) }
    var email by remember { mutableStateOf(initialEmail) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var recoverySession by remember { mutableStateOf<SupabaseSession?>(null) }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }

    fun validEmail(): Boolean {
        val e = email.trim()
        return if (android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
            emailError = null
            true
        } else {
            emailError = "Enter the e-mail of your Rulvix account."
            false
        }
    }

    FlowScaffold(onBack = { if (step == 0 || busy) { onBack() } else { step = 0 } }) {
        when (step) {
            0 -> {
                Text("Reset password", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Choose how to prove it is you. Google does not change your Google password, it only lets you set a new Rulvix password.",
                    color = GreyText,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                AuthField(
                    value = email,
                    onValueChange = { email = it; emailError = null },
                    label = "Email",
                    error = emailError,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                )
                Spacer(Modifier.height(20.dp))
                AuthButton(
                    text = "Reset with Google",
                    container = Color.White,
                    contentColor = Color.Black,
                    loading = busy,
                    onClick = {
                        message = null
                        if (!validEmail()) return@AuthButton
                        if (mgr == null || !mgr.isCloudConfigured()) {
                            message = "Cloud accounts are not set up in this build."
                            return@AuthButton
                        }
                        if (!GoogleSignIn.isConfigured(context)) {
                            message = "Google sign-in is not set up in this build."
                            return@AuthButton
                        }
                        busy = true
                        scope.launch {
                            when (val r = GoogleSignIn.signIn(context)) {
                                is GoogleSignIn.Result.Success -> {
                                    if (!r.email.trim().equals(email.trim(), ignoreCase = true)) {
                                        message = "That Google account is ${r.email}, not ${email.trim()}. Pick the Google account with the same e-mail."
                                    } else {
                                        val res = mgr.signInWithGoogleIdToken(r.idToken)
                                        if (res.isSuccess) {
                                            recoverySession = null
                                            step = 2
                                        } else {
                                            message = res.exceptionOrNull()?.message ?: "Google sign-in failed. Try again."
                                        }
                                    }
                                }
                                is GoogleSignIn.Result.Failed -> message = "Google sign-in failed (${r.message})."
                                is GoogleSignIn.Result.Cancelled -> Unit
                            }
                            busy = false
                        }
                    },
                )
                Spacer(Modifier.height(14.dp))
                OrDivider()
                Spacer(Modifier.height(14.dp))
                AuthButton(
                    text = "Email me a code",
                    container = NetflixRed,
                    contentColor = Color.White,
                    enabled = !busy,
                    onClick = {
                        message = null
                        if (!validEmail()) return@AuthButton
                        if (mgr == null || !mgr.isCloudConfigured()) {
                            message = "Cloud accounts are not set up in this build."
                            return@AuthButton
                        }
                        busy = true
                        scope.launch {
                            val r = mgr.authClient.sendRecoveryCode(email.trim())
                            busy = false
                            if (r.isSuccess) step = 1 else message = r.exceptionOrNull()?.message ?: "Could not send the code."
                        }
                    },
                )
                if (message != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(message!!, color = Color(0xFFFF6B6B), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }

            1 -> {
                val target = email.trim()
                OtpCodeEntry(
                    title = "Check your email",
                    subtitle = "We sent a 6-digit code to $target.",
                    onVerify = { code ->
                        val r = mgr!!.authClient.verifyEmailCode(target, code, "recovery")
                        if (r.isSuccess) {
                            recoverySession = r.getOrNull()
                            null
                        } else {
                            r.exceptionOrNull()?.message ?: "Wrong code. Try again."
                        }
                    },
                    onSuccess = { step = 2 },
                    onResend = {
                        mgr!!.authClient.sendRecoveryCode(target).exceptionOrNull()?.message
                    },
                )
            }

            else -> {
                Text("New password", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Pick a password you have not used here before.", color = GreyText, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                AuthField(
                    value = newPassword,
                    onValueChange = { newPassword = it; passwordError = null },
                    label = "New password",
                    error = null,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(12.dp))
                AuthField(
                    value = confirm,
                    onValueChange = { confirm = it; passwordError = null },
                    label = "Repeat password",
                    error = passwordError,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(20.dp))
                AuthButton(
                    text = "Save password",
                    container = NetflixRed,
                    contentColor = Color.White,
                    loading = busy,
                    enabled = !busy,
                    onClick = {
                        when {
                            newPassword.length < 6 -> passwordError = "Use at least 6 characters."
                            newPassword != confirm -> passwordError = "Passwords do not match."
                            mgr == null -> passwordError = "Cloud accounts are not set up in this build."
                            else -> {
                                busy = true
                                scope.launch {
                                    val token = recoverySession?.accessToken ?: mgr.validAccessToken()
                                    if (token == null) {
                                        passwordError = "Session expired. Start the reset again."
                                        busy = false
                                        return@launch
                                    }
                                    val r = mgr.authClient.updatePassword(token, newPassword)
                                    if (r.isSuccess) {
                                        recoverySession?.let { mgr.completeSignIn(it) }
                                        LocalAccountStore.register(context.applicationContext, email.trim(), newPassword)
                                        busy = false
                                        onDone(email.trim())
                                    } else {
                                        passwordError = r.exceptionOrNull()?.message ?: "Could not save the password."
                                        busy = false
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

/** Second step after a correct password for accounts that switched on 2FA. */
@Composable
fun TwoFactorChallenge(
    session: SupabaseSession,
    info: SupabaseSecurityInfo,
    email: String,
    onVerified: (SupabaseSession) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val mgr = remember { manager(context) }
    val hasTotp = info.verifiedTotpFactorId != null
    var useEmail by remember { mutableStateOf(!hasTotp) }
    var verified by remember { mutableStateOf<SupabaseSession?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }

    LaunchedEffect(useEmail) {
        sent = false
        sendError = null
        if (useEmail && mgr != null) {
            val r = mgr.authClient.sendEmailCode(email)
            sendError = r.exceptionOrNull()?.message
            sent = r.isSuccess
        }
    }

    FlowScaffold(onBack = onCancel) {
        AnimatedContent(
            targetState = if (!useEmail) 0 else if (sent) 1 else 2,
            transitionSpec = {
                (fadeIn(tween(240, delayMillis = 60)) + slideInVertically(tween(300)) { it / 14 }) togetherWith
                    fadeOut(tween(120))
            },
            label = "secondStepMethod",
        ) { mode ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                when (mode) {
                    0 -> OtpCodeEntry(
                        title = "Authenticator code",
                        subtitle = "Open your authenticator app and enter the 6-digit code for Rulvix.",
                        onVerify = { code ->
                            val r = mgr!!.authClient.verifyTotp(session.accessToken, info.verifiedTotpFactorId!!, code)
                            if (r.isSuccess) {
                                verified = r.getOrNull()
                                null
                            } else {
                                r.exceptionOrNull()?.message ?: "Wrong code. Try again."
                            }
                        },
                        onSuccess = { verified?.let(onVerified) },
                    )

                    1 -> OtpCodeEntry(
                        title = "Check your email",
                        subtitle = "We sent a 6-digit code to ${maskEmail(email)}.",
                        onVerify = { code ->
                            val r = mgr!!.authClient.verifyEmailCode(email, code, "email")
                            if (r.isSuccess) {
                                verified = r.getOrNull()
                                null
                            } else {
                                r.exceptionOrNull()?.message ?: "Wrong code. Try again."
                            }
                        },
                        onSuccess = { verified?.let(onVerified) },
                        onResend = { mgr!!.authClient.sendEmailCode(email).exceptionOrNull()?.message },
                    )

                    else -> {
                        Text("Email code", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = sendError ?: "Sending a code to ${maskEmail(email)}\u2026",
                            color = if (sendError != null) Color(0xFFFF6B6B) else GreyText,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (hasTotp && info.emailTwoFactor) {
            Spacer(Modifier.height(28.dp))
            Text(
                text = "OTHER WAYS TO VERIFY",
                color = Color(0xFF6F6F6F),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.fadeUpIn(3),
            )
            Spacer(Modifier.height(10.dp))
            if (useEmail) {
                AuthMethodTile(
                    icon = Icons.Outlined.Key,
                    title = "Use authenticator app",
                    subtitle = "Enter the code from your authenticator app",
                    onClick = { useEmail = false },
                    modifier = Modifier.fadeUpIn(4),
                )
            } else {
                AuthMethodTile(
                    icon = Icons.Outlined.Email,
                    title = "Email me a code",
                    subtitle = "We'll send a 6-digit code to ${maskEmail(email)}",
                    onClick = { useEmail = true },
                    modifier = Modifier.fadeUpIn(4),
                )
            }
        }
    }
}

@Composable
internal fun OrDivider() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(Color(0x33FFFFFF)))
        Text("OR", color = Color(0xFF8C8C8C), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Box(Modifier.weight(1f).height(1.dp).background(Color(0x33FFFFFF)))
    }
}
