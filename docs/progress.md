# Kian Quiz — Implementation Progress

## Environment (verified on host)
- Termux aarch64, JDK 21.0.12, Python 3.14.8, adb present, **no device or emulator attached/authorized**.
- SDK: platforms android-35/36, build-tools 35.0.0/36.0.0 at `/data/data/com.termux/files/home/android-sdk`
- aapt2: machine-local Termux ARM64 binary via Gradle property override; nothing copied into the project.

## Version tuple
Gradle 8.13 / AGP 8.8.0 / Kotlin 2.0.21 / KSP 2.0.21-1.0.28 / Room 2.6.1 / Compose BOM 2024.12.01 /
compileSdk 36 / targetSdk 36 / minSdk 26 / JVM target 17.

## Phase status

### Phase 0 — Prove the build and device path: **build verified, device unverified**
- Scaffold, wrapper, catalog, manifest, RTL smoke screen, README, docs written.
- `:app:assembleDebug` PASSED through gradle-run (artifact `app/build/outputs/apk/debug/app-debug.apk`).
- Merged manifest permissions (aapt2 dump): no INTERNET, no storage permission.
- **Blocker:** `adb devices` is empty, no emulator/system image exists, and 127.0.0.1:5555 refuses.
  Install/launch and RTL on-device smoke were NOT verified.

### Phase 1 — Local profiles and durable storage: **implemented; device tests unrun**
- Room v1 schema with profile-scoped rows, foreign keys, unique `(profileId, displayedNumber)`.
- Active-profile pointer and settings in Room; transactional delete (last profile replaced atomically,
  active pointer moved in the same transaction).
- Instrumented `ProfileIsolationTest` and `ProfileReopen-style` checks written; **not executed** (no device).

### Phase 2 — Import JSON and bank management: **implemented; device tests unrun**
- Strict data-only `QuestionImportCodec` (BOM, limits, field validation, deterministic ID planning).
- Append-only transactional import pinned to the destination profile with revalidation at commit.
- One durable undo slot per profile for append/topic deletion/clear; restores internal IDs and review data.
- `QuestionImportCodecTest` passes on JVM; `QuestionBankTransactionTest` compiles but is **not executed**.

### Phase 3 — Learning, passes, filters, resume: **implemented; device tests unrun**
- Pure `QuestionFilter`/`StudyOrdering` with all status filters, AND groups, digit normalization,
  smart tie-breaks and persisted shuffle.
- Study screen: pass selector/add/remove/reset, search, filters, sorting, paging, progress,
  per-pass badges with wrong>flag>correct>unset priority, strike, flag, notes, correction,
  safe explanation rendering, resume-last-question with filter clearing.
- `QuestionFilterTest`/`StudyOrderingTest` pass on JVM. Compose/Room study flow tests are **not executed**.

### Phase 4 — Blind exams, timer, scoring: **implemented; device tests unrun**
- Frozen scope/pass/duration at start; one draft per profile; selections persisted on tap.
- Deadline-anchored timer with monotonic clock and wall-clock cross-boot fallback, pause/resume,
  one-shot expiry notice, no foreground service.
- Single-transaction grading updates only answered entries, stores the result, and deletes the draft.
- `ExamRulesTest` covers scoring examples (33.3/22.2), wrong-only negative, unanswered denominator,
  pause/reboot/clamp. Device resume/force-stop/semantics checks are **not executed**.

### Phase 5 — Backups, legacy restore, printing: **implemented; device/PDF checks unrun**
- Full backup envelope (format/version/limits/validation), restore as independent remapped copies,
  active profile unchanged, drafts restored paused.
- Legacy browser JSON restore: preview of matched/missing/invalid references, explicit replacement,
  recomputed correctness, clamped settings, legacy exams never resumed.
- A4 RTL print adapter with page splitting and optional answer key/explanations/corrections/notes
  (notes default off with confirmation).
