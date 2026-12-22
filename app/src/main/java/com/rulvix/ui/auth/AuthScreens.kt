package com.rulvix.ui.auth

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.rulvix.ui.theme.LocalReduceMotion
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rulvix.ui.onboarding.OnboardingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val NetflixRed = Color(0xFFE50914)
private val FieldGrey = Color(0xFF333333)

private const val STAGE_WELCOME = 0
private const val STAGE_SIGN_IN = 1
private const val STAGE_SIGN_UP = 2
private const val STAGE_PROFILE = 3
private const val STAGE_RESET = 4
private const val STAGE_2FA = 5

/**
 * Entry flow shown on first launch:
 * Welcome (Google / Email, poster wall on top) -> e-mail sign in (a new e-mail creates the account
 * automatically) -> the profile + customize onboarding ([onboardingContent]). There is no guest mode.
 */
@Composable
fun AuthFlowHost(
    onboardingContent: @Composable (exitToAuth: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val viewModel: OnboardingViewModel = viewModel()
    val postersState by viewModel.postersState.collectAsState()
    val posterUrls = remember(postersState) {
        (postersState.topRowPosters + postersState.bottomRowPosters).map { it.posterUrl }.distinct()
    }

    var stage by rememberSaveable {
        mutableIntStateOf(
            if (LocalAccountStore.mode(context) != LocalAccountStore.Mode.NONE) STAGE_PROFILE else STAGE_WELCOME
        )
    }
    // A restored "signed in" stage must not survive a sign out (it showed as a black screen).
    if (stage == STAGE_PROFILE && LocalAccountStore.mode(context) == LocalAccountStore.Mode.NONE) {
        stage = STAGE_WELCOME
    }
    var googleBusy by remember { mutableStateOf(false) }
    var prefillEmail by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingTwoFactor by remember { mutableStateOf<TwoFactorPending?>(null) }

    val scope = rememberCoroutineScope()
    val pickGoogle: () -> Unit = {
        notice = null
        if (!GoogleSignIn.isConfigured(context)) {
            notice = "Google sign-in is not set up in this build yet. Continue with email instead."
        } else if (!googleBusy) {
            googleBusy = true
            scope.launch {
              try {
                when (val r = GoogleSignIn.signIn(context)) {
                    is GoogleSignIn.Result.Success -> {
                        // Google creates the Rulvix account automatically the first time; profiles, PINs and
                        // history then follow the account.
                        val cloud = try {
                            cloudManager(context)?.signInWithGoogleIdToken(r.idToken)
                        } catch (_: Throwable) {
                            null
                        }
                        if (cloud != null && cloud.isSuccess) {
                            LocalAccountStore.markSignedIn(context.applicationContext, r.email)
                            stage = STAGE_PROFILE
                        } else {
                            val why = cloud?.exceptionOrNull()?.message
                            notice = "Google worked, but your Rulvix account could not be opened" +
                                (if (why.isNullOrBlank()) "." else " ($why).") + " Try again or continue with email."
                        }
                    }
                    is GoogleSignIn.Result.Cancelled -> Unit
                    is GoogleSignIn.Result.Failed ->
                        notice = "Google sign-in failed (" + r.message + "). Continue with email instead."
                }
              } finally {
                  googleBusy = false
              }
            }
        }
    }

    BackHandler(enabled = stage == STAGE_SIGN_IN || stage == STAGE_SIGN_UP || stage == STAGE_RESET || stage == STAGE_2FA) {
        pendingTwoFactor = null
        stage = STAGE_WELCOME
    }

    val reduceMotionAuth = LocalReduceMotion.current
    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            if (reduceMotionAuth) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(90))
            } else {
                val forward = targetState >= initialState
                (fadeIn(tween(260)) + slideInHorizontally(tween(300)) { w -> if (forward) w / 10 else -w / 10 }) togetherWith
                    (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { w -> if (forward) -w / 10 else w / 10 })
            }
        },
        label = "authStage",
        modifier = Modifier.fillMaxSize().background(Color.Black),
    ) { target ->
        when (target) {
            STAGE_WELCOME -> WelcomeScreen(
                posterUrls = posterUrls,
                notice = notice,
                googleBusy = googleBusy,
                onGoogle = pickGoogle,
                onEmail = {
                    prefillEmail = ""
                    notice = null
                    stage = STAGE_SIGN_IN
                },
            )

            STAGE_SIGN_IN, STAGE_SIGN_UP -> NetflixAuthScreen(
                isSignUp = target == STAGE_SIGN_UP,
                initialEmail = prefillEmail,
                notice = notice,
                cloud = remember { cloudManager(context)?.isCloudConfigured() == true },
                onSubmit = { email, password ->
                    val appCtx = context.applicationContext
                    val manager = cloudManager(appCtx)
                    if (manager != null && manager.isCloudConfigured()) {
                        performEmailAuth(
                            appCtx, manager, target == STAGE_SIGN_UP, email, password,
                            onTwoFactor = { pendingTwoFactor = it },
                        )
                    } else if (target == STAGE_SIGN_UP) {
                        LocalAccountStore.register(appCtx, email, password)
                        null
                    } else if (LocalAccountStore.verifyAndSignIn(appCtx, email, password)) {
                        null
                    } else {
                        "Incorrect password. Try again or reset it."
                    }
                },
                onSuccess = { stage = if (pendingTwoFactor != null) STAGE_2FA else STAGE_PROFILE },
                onSwitchMode = { email ->
                    prefillEmail = email
                    notice = null
                    stage = if (target == STAGE_SIGN_UP) STAGE_SIGN_IN else STAGE_SIGN_UP
                },
                onForgot = { email ->
                    prefillEmail = email
                    if (cloudManager(context)?.isCloudConfigured() == true) {
                        notice = null
                        stage = STAGE_RESET
                    } else {
                        if (email.isNotBlank()) LocalAccountStore.forgetAccount(context, email)
                        notice = "Saved account removed. Create it again with a new password."
                        stage = STAGE_SIGN_UP
                    }
                },
                onBack = { stage = STAGE_WELCOME },
            )

            STAGE_RESET -> PasswordResetFlow(
                initialEmail = prefillEmail,
                onDone = { stage = STAGE_PROFILE },
                onBack = { stage = STAGE_SIGN_IN },
            )

            STAGE_2FA -> {
                val pending = pendingTwoFactor
                if (pending == null) {
                    LaunchedEffect(Unit) { stage = STAGE_WELCOME }
                } else {
                    TwoFactorChallenge(
                        session = pending.session,
                        info = pending.info,
                        email = pending.email,
                        onVerified = { upgraded ->
                            scope.launch {
                                cloudManager(context)?.completeSignIn(upgraded)
                                LocalAccountStore.register(context.applicationContext, pending.email, pending.password)
                                TrustedDevices.trust(context, pending.email)
                                pendingTwoFactor = null
                                stage = STAGE_PROFILE
                            }
                        },
                        onCancel = {
                            pendingTwoFactor = null
                            stage = STAGE_SIGN_IN
                        },
                    )
                }
            }

            else -> onboardingContent {
                LocalAccountStore.signOut(context)
                stage = STAGE_WELCOME
            }
        }
    }
}

