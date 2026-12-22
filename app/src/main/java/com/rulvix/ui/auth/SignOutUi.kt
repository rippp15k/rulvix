package com.rulvix.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background

private val SignOutRed = Color(0xFFE50914)

/**
 * Signs out: saves to the cloud, ends the session, then shows the Welcome page. It runs in its own scope so
 * closing a screen cannot cancel it half way, and every network step has a hard time limit.
 */
object AppSignOut {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _inProgress = MutableStateFlow(false)
    val inProgress: StateFlow<Boolean> = _inProgress.asStateFlow()

    fun start(context: android.content.Context) {
        if (_inProgress.value) return
        _inProgress.value = true
        val appContext = context.applicationContext
        scope.launch {
            try {
                val manager = com.rulvix.data.sync.supabase.SupabaseSyncManager.getInstance(appContext)
                // Push anything not yet in the cloud. Local data stays on the phone if this is too slow.
                limited(4_000L) { manager.syncAll() }
                limited(2_000L) { manager.signOut() }
                limited(1_000L) { GoogleSignIn.clearState(appContext) }
            } finally {
                LocalAccountStore.signOutFromApp(appContext)
                _inProgress.value = false
            }
        }
    }

    /** Waits at most [millis]; join() can always time out, even if the request itself cannot be interrupted. */
    private suspend fun limited(millis: Long, block: suspend () -> Unit) {
        val job = scope.launch(Dispatchers.IO) { runCatching { block() } }
        if (withTimeoutOrNull(millis) { job.join() } == null) job.cancel()
    }
}

/** Confirm dialog for signing out. It cannot be dismissed while signing out is running. */
@Composable
fun SignOutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val busy by AppSignOut.inProgress.collectAsState()
    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF181818))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Sign out of Rulvix-?", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(
                "Your profiles, PINs and history come back when you sign in again.",
                color = Color(0xFFB8B8B8),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            AuthButton(
                text = "Sign Out",
                onClick = { AppSignOut.start(context) },
                container = SignOutRed,
                contentColor = Color.White,
                loading = busy,
            )
            Spacer(Modifier.height(10.dp))
            AuthButton(
                text = "Cancel",
                onClick = onDismiss,
                container = Color(0xFF2A2A2A),
                contentColor = Color.White,
                enabled = !busy,
            )
        }
    }
}

/**
 * Netflix-style "Sign Out" block: a small "Signed in as ..." line and a Sign Out button with a confirm dialog.
 * Used at the bottom of App Settings and on the profile chooser.
 */
@Composable
fun SignOutSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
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
            onClick = { confirm = true },
            container = Color(0xFF262626),
            contentColor = Color.White,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }

    if (confirm) SignOutDialog(onDismiss = { confirm = false })
}
