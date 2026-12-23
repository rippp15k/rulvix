# CLAUDE.md

Guidance for AI coding assistants working on Rulvix-.

## Project

Android media app (Kotlin, Jetpack Compose, Media3 ExoPlayer, Room, DataStore). Modules: `:app`, `:core`.
Package/applicationId: `com.rulvix`. Display name: **Rulvix-**. Header wordmark intentionally stays "REU".
Legacy class names such as `EuthopiarApp` are intentionally kept; do not mass-rename them.

## Working agreements

- The maintainer is called Arip and prefers short, direct, casual Indonesian in chat; repository content (docs, comments, commit messages) is **English**.
- Prefer free services and check that they are still free before suggesting a provider.
- Do not claim code works unless it was compiled. The sandbox usually has no Gradle network access, so the only real compile is GitHub Actions. Say plainly what is untested.
- Make small edits and verify statically (balanced braces, `grep` for leftover symbols, valid XML/YAML).
- **Commits: no AI attribution trailers** (no `Co-Authored-By`, no "Generated with ..."). The maintainer asked for this explicitly.
- Never add sensitive permissions, analytics SDKs or new third-party endpoints without approval.
- Never change the plugin source repository (third-party, `OFFICIAL_EUTHOPIAR_REPO_URL`).

## Build and release

