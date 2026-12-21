package com.rulvix.ui.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val SignOutRed = Color(0xFFE50914)

/**
 * Signs the user out of the app: ends the cloud session, clears the Google sign-in state and shows the
 * Welcome page again. Local profiles stay on the phone; cloud data stays in the account.
 */
suspend fun performAppSignOut(context: android.content.Context) {
    val appContext = context.applicationContext
    try {
        val manager = com.rulvix.data.sync.supabase.SupabaseSyncManager.getInstance(appContext)
        // Push anything not yet in the cloud first, so signing out never loses profiles or history.
        kotlinx.coroutines.withTimeoutOrNull(8_000L) { manager.syncAll() }
        manager.signOut()
    } catch (_: Throwable) {
    }
    try {
        GoogleSignIn.clearState(appContext)
    } catch (_: Throwable) {
    }
    LocalAccountStore.signOutFromApp(appContext)
}

/**
 * Netflix-style "Sign Out" block: a small "Signed in as ..." line and a Sign Out button with a confirm dialog.
 * Used at the bottom of App Settings and on the profile chooser.
 */
@Composable
fun SignOutSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun buzz() {
        try {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        } catch (_: Throwable) {
        }
    }
    val email = remember { LocalAccountStore.currentEmail(context) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (email != null) "Signed in as $email" else "Not signed in",
            color = Color(0xFF8C8C8C),
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(8.dp))
        AuthButton(
            text = "Sign Out",
            onClick = {
                buzz()
                confirm = true
            },
            container = Color(0xFF262626),
            contentColor = Color.White,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = Color(0xFF1C1C1C),
            title = { Text("Sign out of Rulvix-?", color = Color.White) },
            text = {
                Text(
                    "Your profiles, PINs and history are saved to your account first, then you go back to the Welcome page. They come back when you sign in again.",
                    color = Color(0xFFD0D0D0),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !signingOut,
                    onClick = {
                        buzz()
                        signingOut = true
                        scope.launch {
                            performAppSignOut(context)
                            signingOut = false
                            confirm = false
                        }
                    },
                ) {
                    if (signingOut) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = SignOutRed,
                            strokeWidth = 2.dp,
                            modifier = Modifier.height(18.dp).width(18.dp),
                        )
                    } else {
                        Text("Sign Out", color = SignOutRed)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("Cancel", color = Color.White) }
            },
        )
    }
}
