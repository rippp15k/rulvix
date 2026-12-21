package com.rulvix.ui.security

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rulvix.core.sync.supabase.SupabaseSecurityInfo
import com.rulvix.core.sync.supabase.SupabaseTotpEnrollment
import com.rulvix.data.sync.supabase.SupabaseSyncManager
import com.rulvix.ui.auth.AuthButton
import com.rulvix.ui.auth.LocalAccountStore
import com.rulvix.ui.auth.NetflixRed
import com.rulvix.ui.auth.OtpCodeEntry

private enum class SecurityFlow { NONE, SETUP_TOTP, DISABLE_TOTP, ENABLE_EMAIL, DISABLE_EMAIL }

private val Card = Color(0xFF1C1C1C)
private val Grey = Color(0xFFB3B3B3)

/**
 * Security page opened from the profile menu: authenticator-app 2FA, e-mail code 2FA and (later) passkeys.
 * The second step is checked inside Rulvix when signing in.
 */
@Composable
fun SecurityScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val mgr = remember {
        try {
            SupabaseSyncManager.getInstance(context.applicationContext)
        } catch (_: Throwable) {
            null
        }
    }
    val email = remember { LocalAccountStore.currentEmail(context) }
    var loading by remember { mutableStateOf(true) }
    var signedIn by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<SupabaseSecurityInfo?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var flow by remember { mutableStateOf(SecurityFlow.NONE) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showPasskeyInfo by remember { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        loading = true
        loadError = null
        val token = if (mgr != null && mgr.isCloudConfigured()) mgr.validAccessToken() else null
        if (mgr == null || token == null) {
            signedIn = false
            info = null
        } else {
            signedIn = true
            val r = mgr.authClient.getSecurityInfo(token)
            info = r.getOrNull()
            loadError = r.exceptionOrNull()?.message
        }
        loading = false
    }

    Dialog(
        onDismissRequest = { if (flow == SecurityFlow.NONE) onClose() else flow = SecurityFlow.NONE },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0B0B))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (flow == SecurityFlow.NONE) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 64.dp, bottom = 32.dp),
                ) {
                    Text("Security", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Protect your Rulvix account with a second step when you sign in on a new device. Known devices only need your PIN.",
                        color = Grey,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(24.dp))
                    when {
                        loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = NetflixRed)
                        }

                        !signedIn -> Notice(
                            "Sign in with an e-mail or Google account to use these features. " +
                                "Guests and phone-only accounts have nothing to protect in the cloud.",
                        )

                        info == null -> Notice(loadError ?: "Could not load your security settings. Check your connection.")

                        else -> {
                            val i = info!!
                            SecurityRow(
                                title = "Authenticator app",
                                subtitle = "Use Google Authenticator, Aegis, 2FAS or similar to get a 6-digit code.",
                                status = if (i.verifiedTotpFactorId != null) "On" else "Off",
                                on = i.verifiedTotpFactorId != null,
                                onClick = {
                                    flow = if (i.verifiedTotpFactorId != null) SecurityFlow.DISABLE_TOTP else SecurityFlow.SETUP_TOTP
                                },
                            )
                            Spacer(Modifier.height(12.dp))
                            SecurityRow(
                                title = "Email code",
                                subtitle = "Ask for a 6-digit code sent to ${email ?: "your e-mail"} when you sign in.",
                                status = if (i.emailTwoFactor) "On" else "Off",
                                on = i.emailTwoFactor,
                                onClick = {
                                    flow = if (i.emailTwoFactor) SecurityFlow.DISABLE_EMAIL else SecurityFlow.ENABLE_EMAIL
                                },
                            )
                            Spacer(Modifier.height(12.dp))
                            SecurityRow(
                                title = "Passkey",
                                subtitle = "Sign in with your fingerprint or screen lock.",
                                status = "Soon",
                                on = false,
                                onClick = { showPasskeyInfo = true },
                            )
                            Spacer(Modifier.height(20.dp))
                            Text(
                                "Forgot your password? On the sign-in page tap Forgot password and reset it with Google or an e-mail code. " +
                                    "E-mail codes need the Supabase e-mail setup described in docs/EMAIL_SETUP.md.",
                                color = Color(0xFF8C8C8C),
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(top = 72.dp, bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val secCtx = LocalContext.current
                    val done = {
                        // The phone that just set up or changed 2FA is a known device for this account.
                        email?.let { com.rulvix.ui.auth.TrustedDevices.trust(secCtx, it) }
                        flow = SecurityFlow.NONE
                        reloadKey += 1
                    }
                    when (flow) {
                        SecurityFlow.SETUP_TOTP -> TotpSetup(mgr!!, done)
                        SecurityFlow.DISABLE_TOTP -> TotpDisable(mgr!!, info?.verifiedTotpFactorId.orEmpty(), done)
                        SecurityFlow.ENABLE_EMAIL -> EmailTwoFactor(mgr!!, email, enable = true, onDone = done)
                        SecurityFlow.DISABLE_EMAIL -> EmailTwoFactor(mgr!!, email, enable = false, onDone = done)
                        SecurityFlow.NONE -> Unit
                    }
                }
            }
            Text(
                text = if (flow == SecurityFlow.NONE) "Close" else "Back",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clickable { if (flow == SecurityFlow.NONE) onClose() else flow = SecurityFlow.NONE }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }

    if (showPasskeyInfo) {
        AlertDialog(
            onDismissRequest = { showPasskeyInfo = false },
            containerColor = Color(0xFF1C1C1C),
            title = { Text("Passkeys are coming later", color = Color.White) },
            text = {
                Text(
                    "Passkeys need your own web domain and Supabase's passkey support is still experimental, " +
                        "so it is not safe to ship yet. Authenticator app and e-mail code work today.",
                    color = Color(0xFFD0D0D0),
                )
            },
            confirmButton = { TextButton(onClick = { showPasskeyInfo = false }) { Text("OK", color = Color.White) } },
        )
    }
}