- CI: `.github/workflows/build-apk.yml` (push to `main` or manual). Version = `2.0.<run number>`, `versionCode = 100 + run number`.
- Releases are published only if signing secrets exist; the in-app updater reads the releases of the repository CI runs in (`UPDATE_OWNER` / `UPDATE_REPO` are written to `local.properties` by CI; currently `rippp15k/rulvix`).
- Required secret: `TMDB_API_KEY`. Optional (needed for updates): `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
- When delivering zips, put files at the zip root and compare `git ls-files` against files on disk (`.gitignore` hides png/jpg/html/zip/apk outside whitelisted folders).

## Feature rules

- Unreleased titles are locked (`ReleaseLock`): playable only 2 days after the release date. Enforce in every play path.
- No haptic feedback (global no-op in `Theme.kt`) and no heavy blur: target devices have 3 GB RAM.
- The launch animation must ignore reduce-motion / animator-scale settings so it always plays.
- Plugin auto-sync runs once per app `versionCode`; manual sync stays available.
- The details screen has no "Play on TV" button.

## Known gaps / ideas

- Home hero card, search page and details layout are not pixel-matched to the reference app yet.
- A toggle for plugin auto-sync in Settings.
- Removing unused gift/supporter assets (`app/src/main/assets/profiles`) must be done carefully (`PixelArtCatalog`).

## Entry flow and theme (v29)

- First launch: `ui/auth/AuthFlowHost` -> Welcome (poster wall + "Continue with Google" / "Continue as Guest") -> Sign in / Create account (Google path only) -> existing profile + customize onboarding.
- "Google" = Android account chooser (`AccountManager.newChooseAccountIntent`, Google accounts only). No OAuth, no token, no new SDK. Accounts live only on the phone (`LocalAccountStore`, PBKDF2 hash).
- Guest has no e-mail and no password.
- Profile icons are 24 original square smileys drawn in code (`ui/profile/NetflixAvatars.kt`, ids `nf01..nf24`); old `default1..8` ids map to `nf01..nf08`.
- Theme accent is Netflix red (`Accent`, `GoldAccent` and Material `primary`/`secondary`).
- `CrashReporter` stores the last uncaught crash in `files/last_crash.txt` and shows it once with a Copy button on the next launch.
- The Music tab is back to a plain "Coming soon" screen; all music engine work is on hold.

## Google Sign-In and Sign Out (v30)

- Real Google Sign-In uses Credential Manager (`ui/auth/GoogleSignIn.kt`). It needs the OAuth **Web** client ID in `app/src/main/res/values/google_auth.xml`; if it is empty the app falls back to the phone's account picker.
- Google Cloud also needs an **Android** OAuth client (package `com.rulvix` + SHA-1 of the signing key CI uses).
- Sign Out lives at the bottom of the Profile sheet (`ProfileSheet.kt`); it sets `LocalAccountStore.signedOut`, which makes `AppNavHost` show the Welcome flow again without redoing profile creation.

## E-mail accounts, PIN effect, reduce motion (v42)

- E-mail + password accounts use Supabase Auth (`SupabaseAuthClient.signInWithPassword/signUpWithPassword`, wrapped by `SupabaseSyncManager.signInWithEmail/signUpWithEmail`). Supabase must have **Confirm email OFF**. A salted PBKDF2 hash is also kept locally so sign-in works offline. Password reset by e-mail is not available (needs custom SMTP).
- Profiles (including `pinHash`) already sync through `SupabaseSyncManager`, so PINs follow the account.
- `SignOutSection` (`ui/auth/SignOutUi.kt`) is shown at the bottom of App Settings and on the profile chooser.
- `DetroitProfileUnlockDialog` runs the PIN sequence from `ui/profile/PinOtpEffects.kt` (ENTER -> SCATTER -> VERIFY -> SUCCESS). With *Reduce motion* ON it unlocks immediately.
- *Reduce motion* lives in Settings > Appearance, default OFF (`PreferencesRepository.reduceMotion`, provided as `LocalReduceMotion`).

## Account security (v43)

- Welcome page order: Google, OR divider, Email, Guest. A successful Google sign-in with a cloud session skips the local password step.
- Old phone-only accounts are migrated to Supabase on the first correct sign-in (`performEmailAuth` in `AuthScreens.kt`).
- Password reset (`AccountRecoveryFlows.kt`): Google (same e-mail, then `PUT /auth/v1/user`) or e-mail code (`/auth/v1/recover` then verify type `recovery`).
- 2FA: TOTP uses Supabase MFA (`/auth/v1/factors`); e-mail code uses `/auth/v1/otp` and the `email_2fa` user-metadata flag. Both are enforced client-side after the password step (`TwoFactorChallenge`). Passkeys are not implemented.
- `OtpCodeEntry` reuses `PinOtpStage` (6 boxes) so code entry has the same animation as the PIN.
- E-mail setup, templates and logo: `docs/EMAIL_SETUP.md`, `docs/email-templates/`. The launcher icon and e-mail logo come from the red "R" artwork; in-app logos were left unchanged on purpose.

## Search retry, smaller launcher R, e-mail code format (v44)

- First search after launch could show "no results" because the first TMDB request failed on a cold connection and an empty list was treated as final. Now `ProviderRepository.launchTmdbGlobalSearch` tries twice (3.5 s, then 6 s) and `SearchViewModel.launchGlobalSearch` re-runs the whole search once (skeleton stays visible) before showing `Empty` or `Error`.
- Launcher icon R is smaller: about 38% of the adaptive canvas height (55% on legacy/round/Play Store icons), centered. Generated from the red R artwork; the monochrome icon is a solid silhouette. E-mail logo and in-app logos unchanged.
- E-mail templates: code appears once, as plain text in "Your Rulvix verification code is 123456" (no hidden preheader, no spaced-out code box) to help Gmail show its "Copy code" shortcut. Re-paste both templates into Supabase after updating.

## Live search, 2 hour PIN, 2FA on new devices (v45)

- Search runs on every keystroke (2+ letters): `SearchViewModel.onQueryChange` shows local matches at once, then a 120 ms debounced TMDB/plugin search. The previous job is cancelled and `TmdbBridge.searchMulti` aborts its HTTP call (`awaitCancellable`). Live mode skips typo correction and keeps local matches if the network is empty; pressing Search still runs the full search with correction. Erasing the field returns to the landing page.
- Poster tiles in search results fade/rise/scale in with a short stagger and use `pressable` (press scale). Honors Reduce Motion.
- PIN: a correct PIN is remembered for 2 hours per profile, also across app restarts (`ProfileManager.unlockTimes`, pref `profile_unlock_times`, `UNLOCK_WINDOW_MS`). `AppNavHost` calls `expireUnlocks()` every minute. Switching profiles no longer re-locks the previous one. Sign Out clears all unlocks (`lockAllProfiles`).
- 2FA only on a new device: `ui/auth/TrustedDevices.kt` stores, per account e-mail and only on this phone, that 2FA was passed. `performEmailAuth` skips the second step for trusted accounts; passing 2FA or changing 2FA in Security marks the phone trusted. New install / cleared data / other phone = challenged again.

## Account switching and guarded PIN changes (v46)

- Bug "every Google account shows the same data": local profiles, PINs, history and My List stayed on the phone and were merged into whichever account signed in next. `SupabaseSyncManager.prepareAccountOwner` now remembers the owning cloud user id (pref `cloud_account_owner`). When a DIFFERENT account signs in, local history/My List/profiles are wiped (`deleteEverything()`, `ProfileManager.resetForAccountSwitch()`) and restored from that account's cloud data without merging. First sign-in with no previous owner still merges guest data.
- `ui/profile/PinSecurityFlow.kt`: one flow for setting, changing and removing a profile PIN, used by the profile studio sheet and the profile chooser editor. Change/Remove on a profile that has a PIN: current PIN -> 2FA code (only when the account has 2FA on; checked live with `SupabaseSyncManager.currentSession()`) -> new PIN (change only) -> animated "PIN set / updated / removed" check (`PinDoneDialog`). Setting the first PIN needs no gate. Nothing is stored until the flow ends. The studio sheet caption shows "Tap Save to apply it" while a PIN change is pending.

## Live PIN state and auth polish (v47)

- Profile editor (`ProfileChooserScreen`) read the profile it was opened with, so "Profile lock" kept saying "Add a 4-digit PIN" after a PIN was set and a later Save could write the old PIN back. It now reads the live profile from `ProfileManager.profiles` (`liveTarget`).
- New `ui/auth/AuthKit.kt`: `fadeUpIn(index)` (staggered fade/rise entrance), `ShinyText` (sweeping highlight, used for "PIN set"), `AuthMethodTile` (icon badge + title + hint + chevron), `GhostPillButton`, `maskEmail`. All honor Reduce Motion. Used on Welcome, the OTP screen, the 2FA screen and the PIN confirmation.
- 2FA screen: the "Email me a code instead" text link is now a method tile under "OTHER WAYS TO VERIFY", the code view switches with a fade/slide (`AnimatedContent`), and the e-mail is masked in hints. "Paste code" / "Resend code" are pill buttons with icons.
- Design rule going forward: every tappable thing gets a press response (scale ~0.95-0.98 spring), every screen enters with a short stagger, no effect longer than ~400 ms, nothing loops except while something is loading or confirming.

## Login rework: no guest, auto-create, safe account switch (v48)

- Guest mode is gone from the Welcome page. Google or e-mail only. A new e-mail creates the account automatically: `performEmailAuth` signs in, and when the server says "invalid login" it tries sign-up; "already registered" then means the password was wrong. Google creates the account on first use. Old guest installs keep working until they sign out.
- Google button uses the real multicolor G (`GoogleLogo` in `AuthKit.kt`, vector). The silent "phone account picker" fallback was removed: if Google fails, the Welcome page shows the real reason and offers e-mail. Google needs: Web client ID in the app, an Android OAuth client with the SHA-1 of the signing key, and the Google provider enabled in Supabase with the same client.
- v46 wiped local data on account switch and lost unsynced data. Now `SupabaseSyncManager.prepareAccountOwner` first copies the database and profile list to `files/account_backups` (keeps the 6 newest files) and wipes only if that worked. Sign Out pushes pending changes first (8 s limit) and shows a spinner.
- Sign-in now waits (max 10 s) for the first cloud restore so profiles and history are on the phone when the app opens. If no profile exists afterwards, setup is offered (`AppNavHost` signed-out branch, plus a 5 s safety net when `firstRunCompleted` is true but the profile list is empty).
- Haptics rule changed: short vibration is allowed and wanted on risky or confirming actions (Sign Out button and confirm, PIN confirmation, `AuthButton` taps). Still no haptics for scrolling or decoration.

## Build fix and ghost "Guest" profile (v49)

- v48 failed to compile: `drawscope.scale` was called fully qualified in `AuthKit.kt`. It is now imported.
- With an empty local profile list, `buildLocalCloudProfiles` invented a `default_user` profile and pushed it, which could overwrite the account's real cloud profile. It now pushes nothing.
- Editing the stand-in "Guest" silently did nothing; `updateProfile` now creates a real profile when the list is empty. `mergeRemoteProfiles` no longer crashes when every cloud row is deleted.
- Account switch also clears synced/deleted profile ids and the sync cursor. On launch with no profile, a full cloud restore is tried before profile setup is offered.

## v50: account switching and sign-in
- Each account keeps one local backup (`files/account_backups/db_<userId>.db` + `profiles_<userId>.json`). Switching accounts backs up, wipes, then restores the incoming account's backup before the cloud merge. Never prune other accounts' backups or overwrite one with an empty profile list. If the backup fails, do not wipe.
- Google button shows a spinner while signing in. A restored "signed in" stage is reset when signed out (was a black screen).

## v51: sign out, haptics, press feedback
- Sign out only through `AppSignOut.start` / `SignOutDialog` (own scope, hard time limits, not dismissable while running). Do not call `SupabaseSyncManager.signOut` from a screen.
- Haptics are enabled again (user request). This replaces any earlier "no haptics" rule.
- Default press feedback lives in `ui/theme/PressIndication.kt`, provided in `Theme.kt`.

## v52: search results
- `collapseDuplicates` (in `ui/search/SearchRanking.kt`) shows each title once and hides extras such as "World Premiere" when the title itself is listed.
- Words of four letters or fewer must match exactly in typo matching ("ejen" no longer matches "Ebenezer").
- The fallback row under an empty result is "Popular Right Now", not "Top Results".

## v53: sign out from the cold-start chooser
- `ProfilePickerOverlay` in `MainActivity` sits above `AppNavHost`; it must stay hidden while signed out, or it covers the Welcome page.