- `BackupCodecTest`/`LegacyBackupCodecTest` pass on JVM. **Printing to PDF was not inspected** (no device).

### Phase 6 — Standalone HTML export: **implemented; browser checks unrun**
- Export-only template in assets; Telegram/bank-manager/JS-evaluation screens removed;
  inert JSON block with escaped payload and unique storage key per file.
- `StandaloneHtmlExportTest` passes on JVM. **Browser verification was not performed.**

### Phase 7 — Installable APK and handoff: **partial; blocked on device**
- Debug APK assembles; README documents commands, schema, caveats.
- `:app:testDebugUnitTest` = 66 tests, 0 failures. `:app:lintDebug` result recorded below.
- **Blocked, not verified:** install/launch, connected tests, A4 PDF output, TalkBack/focus/large-text,
  airplane-mode run, min-API emulator, 600-question scrolling, update-in-place.

## Test record
- `:app:testDebugUnitTest` PASSED (66 tests, 0 failures) after the final escaping fix.
- `:app:compileDebugAndroidTestKotlin` PASSED (instrumentation code compiles; **tests not run**).
- `:app:lintDebug` PASSED after removing an API-27-only theme attribute (see final log).
- `:app:assembleDebug` PASSED; APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Unresolved blockers
1. No adb device/emulator: all device-bound acceptance checks and `connectedDebugAndroidTest` are held.
2. No browser available for standalone HTML export verification.
3. Print output (Save as PDF) cannot be generated or visually inspected without a device.

## Post-handoff fix
- **Startup crash:** `MainActivity` cast `application` to `KianQuizApp` but the manifest lacked `android:name=".KianQuizApp"`. Fixed by declaring the Application class. Rebuilt APK successfully; device launch still unverified (no adb device).

## UI polish after first on-device look
- Bank header: in-screen duplicate title removed; header is now the first item of the question list so it scrolls away; topic/count chips are single-line in a horizontally scrollable row; import/undo actions use a FlowRow so labels are never clipped; the old 500px-tall wrapped topic chip is gone.
- Study header: pass selector, progress, search, sort chips, pagination and print are now the first item of the LazyColumn (scrolls away); pass selector and sort row scroll horizontally instead of squeezing.
- `CountChip` text is single-line with ellipsis.
- Re-validated: `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` PASSED (gradle-run workflow 78a1c4c70b24fb792dcf0e47718322a2).

## Multi-file JSON import
- The bank import picker now uses `OpenMultipleDocuments`; one or many JSON files are read as input data.
- `QuestionImportCodec.parseFiles` aggregates all selected files; any invalid file rejects the whole batch (zero rows), matching the transactional import. Combined items are capped at 20,000 and total read bytes are bounded.
- IDs are planned across the combined batch, so duplicate/missing IDs inside or between files are reassigned deterministically.
- Preview lists all selected file names plus combined counts/topics/reassignment count.
- `:app:testDebugUnitTest` PASSED with the new multi-file tests (68 tests total).

## Topic filter menu (scrollable list + ordering)
- A shared `TopicFilterList` now backs both the study filter dialog and the exam setup: a vertical, scrollable list with per-topic counts and multi-select, so no topic is clipped by the container (the old FlowRow inside the non-scrolling study dialog hid the tail).
- Ordering modes: **auto** by the time each topic first entered the bank (earliest `createdAt` of its questions) and **manual** with up/down reordering. The mode and manual order persist per profile in `profile_settings`.
- Room schema moved to **v2** with `topicSortMode`/`topicOrder` columns and an explicit `MIGRATION_1_2` (no destructive fallback); `app/schemas/.../2.json` is exported. Topic order/mode also round-trip through native backups as optional fields, so older backups stay valid.
- The bank "delete a topic" dialog is scrollable as well.
- `TopicOrderingTest` added. Re-validated: `:app:testDebugUnitTest` PASSED (74 tests, 0 failures); `:app:lintDebug :app:assembleDebug` PASSED (gradle-run workflow 8f7b2cbb6658c91258b62dad52fc26bf).
- **Not verified:** on-device visual/RTL scrolling, and the v1→v2 migration on an existing install (no adb device attached).
- `:app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` PASSED again after the final UI edits (workflow 1d6beaac8a1afe22a86ee6940587a392); instrumentation tests still cannot run without a device.