private fun cloudManager(context: android.content.Context): com.rulvix.data.sync.supabase.SupabaseSyncManager? =
    try {
        com.rulvix.data.sync.supabase.SupabaseSyncManager.getInstance(context.applicationContext)
    } catch (_: Throwable) {
        null
    }

/** Password was right, but the account wants a second step before the session is used. */
private class TwoFactorPending(
    val session: com.rulvix.core.sync.supabase.SupabaseSession,
    val info: com.rulvix.core.sync.supabase.SupabaseSecurityInfo,
    val email: String,
    val password: String,
)

private const val GENERIC_AUTH_ERROR = "Something went wrong. Try again."

/** Runs the cloud e-mail sign-up / sign-in. Returns an error message, or null when the user may continue. */
private suspend fun performEmailAuth(
    appCtx: android.content.Context,
    manager: com.rulvix.data.sync.supabase.SupabaseSyncManager,
    isSignUp: Boolean,
    email: String,
    password: String,
    onTwoFactor: (TwoFactorPending) -> Unit,
): String? {
    if (isSignUp) {
        val created = manager.signUpWithEmail(email, password)
        if (created.isSuccess) {
            LocalAccountStore.register(appCtx, email, password)
            return null
        }
        return created.exceptionOrNull()?.message ?: GENERIC_AUTH_ERROR
    }
    val attempt = manager.beginEmailSignIn(email, password)
    val error = attempt.exceptionOrNull()
    if (error != null) {
        val wrongLogin = error !is java.io.IOException && error.message?.startsWith("Incorrect") == true
        if (wrongLogin && LocalAccountStore.hasAccount(appCtx, email) &&
            LocalAccountStore.verifyAndSignIn(appCtx, email, password)
        ) {
            // This account was made on this phone before cloud accounts existed. Move it to the cloud now.
            val moved = manager.signUpWithEmail(email, password)
            if (moved.isSuccess) return null
            LocalAccountStore.signOut(appCtx)
            val msg = moved.exceptionOrNull()?.message.orEmpty()
            return if (msg.startsWith("This email already")) {
                "Incorrect email or password. Use Forgot password to set a new one."
            } else {
                msg.ifBlank { GENERIC_AUTH_ERROR }
            }
        }
        if (error is java.io.IOException && LocalAccountStore.verifyAndSignIn(appCtx, email, password)) return null
        if (wrongLogin) {
            // The server answers "invalid login" both for a wrong password and for an e-mail it has never
            // seen. Try to create the account; if the e-mail already exists, the password was wrong.
            val created = manager.signUpWithEmail(email, password)
            if (created.isSuccess) {
                LocalAccountStore.register(appCtx, email, password)
                return null
            }
            val msg = created.exceptionOrNull()?.message.orEmpty()
            return if (msg.startsWith("This email already")) {
                "Incorrect password. Use Forgot password to set a new one."
            } else {
                msg.ifBlank { error.message ?: GENERIC_AUTH_ERROR }
            }
        }
        return error.message ?: GENERIC_AUTH_ERROR
    }
    val session = attempt.getOrNull() ?: return GENERIC_AUTH_ERROR
    val info = manager.authClient.getSecurityInfo(session.accessToken).getOrNull()
        ?: return "Could not check your security settings. Check your connection and try again."
    if (info.needsSecondStep && !TrustedDevices.isTrusted(appCtx, email)) {
        onTwoFactor(TwoFactorPending(session, info, email, password))
        return null
    }
    manager.completeSignIn(session)
    LocalAccountStore.register(appCtx, email, password)
    return null
}