@Composable
private fun Notice(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Card)
            .padding(18.dp),
    ) { Text(text, color = Grey, fontSize = 14.sp) }
}

@Composable
private fun SecurityRow(title: String, subtitle: String, status: String, on: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Grey, fontSize = 13.sp)
        }
        Text(
            text = status,
            color = if (on) Color(0xFF2EE59D) else Color(0xFF8C8C8C),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TotpSetup(mgr: SupabaseSyncManager, onDone: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var enrollment by remember { mutableStateOf<SupabaseTotpEnrollment?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val token = mgr.validAccessToken()
        if (token == null) {
            error = "Session expired. Sign in again."
        } else {
            val r = mgr.authClient.enrollTotp(token)
            enrollment = r.getOrNull()
            error = r.exceptionOrNull()?.message
        }
    }

    Text("Authenticator app", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(16.dp))
    if (error != null) {
        Text(error!!, color = Color(0xFFFF6B6B), fontSize = 14.sp, textAlign = TextAlign.Center)
        return
    }
    val e = enrollment
    if (e == null) {
        CircularProgressIndicator(color = NetflixRed)
        return
    }
    Text("1. Add Rulvix to your authenticator app", color = Grey, fontSize = 14.sp)
    Spacer(Modifier.height(10.dp))
    AuthButton(
        text = "Open authenticator app",
        container = Color.White,
        contentColor = Color.Black,
        onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                hint = null
            } catch (_: ActivityNotFoundException) {
                hint = "No authenticator app found. Install Google Authenticator, Aegis or 2FAS, or type the key below into your app."
            }
        },
    )
    if (hint != null) {
        Spacer(Modifier.height(8.dp))
        Text(hint!!, color = Color(0xFFFFB84D), fontSize = 13.sp, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(16.dp))
    Text("Or type this key into your app", color = Grey, fontSize = 13.sp)
    Spacer(Modifier.height(8.dp))
    Text(
        text = e.secret.chunked(4).joinToString(" "),
        color = Color.White,
        fontSize = 18.sp,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Center,
    )
    TextButton(onClick = { clipboard.setText(AnnotatedString(e.secret)) }) { Text("Copy key", color = NetflixRed) }
    Spacer(Modifier.height(20.dp))
    Text("2. Enter the 6-digit code it shows", color = Grey, fontSize = 14.sp)
    Spacer(Modifier.height(12.dp))
    OtpCodeEntry(
        title = "Confirm code",
        subtitle = "The code changes every 30 seconds.",
        onVerify = { code ->
            val token = mgr.validAccessToken()
            if (token == null) {
                "Session expired. Sign in again."
            } else {
                val r = mgr.authClient.verifyTotp(token, e.factorId, code)
                if (r.isSuccess) {
                    mgr.replaceSession(r.getOrThrow())
                    null
                } else {
                    r.exceptionOrNull()?.message ?: "Wrong code. Try again."
                }
            }
        },
        onSuccess = onDone,
    )
}

@Composable
private fun TotpDisable(mgr: SupabaseSyncManager, factorId: String, onDone: () -> Unit) {
    OtpCodeEntry(
        title = "Turn off authenticator",
        subtitle = "Enter the current 6-digit code from your app to confirm.",
        onVerify = { code ->
            val token = mgr.validAccessToken()
            if (token == null || factorId.isBlank()) {
                "Session expired. Sign in again."
            } else {
                val v = mgr.authClient.verifyTotp(token, factorId, code)
                if (v.isFailure) {
                    v.exceptionOrNull()?.message ?: "Wrong code. Try again."
                } else {
                    val upgraded = v.getOrThrow()
                    val u = mgr.authClient.unenrollFactor(upgraded.accessToken, factorId)
                    if (u.isFailure) {
                        u.exceptionOrNull()?.message ?: "Could not turn it off."
                    } else {
                        mgr.replaceSession(upgraded)
                        null
                    }
                }
            }
        },
        onSuccess = onDone,
    )
}

@Composable
private fun EmailTwoFactor(mgr: SupabaseSyncManager, email: String?, enable: Boolean, onDone: () -> Unit) {
    var sent by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (email == null) {
            sendError = "No e-mail on this account."
        } else {
            val r = mgr.authClient.sendEmailCode(email)
            sent = r.isSuccess
            sendError = r.exceptionOrNull()?.message
        }
    }

    if (!sent || email == null) {
        Text("Email code", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (sendError != null) {
            Text(sendError!!, color = Color(0xFFFF6B6B), fontSize = 14.sp, textAlign = TextAlign.Center)
        } else {
            CircularProgressIndicator(color = NetflixRed)
        }
        return
    }
    OtpCodeEntry(
        title = if (enable) "Check your email" else "Turn off email code",
        subtitle = "We sent a 6-digit code to $email.",
        onVerify = { code ->
            val v = mgr.authClient.verifyEmailCode(email, code, "email")
            if (v.isFailure) {
                v.exceptionOrNull()?.message ?: "Wrong code. Try again."
            } else {
                val s = v.getOrThrow()
                mgr.replaceSession(s)
                val r = mgr.authClient.setEmailTwoFactor(s.accessToken, enable)
                if (r.isFailure) r.exceptionOrNull()?.message ?: "Could not save the setting." else null
            }
        },
        onSuccess = onDone,
        onResend = { mgr.authClient.sendEmailCode(email).exceptionOrNull()?.message },
    )
}