## Repository, Persian README, and manual release workflow
- `README.md` was rewritten in Persian: features, verified vs unverified status, per-build versioning, manual GitHub Actions release flow, release-key/secret setup, local build commands, JSON format, backups, project layout, and repository creation steps. It credits **Dr. Kian Baghernejad (دکتر کیان باقرنژاد)** for the initial prototype.
- `.github/workflows/android-release.yml` is **manual only** (`workflow_dispatch`) with inputs `version_name`, `version_code`, `build_type` (release/debug), `run_tests`, `create_release`. It validates the version inputs, runs JVM tests + lint, decodes the keystore secret into `$RUNNER_TEMP`, builds with `-PappVersionName/-PappVersionCode`, uploads the APK as an artifact (30 days), and optionally creates a GitHub Release `v<version_name>` (fails if the tag exists). `permissions: contents: write` is required for the release step.
- `.github/workflows/ci.yml` runs on pushes to `main`, PRs, and manually: unit tests, lint, debug assemble.
- `app/build.gradle.kts`: `versionName`/`versionCode` come from `-PappVersionName` / `-PappVersionCode` (defaults 1.0.0 / 1). Release signing reads `kianquizKeystorePath`, `kianquizKeystorePassword`, `kianquizKeyAlias`, `kianquizKeyPassword` (or `KIANQUIZ_*` env vars). All four or none: a partial set fails with a clear message; a release build without them is unsigned (never auto-signed with the debug key). Project properties are preferred because a warm Gradle daemon does not inherit client env vars (found during local testing: model build failed with `java.io.File` in the script and the daemon ignored exported env vars).
- Gradle wrapper made official: `gradle-wrapper.jar` replaced with the verified Gradle 8.13 wrapper jar (SHA-256 `81a82aae…6e45f`, matching services.gradle.org and the copy embedded in the local 8.13 distribution), `gradlew`/`gradlew.bat` replaced with the matching official scripts (the old script used `-jar` and broke with the official wrapper), and `distributionSha256Sum` pinned in `gradle-wrapper.properties` so `setup-gradle` wrapper validation passes in CI.
- `.gitignore` now also excludes `skills/`, `.agents/`, `plan.md`, and `Quiz_qb_master_fixed.html` (local tooling / reference material not meant to be published); secrets patterns were already present.
- Local verification: `:app:assembleDebug -PappVersionName=9.9.9 -PappVersionCode=909` produced an APK whose badging shows versionCode 909 / versionName 9.9.9 (workflow a4cb5f55041ce831bade1d268d2356e9). `:app:assembleRelease` with the four `-Pkianquiz*` signing properties produced `app-release.apk` signed by the throwaway test certificate (workflow 83e2e3f93094a0b91abd49cf43a78b59). Test keystore and artifacts were deleted afterwards.
- **Not yet verified:** the workflows have not run on GitHub itself (no repo exists yet), and the YAML was only checked structurally (no YAML parser available offline). Node/secret setup by the user is still required before the first release build.
- Final local checks after the workflow edit: `:app:testDebugUnitTest` PASSED (74 tests) and default `:app:assembleDebug` shows versionName 1.0.0 / versionCode 1 (workflow 54646b9884f297f0e016994b28577faf).

## GitHub Actions removal and local build 0.0.1 (final)