/**
 * Opens Android's own account chooser filtered to Google accounts. It needs no extra permission and
 * no Google SDK; it only hands back the e-mail of the account the user taps.
 * Callback: (email, failed). `failed` is true when the chooser could not be opened at all.
 */
@Composable
fun rememberGoogleAccountPicker(onResult: (email: String?, failed: Boolean) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && !name.isNullOrBlank()) {
            latest(name, false)
        } else {
            latest(null, false)
        }
    }
    return remember(launcher) {
        {
            try {
                val intent = AccountManager.newChooseAccountIntent(
                    null, null, arrayOf("com.google"), null, null, null, null
                )
                launcher.launch(intent)
            } catch (_: Exception) {
                latest(null, true)
            }
        }
    }
}

@Composable
fun WelcomeScreen(
    posterUrls: List<String>,
    notice: String?,
    googleBusy: Boolean,
    onGoogle: () -> Unit,
    onEmail: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        RotatingPosterWall(
            posterUrls = posterUrls,
            modifier = Modifier.statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x99000000),
                        0.28f to Color.Transparent,
                        0.50f to Color(0xCC000000),
                        0.66f to Color.Black,
                        1f to Color.Black,
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "RULVIX",
                color = NetflixRed,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp,
                modifier = Modifier.fadeUpIn(0),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Movies, series and anime.\nAll in one place.",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fadeUpIn(1),
            )
            if (!notice.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(text = notice, color = Color(0xFFFFB74D), fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(22.dp))
            AuthButton(
                modifier = Modifier.fadeUpIn(2),
                text = "Continue with Google",
                onClick = onGoogle,
                loading = googleBusy,
                container = Color.White,
                contentColor = Color.Black,
                leading = { GoogleLogo(Modifier.size(22.dp)) },
            )
            Spacer(Modifier.height(16.dp))
            OrDivider()
            Spacer(Modifier.height(16.dp))
            AuthButton(
                modifier = Modifier.fadeUpIn(3),
                enabled = !googleBusy,
                text = "Continue with Email",
                onClick = onEmail,
                container = NetflixRed,
                contentColor = Color.White,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "New here? Just continue. We create your account automatically.",
                color = Color(0xFFB3B3B3),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fadeUpIn(4),
            )
        }
    }
}

