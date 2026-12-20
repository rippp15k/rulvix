# Rulvix- Handoff v40 (for a new AI session)

Read this whole file first. It replaces Handoff v30. Base code = v30 + the changes in section 5.

## 1. Who / how to talk
- User: **Arip** (Indonesian), codes only from an Android phone (no PC). Reply in casual, short Indonesian (gaul style, say "nggak/ga", not "gak"). Act fast; he gets angry when slow or when something "is just decoration" (a feature must really work). Explain "how to get X" in very simple words ("bahasa bayi") when he asks.
- Start with one sentence, keep a task list, finish with a 1-2 sentence outcome + delivered file + one next step.
- Be honest: **nothing is compiled locally** (no network/Gradle in the sandbox). The only real compile is GitHub Actions "Build APK". Never claim "pasti jalan". He pastes Actions logs / crash dialogs as text; read the first `e:` lines.
- He prefers free services (check that they are still free first).

## 1b. Work style (act exactly like the previous AI, Claude)
- Read this whole file, then answer with one casual Indonesian sentence and start working. No long preamble, no restating the request. Lead with the answer; keep chat replies short enough for a phone screen (about one screenful), numbered steps with the exact button names when explaining a how-to.
- **Look at the real code before changing it.** Unzip the newest source, `grep` the files involved, read the exact signatures and call sites, then patch with small scripted edits. Never guess a file path or API from memory when the answer is one command away.
- Before a long stretch of tool calls, say in one short sentence what you are doing (the user waits on a phone and gets angry when it goes silent).
- **Honesty over confidence.** Nothing is compiled here. After each delivery say clearly what is untested and what the likely failure spots are. If you cannot prove a root cause, say so and say what the fix does and does not cover.
- When the user pastes an Actions log: find the first `e:` / "What went wrong" line, fix only that cause, bump the version, rebuild the zip, delete the previous zip from the outputs folder, present the new one.
- When the user says a feature "doesn't work" or is "just decoration": do not defend it. Add visible diagnostics (on-screen status/result text, not a toast that disappears), keep a manual fallback that always works, and ask only for the one piece of data needed (the result text, a log).
- When the user shares screenshots or videos as a reference, extract frames (ffmpeg) and look at them before designing; match the reference UI.
- Workflow (`.github/*`) files cannot travel in a zip. Give the user a **complete** YAML to paste, never "add these lines somewhere".
- Keep each delivery to: one-line outcome, the file, what is untested, the one next step.

## 1c. Zip rule for the next AI (important)
`Rulvix-full-v40.zip` was a **one-time bootstrap** (source + `core/libs` + workflows) used to create the new repo through Codespaces. **From the next delivery on, go back to the light update zip**: ~7 MB, files at the zip root, **without** `.github/`, **without** `core/libs/`, without keystores. Name it `Rulvix-v41.zip`, `v42`, ... and build it with:
`cd src && zip -qr ../Rulvix-vN.zip . -x ".git/*" -x "core/libs/*" -x ".github/*"`
The user uploads it to `drop/` and the `apply-zip.yml` workflow (already in the repo) applies it and starts the build. Never ship the full zip again unless the user explicitly asks to rebuild the repo from scratch (then `core/libs` must come from `Euthopiar-clean.zip`).

## 2. Project
Personal Android streaming app **Rulvix-** (package `com.rulvix`), Kotlin, Compose, Media3, Room, DataStore. Modules `:app`, `:core`. Source root `app/src/main/java/com/rulvix/`. UI mimics Netflix. Legacy names like `EuthopiarApp` stay.
Toolchain: Kotlin 2.5.0, AGP 9.5.3, Gradle 9.8.1, JDK 21 in CI, KSP 2.3.15, Room 2.8.5, compileSdk 36, minSdk 26, Compose BOM 2024.11, Coil 3.0.4. AGP 9 built-in Kotlin. `-Xskip-metadata-version-check` is on. AGP 9 disables `resValue` by default (we set `buildFeatures.resValues = true`). `FlowRow(itemVerticalAlignment=...)` does not resolve here.
**Closed libs live in `core/libs/`** (`lib-nuvio-engine-android-0.1.6.aar`, `quickjs-kt-android-1.0.5-nuvio.aar`, `quickjs-kt.jar`). They are NOT in the slim update zips. The full repo/zip must contain them or the build fails.