- Deleted `.github/workflows/android-release.yml` and `ci.yml`; committed (`52b6c90`). Workflow IDs 467095877/467095879 no longer active.
- Fetched and fast-forwarded to origin/main (kept user's README edits from `adf773b`, ahead of f890bac).
- Built signed release locally with user keystore `~/kianquiz-release.jks` (alias `kianquiz`, SHA-256 F8:D2:D9:CE:F6:...:D2), empty-style password `-P*`:
  `./gradlew :app:assembleRelease -PappVersionName=0.0.1 -PappVersionCode=1 -PkianquizKeystorePath=... -PkianquizKeystorePassword='...' -PkianquizKeyAlias=kianquiz -PkianquizKeyPassword='...'`
- Verified: badging `versionCode='1' versionName='0.0.1'`; apksigner SHA-256 matches keystore fingerprint.
- README updated (version example 0.0.1, removed workflow/section orphan `#(`), committed `cdab8e2`.
- GitHub Release `v0.0.1` created with `kianquiz-0.0.1-release.apk` (11.5 MB) via `gh release create`.
- APK also at `~/kianquiz-0.0.1-release.apk`.
- Unverified (no device/emulator): install, launch, UI scrolling/RTL, v1->v2 migration on existing install.

## Font size setting (local, not pushed)

- New per-profile setting `fontScale` (percent: 85 / 100 / 115 / 130 / 150, clamped 85–200) in `profile_settings`.
  Room moved to **v3** with explicit `MIGRATION_2_3` (`ALTER TABLE profile_settings ADD COLUMN fontScale INTEGER NOT NULL DEFAULT 100`);
  schema `app/schemas/.../3.json` exported. Native backups carry optional `fontScale` (clamped on restore).
- `KianQuizTheme(fontScale)` scales the whole Material typography (fontSize + lineHeight) via `Typography.scaled(factor)`; `MainActivity` passes the active profile's factor.
- New reading styles `KianQuizType.question` (~19sp semibold), `.option` (~17.6sp), `.explanation` (~16sp) derived from the scaled typography;
  applied to stems, option rows, option letters and explanations in Study (question card) and Exam (blind card + review). Previously options/explanations were 14sp/12sp.
- Settings screen: "اندازهٔ فونت سوال و گزینه‌ها" chips + live preview (sample question and option).
- Tests: `FontScaleTest` (5 tests) and `BackupCodecTest` clamp check added — total 79 unit tests, 0 failures; lint 0 errors / 68 warnings; androidTest compile OK.
- Local release build 0.0.2 (versionCode 2) signed with `~/kianquiz-release.jks` (verified: versionName 0.0.2 / versionCode 2, cert SHA-256 f8d2d9ce…d2), copied to `~/kianquiz-0.0.2-release.apk`. Not pushed to GitHub per request.
- Still unverified on device (no device attached).

## Polished answer cards (local, not pushed)

- `SafeExplanation.parseSections` splits explanations on the prototype markers 💡 تحلیل بالینی / 🔍 بررسی سایر گزینه‌ها / 💎 نکتهٔ طلایی into `ExplanationSection(kind, blocks)`; marker text is stripped, unsectioned text becomes PLAIN. `parseBlocks/plainText` unchanged.
- New `ui/common/AnswerUi.kt`: `OptionRow` (bordered rounded card with circular letter badge, SELECTED/CORRECT/WRONG/IDLE colors, optional strike button, optional chip), `OptionChip` («پاسخ درست» / «انتخاب شما»), `ExplanationSections` (plain «پاسخ تشریحی» card, titled section cards for clinical/others, golden accent card for 💎 نکتهٔ طلایی: light #FEF9C3/#EAB308/#713F12, dark #332910/#CA8A04/#FDE047, 4dp accent bar on the RTL start/right edge), `CorrectionNoteCard`.
- Applied in Study (question card options + explanation + correction) and Exam (blind card options; review options with chips, explanation sections and correction note newly shown in review). Old inline explanation composables and unused imports removed.
- Tests: 4 new `parseSections` tests — 83 unit tests, 0 failures; lint 0 errors / 68 warnings; androidTest compile OK.
- Local signed release 0.0.3 (versionCode 3), cert SHA-256 f8d2d9ce…d2, copied to `~/kianquiz-0.0.3-release.apk`. Not pushed to GitHub per request.

## Study header reveal + remembered filters/position (0.0.4)

- New per-profile settings in `profile_settings` (Room **v4**, `MIGRATION_3_4`): `revealHeaderOnScrollUp` (default true), `rememberFilters` (default true), `restoreLastPlace` (default true), `studyState` (JSON, default '') — schema `4.json` exported. All three round-trip in native backups (optional fields, old backups stay valid; invalid `studyState` is dropped on restore).
- Settings screen: new «صفحهٔ مطالعه» card with three switches (SettingSwitchRow) + `SettingsViewModel.setRevealHeaderOnScrollUp/setRememberFilters/setRestoreLastPlace`.
- `StudyViewModel`: on first data per profile seeds filters/page from `StudyPreferences` (`RememberedStudyState`: search, topics, source, status, page, anchorQuestionId, anchorOffset) when the toggles are on; emits a one-shot `StudyScrollRestore` when `restoreLastPlace` and an anchor exist. Filter/page mutators and `resumeLast` persist (debounced 250 ms); `saveScrollPosition(firstVisibleIndex, offset)` persists anchor after 350 ms of scroll settle, ignored while a restore request is pending or when `restoreLastPlace` is off.
- `StudyScreen`: header extracted to `StudyHeaderPanel`; wrapped in a `Box` with `AnimatedVisibility` floating header that slides in when the user scrolls up while not at the top and hides on scroll down / at top (only when `revealHeaderOnScrollUp`), scroll-position restore `LaunchedEffect` (scrollToItem anchor+1, offset), snapshotFlow scroll tracking, message banner now an overlay drawn above the list.
- Tests: `StudyPreferencesTest` (4) + 2 backup tests — 89 unit tests, 0 failures; lint 0 errors / 68 warnings; androidTest compile OK.
- Local signed release 0.0.4 (versionCode 4), cert SHA-256 f8d2d9ce…d2, copied to `~/kianquiz-0.0.4-release.apk`. Not pushed yet.
- Unverified on device (no device attached): scroll-up reveal feel, restore after force-stop/reopen, v3→v4 migration on existing install.

## Header reveal modes + scroll threshold (0.0.5)

- `domain.StudyHeaderMode { OFF, SCROLL_UP, MANUAL }` + `parseStudyHeaderMode` (safe default SCROLL_UP).
- Room **v5** (`MIGRATION_4_5`): new `profile_settings.studyHeaderMode TEXT NOT NULL DEFAULT 'SCROLL_UP'`, backfilled from the legacy `revealHeaderOnScrollUp` boolean (1→SCROLL_UP, 0→OFF). Legacy column kept in the entity for compatibility; schema `5.json` exported.
- Backups: optional `studyHeaderMode` (blank in older backups → derived from `revealHeaderOnScrollUp`).
- Settings: «سربرگ مطالعه» chips (خاموش / خودکار (اسکرول به بالا) / دستی (دکمهٔ بالا)) with a description per mode; `SettingsViewModel.setStudyHeaderMode`.
- StudyScreen: auto mode now needs ~120dp accumulated upward scroll to reveal the header (resets on downward movement; hides after ~60dp downward) instead of reacting to the tiniest scroll; item boundaries weighted by a 480dp step heuristic. Manual mode shows a small always-visible pill at top («باز کردن سربرگ» / «بستن سربرگ») that toggles the floating header; overlay reserves 44dp at the top for the pill.
- Tests: 2 new backup/mode tests — 91 unit tests, 0 failures; lint 0 errors / 68 warnings; androidTest compile OK.
- Local signed release 0.0.5 (versionCode 5), cert f8d2d9ce…d2, `~/kianquiz-0.0.5-release.apk`. Not pushed.