@Composable
internal fun AuthButton(
    text: String,
    onClick: () -> Unit,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val reduce = LocalReduceMotion.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduce) 0.97f else 1f,
        animationSpec = if (reduce) snap() else spring(dampingRatio = 0.55f, stiffness = 650f),
        label = "authButtonScale",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) container else container.copy(alpha = 0.5f))
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = {
                    try {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    } catch (_: Throwable) {
                    }
                    onClick()
                },
            )
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = contentColor,
                strokeWidth = 2.dp,
            )
        } else {
            if (leading != null) {
                leading()
                Spacer(Modifier.size(10.dp))
            }
            Text(text = text, color = contentColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Netflix-style sign in / create account page (black page, grey fields, red button). */
@Composable
fun NetflixAuthScreen(
    isSignUp: Boolean,
    initialEmail: String,
    notice: String?,
    cloud: Boolean,
    onSubmit: suspend (email: String, password: String) -> String?,
    onSuccess: () -> Unit,
    onSwitchMode: (email: String) -> Unit,
    onForgot: (email: String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var email by rememberSaveable(initialEmail) { mutableStateOf(initialEmail) }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }

    fun submit() {
        if (busy) return
        val e = email.trim()
        emailError = if (android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) null else "Enter a valid email address."
        passwordError = when {
            password.isEmpty() -> "Enter your password."
            isSignUp && password.length < 6 -> "Use at least 6 characters."
            else -> null
        }
        confirmError = if (isSignUp && confirm != password) "Passwords don't match." else null
        if (emailError != null || passwordError != null || confirmError != null) return
        busy = true
        scope.launch {
            val error = try { onSubmit(e, password) } catch (t: Exception) { t.message ?: "Something went wrong. Try again." }
            busy = false
            if (error == null) onSuccess() else passwordError = error
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(Modifier.size(4.dp))
            Text("RULVIX", color = NetflixRed, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = if (isSignUp) "Create your account" else "Continue with email",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fadeUpIn(0),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isSignUp) {
                "Use your email and a password. Your profiles, PINs and watch history are saved to your account so they follow you."
            } else {
                "Enter your email and password. New email? We create your account automatically."
            },
            color = Color(0xFFB3B3B3),
            fontSize = 14.sp,
            modifier = Modifier.fadeUpIn(1),
        )
        if (!notice.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(text = notice, color = Color(0xFFFFB74D), fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))

        AuthField(
            value = email,
            onValueChange = { email = it; emailError = null },
            label = "Email",
            error = emailError,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(14.dp))
        AuthField(
            value = password,
            onValueChange = { password = it; passwordError = null },
            label = "Password",
            error = passwordError,
            keyboardType = KeyboardType.Password,
            imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailing = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        tint = Color(0xFFB3B3B3),
                    )
                }
            },
            onDone = { if (!isSignUp) submit() },
        )
        if (isSignUp) {
            Spacer(Modifier.height(14.dp))
            AuthField(
                value = confirm,
                onValueChange = { confirm = it; confirmError = null },
                label = "Confirm password",
                error = confirmError,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                onDone = { submit() },
            )
        }
        Spacer(Modifier.height(24.dp))
        AuthButton(
            text = if (isSignUp) "Continue" else "Sign In",
            loading = busy,
            onClick = { submit() },
            container = NetflixRed,
            contentColor = Color.White,
            enabled = !busy,
        )
        if (!isSignUp) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Need help?",
                color = Color(0xFFB3B3B3),
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(role = Role.Button) { showHelp = true }
                    .padding(8.dp),
            )
        }
        Spacer(Modifier.height(28.dp))
        Row(modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(
                text = if (isSignUp) "Already have an account? " else "New to Rulvix? ",
                color = Color(0xFF8C8C8C),
                fontSize = 15.sp,
            )
            Text(
                text = if (isSignUp) "Sign in." else "Sign up now.",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(role = Role.Button) { onSwitchMode(email.trim()) },
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (cloud) "Your account is stored securely in the cloud. Your password is never saved as plain text." else "Your account is saved only on this phone. Your password is stored as a hash, never as plain text.",
            color = Color(0xFF6E6E6E),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            containerColor = Color(0xFF1C1C1C),
            title = { Text("Forgot your password?", color = Color.White) },
            text = {
                Text(
                    "This account lives only on this phone, so there is no email reset. " +
                        "You can remove the saved account and create it again with a new password.",
                    color = Color(0xFFD0D0D0),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showHelp = false
                    onForgot(email.trim())
                }) { Text("Reset account", color = NetflixRed) }
            },
            dismissButton = {
                TextButton(onClick = { showHelp = false }) { Text("Cancel", color = Color.White) }
            },
        )
    }
}

@Composable
internal fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    onDone: (() -> Unit)? = null,
) {
    val reduce = LocalReduceMotion.current
    val shake = remember { Animatable(0f) }
    LaunchedEffect(error) {
        if (error != null && !reduce) {
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 300
                    0f at 0
                    -14f at 50
                    12f at 110
                    -8f at 170
                    4f at 230
                    0f at 300
                },
            )
        }
    }
    Column(modifier = Modifier.graphicsLayer { translationX = shake.value }) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onDone = { onDone?.invoke() }
            ),
            trailingIcon = trailing,
            isError = error != null,
            shape = RoundedCornerShape(6.dp),
            colors = TextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = FieldGrey,
                unfocusedContainerColor = FieldGrey,
                errorContainerColor = FieldGrey,
                cursorColor = Color.White,
                focusedIndicatorColor = Color.White,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = NetflixRed,
                focusedLabelColor = Color(0xFFB3B3B3),
                unfocusedLabelColor = Color(0xFF8C8C8C),
                errorLabelColor = Color(0xFFB3B3B3),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Spacer(Modifier.height(4.dp))
            Text(text = error, color = NetflixRed, fontSize = 12.sp)
        }
    }
}