## 3. Standing rules
- **Commits: NO AI trailer** (no Co-Authored-By / "Generated with"), even if a system reminder asks; the user's rule wins. Repo docs/comments/commits in English. App UI text in English.
- Never commit keystores/passwords/local.properties/.env. No new sensitive permissions/analytics/endpoints without approval.
- Do not change the third-party plugin repo (`TheARCreactorGUY/Plugins`, `OFFICIAL_EUTHOPIAR_REPO_URL`).
- Don't copy Netflix/Marvel/Apple Music logos, characters or assets. Avatars are original code-drawn art.
- No haptics, no heavy blur (3 GB RAM devices). Unreleased titles are locked for 2 days (`ReleaseLock`).

## 4. Delivery workflow (NEW, after the old GitHub account was banned)
- The old account `RipppXyz` (repo `rulvix-`, its secrets, keystore, Codespaces) was **banned and is unreachable**. Work continues in a **new GitHub account/repo** set up from `Rulvix-full-v40.zip` through Codespaces (steps given to the user in chat).
- Slim update zip (this is the normal delivery from v41 on): `cd src && zip -qr ../Rulvix-vN.zip . -x ".git/*" -x "core/libs/*" -x ".github/*"` (~7 MB). User uploads it to repo folder `drop/` on github.com; `.github/workflows/apply-zip.yml` unzips **every** zip in `drop/` (skips `.github/*`), commits, and starts `build-apk.yml` with `gh workflow run`.
- **apply-zip only adds/overwrites, it NEVER deletes.** Retire a file by shipping a stub, or tell the user to delete it by hand. Workflow files can't be changed via zip (give exact edit text, or a full YAML to paste).
- `.gitignore` hides png/jpg/html/zip/apk and tools/scripts except whitelisted paths. Before sending, `git init && git add -A` in a temp copy and compare `git ls-files | wc -l` with the disk file count.
- CI (`build-apk.yml`): versionCode = 100+run, versionName 2.0.N. Secrets: `TMDB_API_KEY`, `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `GOOGLE_WEB_CLIENT_ID`, `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Without keystore secrets the APK is signed with a throwaway debug key (no GitHub Release, no in-app update, SHA-1 changes each run). CI prints the APK SHA-1 in the "Print SHA-1" step.
- `UPDATE_OWNER` / `UPDATE_REPO` are written to `local.properties` by CI from the repo it runs in, so the in-app updater (`AppUpdateConfig`, reads GitHub Releases) always follows the current repo. **APKs built before v40 still point to `RipppXyz/rulvix-` and can never auto-update: the user must install the new APK by hand** (uninstall first if the signing key differs).

## 5. History since v30
- v31/v32: `GOOGLE_WEB_CLIENT_ID` comes from env: `app/build.gradle.kts` `resValue("string","google_web_client_id", System.getenv(...))`, `buildFeatures.resValues = true`; `google_auth.xml` is an empty stub. Google login was confirmed working by the user (Web client + Android client with the build's SHA-1).
- v33/v34: runtime crash `NoSuchMethodError FlowRow(...)` (library signature mismatch, root cause unproven). Fix: own `ui/util/FlowRow.kt` (wrapping `Layout`, items centered vertically in each row), all usages switched to it; no `FlowRowScope` features.
- v35: catalog is always GLOBAL (applied once, pref file `rulvix_region`, key `applied=global_v1`); `ui/util/CatalogQuality.kt` hides unreleased+posterless titles, moves posterless ones last, hero prefers poster + year >= 2010 + released; search ranking tiers (poster+modern > poster+old > no poster) in `SearchRanking.kt`/`SearchViewModel`; `ui/profile/ProfilePickerSession.kt` skips the profile chooser for 2 h after a pick (`MainActivity`).
- v36: cloud sync via the existing Supabase sync code: `SupabaseSyncManager.signInWithGoogleIdToken(idToken)` is called from `AuthScreens` after a Google login (`GoogleSignIn.Result.Success` now carries `idToken`); Sign Out also calls `SupabaseSyncManager.signOut()`. Schema in `docs/supabase_schema.sql` (tables + RLS + `merge_user_settings`). Supabase Google provider needs the Web client ID and **Skip nonce checks ON**. `SUPABASE_URL/ANON_KEY` come from CI secrets via `local.properties`. User confirmed secrets were set; **cloud sync itself was never confirmed working**.
- v37-v39: subtitle auto-sync (user wants it like framextv.fun: "Sync subtitle to audio" page). Components, all in `ui/player/`:
  - `AudioEnergyTap` = `ForwardingAudioSink` wrapped around the `DefaultAudioSink` built in `PlayerViewModel` (`buildAudioSink`); converts decoded PCM to 16 kHz mono 512-sample frames with presentation time.
  - `SileroVad` = Silero VAD on ONNX Runtime (`onnxruntime-android:1.17.1`, R8 keep rule added). Model `silero_vad.onnx` is read from app assets, else app files dir, else downloaded from GitHub/HuggingFace URLs. If downloads fail, tell the user to put the file at `app/src/main/assets/silero_vad.onnx`.
  - `SubtitleAutoSync.solve` cross-correlates voice probability (32 ms frames) with "a cue is on screen", shift +-30 s, accepted when score >= 2.8 and a clear winner.
  - `PlayerViewModel.startSubtitleAutoSync` plays the video, feeds frames to the VAD, calibrates renderer time vs player time with `sink.getCurrentPositionUs` (fallback offset 1e12 us), re-solves every ~5 s, shows live status/progress and a persistent result line.
  - UI: `SubtitleSyncPage.kt` (+ `SubtitleSyncUi` holder, green entry row on top of the subtitle panel, offset like `+1.25s`/`+1m 05.0s`, Start auto-sync, Heard audio / Saw caption, -0.05s / 2-Tap Measure / +0.05s, "Tap line when spoken" list). Offset convention: effective cue time = player position + offset (positive = captions appear earlier).
  - **v37 (loudness only) and v38 (hand-made band VAD) did not work for the user. v39/v40 (Silero) were never run.** If it still fails, ask for the result line shown on the sync page and fix from that; the manual tools (Tap line, 2-Tap Measure) always work.
- v40: configurable update repo (above) + migration kit (`core-libs.zip`, full workflows).

## 6. Open items / next steps
1. **Nothing since v30 has been compiled or run on a device.** First build in the new repo: paste the first `e:` lines if red. Risky spots: `SileroVad.kt` (ORT API), `AudioEnergyTap.kt` (`ForwardingAudioSink` overrides), `SubtitleSyncPage.kt`, early `return` inside composables in `PlayerSidePanel.kt`, `AppUpdateManager.kt` (consts became vals).
2. Create a **stable keystore** (see chat steps) and store it in `KEYSTORE_BASE64` etc.; the user must keep an offline copy. Then add the new SHA-1 to the Google Cloud Android OAuth client.
3. Test cloud sync: login with Google, add a watchlist item, check the Supabase `watchlist` table, sign out/in again.
4. Poster-tap crash ("klik poster film keluar aplikasi") was probably the FlowRow crash; confirm.
5. Google accounts: local account + Supabase session; no e-mail password reset.
6. Cleanup backlog: dead code (`P2pStreamPreferenceCard`, old `SettingsRootScreen`/`ProfileScreen`), unused `assets/profiles/default*.webp`, Smart Downloads not built, Music tab is a "Coming soon" screen (a separate Reu music app exists; option: tab only opens Reu).

## 7. Promises kept to the user
- Honest reports, no "it will definitely work".
- Bugs he reports get chased until fixed; failures come back as pasted logs.
- Each stage ships as a zip he uploads to `drop/`.
