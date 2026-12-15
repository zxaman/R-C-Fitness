# R-C-Fitness

An offline-first Android fitness tracker for running, walking and cycling. The Room-backed dashboard and preferences foundation is joined by the approved Phase 2 workout screen: Angular controls the native Kotlin tracking service, reads the active session and metrics from Room, and never uses JavaScript GPS. No backend or login is required.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the original architecture and compatibility record, [docs/PHASE1-REQUIREMENT-MAP.md](docs/PHASE1-REQUIREMENT-MAP.md) for the Phase 1 audit, and [docs/PHASE2-WORKOUT-TRACKING.md](docs/PHASE2-WORKOUT-TRACKING.md) for the current workout UI, native contract additions, state semantics and verification limitations.

## Current implementation status

The app includes the Angular/Ionic/Capacitor foundation, responsive dashboard, Room schema v1, Room repositories and database plugin, native-backed preferences, and native workout tracking for running, walking and cycling. `/workout` supports Start, Pause, Resume, Finish and confirmed Discard; it restores persisted Room state and distinguishes permission, location-service, GPS search/quality/loss and bridge errors. The dashboard and UI do not seed sample workouts or metrics, and browser storage is not used as a fallback.

The dependency path selected from official docs/POM evidence is AGP 9 built-in Kotlin (KGP `2.2.10` default), KSP `2.3.15`, and Room `2.8.5`, preserving Capacitor `9.2.0`, AGP `9.4.1`, Gradle `9.8.2`, JDK target `21` and SDK `37`. Arena has no JDK or Android SDK. The archived Windows instrumentation report records 11/11 tests passing for the earlier suite; five additional connected tests and six JVM unit tests have since been added but need Windows Gradle execution. Windows `:app:assembleDebug` and `:app:testDebugUnitTest` are user-reported successes without corresponding build/unit reports in the archive. The Room v1 schema JSON is now present at `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json` from main commit `74ec845`; it has identity hash `83e5b50516c5100a94c591aa73e42f35` and is byte-identical to the updated Windows archive's `1.json`. Arena did not regenerate it, so Android/KSP execution is not locally verified. The report and archive commit timestamps align with the observed container clock; session-level date metadata differs by two days, and clock/source-revision limitations are documented in the [Phase 1 audit](docs/PHASE1-REQUIREMENT-MAP.md). The browser preview correctly reports that native Room is unavailable.

Phase 2 adds native GPS collection, Room-backed session timing/metrics, and the location foreground service through the existing Android permission flow. Location is not requested until Start/Resume is pressed. History, analytics, maps, backend/login, background-location permission and process-death/reboot recovery remain outside this increment; see the Phase 2 note for exact boundaries.

## Approved stack

- Node.js `24.15.0` (`.nvmrc`) and npm `12.0.2` (`packageManager` / `engines`).
- Angular framework, CLI, build and compiler packages `21.2.11` (kept aligned); TypeScript `5.9.3`, RxJS `7.8.2`, Zone.js `0.16.4`.
- Ionic Angular `9.1.0`; Capacitor Core/CLI/Android `9.2.0`, Capacitor App `9.0.2`.
- Leaflet `1.9.4` and `@types/leaflet` `1.9.23` are installed for later map work; Phase 1 does not instantiate Leaflet or request tiles.
- Sass `1.109.0`; Vitest `4.1.12` and jsdom `28.1.0` for the web test runner.
- The generated Android shell uses AGP `9.4.1`, Gradle wrapper `9.8.2`, min SDK `26`, compile/target SDK `37`, and Java source/target `21`, as specified by the Capacitor 9.2.0 template.

### Native compatibility decision — implementation selected; build verification pending

The 2026-12-13 official-source/POM review supports the Phase 1 candidate used in this branch. It satisfies published constraints and preserves every existing Capacitor/AGP/Gradle/JDK/SDK pin, but it does not substitute for running Android Gradle/KSP on Windows:

- AGP `9.4.1` supplies built-in Kotlin with documented KGP `2.2.10` default/minimum. The project does not apply `org.jetbrains.kotlin.android` or override the built-in KGP.
- KSP `2.3.15` publishes minimums of KGP `2.2.10+`, Gradle `8.13+`, and AGP `8.12+` (or AGP 9 built-in Kotlin); these floors are met.
- AndroidX lists stable Room `2.8.5`, matching Room runtime/compiler with KSP, and a min SDK floor of 23 (the app uses 26). The Room compiler POM references KSP API `2.0.10-1.0.24`; KSP2 documents binary compatibility with KSP1 processors. This is not proof of actual project code generation.
- KGP `2.5.0` is not selected: its fully supported Gradle maximum is `9.8.1`, one patch below the pinned wrapper `9.8.2`. Play Services Location `21.4.0` is not added; GPS is out of scope for Phase 1.

The implementation includes Room schema v1 source, repositories/migration policy, the Kotlin plugin and Angular dashboard/settings integration. The supplied Windows archive contains 11 passing connected-test results but predates five added connected tests, including exported-schema validation, fresh production database creation, workout-update, persistent-settings and Capacitor Bridge coverage. The new instrumentation suite and six JVM unit tests have not run here: `./gradlew :app:testDebugUnitTest` stops before Gradle starts because Java/JDK is absent. The schema-helper test validates the exported Room v1 schema. A separate file-backed test now creates a fresh database through the production builder and checks its v1 tables and integrity triggers; it is not a migration test. SQLite treats `user_version` 0 as uninitialized, so Room uses its creation path rather than a 0→1 migration; no historical Room v0 schema or supported upgrade path exists. The updated archive contains the Room v1 schema JSON, but still has no build log/APK or unit-test report. See the [Phase 1 audit](docs/PHASE1-REQUIREMENT-MAP.md), [native compatibility investigation](docs/NATIVE-COMPATIBILITY-INVESTIGATION.md), [compatibility report](docs/NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md) and [architecture §9](docs/ARCHITECTURE.md#9-dependency-and-android-compatibility-list).

## Getting started

Use the pinned Node/npm versions. `engine-strict=true` is enabled so an incompatible runtime fails early.

```sh
# With nvm (or another Node version manager)
nvm install 24.15.0
nvm use 24.15.0
npm install --global npm@12.0.2
node --version   # v24.15.0
npm --version    # 12.0.2

npm ci
npm run start
```

`npm run start` serves the Angular development preview on `0.0.0.0` and allows the Arena preview host; it is for development only, not a production server. The browser preview has no native Room/tracking plugins, so storage and workout screens show native-unavailable states rather than fabricating empty data or GPS metrics.

Useful commands:

```sh
npm test
npm run build
./node_modules/.bin/tsc --noEmit -p tsconfig.app.json
npx cap sync android
```

`npx cap sync android` copies the latest web build into the generated Android shell and updates Capacitor plugins. Do not commit the generated copied web assets, local SDK paths or build outputs.

## Windows verification commands (PowerShell)

The Linux/Arena workflow verified the web build, tests, type-check and Capacitor sync, but did **not** run Android Gradle because this workspace has no Java/JDK, Android SDK or `adb`. On Windows, install JDK 21, Android SDK Platform 37 and SDK Build Tools 36.0.0 (AGP 9.4's documented default) in Android Studio. Run from the repository root with Node/npm versions pinned above on `PATH`:

```powershell
node --version  # v24.15.0
npm --version   # 12.0.2
npm ci
npm run build
npm test
npx cap sync android

# Use the SDK path configured in Android Studio; do not substitute a Linux path.
$SdkPath = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { throw 'Set ANDROID_HOME or ANDROID_SDK_ROOT to the Windows Android SDK location.' }
$env:ANDROID_HOME = $SdkPath
$env:ANDROID_SDK_ROOT = $SdkPath
java -version  # Must report JDK 21.

Push-Location .\android
.\gradlew.bat --version
.\gradlew.bat :app:dependencies
.\gradlew.bat :app:assembleDebug
if (-not (Test-Path .\app\schemas\com.rcfitness.app.data.FitnessDatabase\1.json)) { throw 'Room schema export was not generated; review the KSP task.' }
.\gradlew.bat :app:connectedDebugAndroidTest
Pop-Location

$Adb = Join-Path $SdkPath 'platform-tools\adb.exe'
& $Adb devices
# Install only on an authorized emulator or device, if desired.
& $Adb install -r .\android\app\build\outputs\apk\debug\app-debug.apk
```

Inspect the committed processor-generated Room JSON and identity hash under `android/app/schemas/`; do not hand-author or replace the snapshot. The instrumentation task requires a running emulator or connected device. `assembleDebug` alone does not prove Room migration/runtime behavior; the database/bridge tests must also pass. See the [Phase 1 requirement map](docs/PHASE1-REQUIREMENT-MAP.md) for test coverage and current status.

## Repository structure

```text
android/app/src/main/java/com/rcfitness/app/data/     Room v1 entities, DAOs, migrations and repositories
android/app/src/main/java/com/rcfitness/app/plugins/  Kotlin Capacitor database bridge and JSON mapper
android/app/src/androidTest/                         Room, migration, transaction and bridge tests
android/app/schemas/                                  Committed Room v1 export and schema notes
src/app/core/models/                                  Typed activity, settings and workout-summary models
src/app/core/native/                                  Typed Capacitor plugin contract
src/app/core/services/                                Room-backed bridge facade and settings/theme service
src/app/features/dashboard/                           Recent Room query and empty/error states
src/app/features/settings/                            Native-backed preference form
src/app/features/activity-selection/                  Running, walking and cycling selection
src/app/features/workout/                             Native-backed workout screen, facade and tests
src/app/features/placeholder/                          History/detail/map/permission placeholders
src/app/shared/components/app-icon/                    Inline SVG icon component
src/app/theme/                                          Shared SCSS theme
src/environments/                                       Non-secret environment flags
public/                                                 Static web assets
docs/                                                   Architecture, compatibility, checklist and verification
```

## Current Phase 2 verification

Verified in Arena on the active Phase 2 branch with host Node.js `22.22.3` / npm `10.9.8` using `npm ci --engine-strict=false` (the project pins Node `24.15.0` / npm `12.0.2`):

- `npm test` — passed, 34 tests across 8 specs, including 6 tracking-facade and 9 workout-page tests.
- `npm run build` — passed; the workout screen is emitted as a lazy Angular chunk.
- `./node_modules/.bin/tsc --noEmit -p tsconfig.app.json` — passed.
- `git diff --check` — passed.
- Android Gradle/JVM/instrumentation verification — not run because this environment has no JDK/Android SDK; Windows JDK 21/SDK and physical-device checks remain required. Details and the exact device checks are listed in [docs/PHASE2-WORKOUT-TRACKING.md](docs/PHASE2-WORKOUT-TRACKING.md).

## Phase 1 verification record (historical)

The following record applies to the Phase 1 base before this workout increment. It was verified with the pinned Node.js `24.15.0` / npm `12.0.2` runtime on Linux (host defaults at that time: Node `22.22.3` / npm `10.9.8`):

- `npm ci` — passed from `package-lock.json`.
- `npm run build` — passed; Angular output is `dist/r-c-fitness`, 536.77 kB raw initial bundle / 145.54 kB estimated transfer.
- `npm test` — passed, 16 tests across five specs (app, database service, `SettingsService`, dashboard and settings page).
- `tsc --noEmit -p tsconfig.app.json` — passed.
- `npm run cap:sync` (`cap sync android`) — passed; Capacitor App `9.0.2` detected.
- Host-side Python `sqlite3` smoke check — migration DDL/indexes and all eight integrity triggers executed, invalid coordinates were rejected, and deleting a workout cascaded to location/segment rows. This does **not** verify Room schema matching, KSP output or Android migration execution.
- Android Gradle verification — **blocked in Arena**: `./gradlew :app:testDebugUnitTest` stops with `JAVA_HOME is not set and no 'java' command could be found`. No Android SDK or `adb` is configured, so Android compilation, KSP regeneration, JVM unit tests, connected tests and device checks cannot run here. The committed schema artifact is available but was not regenerated locally.
- Windows archive `phase1-test-reports.zip` — 11 earlier connected tests, 0 failures/errors/skips and exit code 0. The updated archive and exported Room v1 JSON were added on main in commit `74ec845`; the JSON is byte-identical to `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json`. The archive predates the five tests below; it is not evidence for them. It has no build log/APK or unit report. The checkout previously had no `android/app/src/test` sources; six JVM unit test methods are now authored, so the unit task should have inputs, but its Gradle outcome has not been verified.
- Current Android test sources include 16 connected methods: the 11 archived database/mapper cases plus five additions—exported-v1 schema validation, fresh production database creation, workout-update, persistent-settings-reopen and registered-Bridge/plugin integration. They are **authored, not executed**; the archived 11-pass report predates these additions. The fresh-database test does not claim a Room migration: SQLite treats `user_version` 0 as a new database, and no historical Room v0 schema or supported v0 upgrade path exists.
- Schema export is configured and added to Android-test assets for MigrationTestHelper. The committed `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json` is present from main commit `74ec845` (identity hash `83e5b50516c5100a94c591aa73e42f35`) and matches the updated archive's `1.json` byte-for-byte. Arena did not regenerate it; processor/build provenance still needs Windows verification, but do not hand-author or replace it.
- Report/schema provenance: the current archive and schema file were added on main in commit `74ec845` (2026-12-15 11:40:10 +0530). The XML carries the zone-unspecified timestamp `2026-12-15T05:50:15`; HTML/report ZIP entries show about 11:20 on 15-Dec, while the archived `1.json` entry is timestamped 11:06:40. The JSON is byte-identical to the committed file and has identity hash `83e5b50516c5100a94c591aa73e42f35`. Report paths identify `D:\Projects\R-C-Fitness`; `device-info.pb` records device `CPH2185` / ID `S8CAT8VK4TSS5HZ5`, OPPO and ARM ABI fields including `29`; the HTML identifies Gradle `9.8.2`. The observed container clock and preceding audit commit were also on 15-Dec, while session-level date metadata is 13-Dec. The timezone/source chronology is plausible but the archive does not authenticate the Windows clock/operator or tested Git SHA; preserve fresh build/test artifacts and toolchain versions for release provenance. Arena did not regenerate the schema or run Android Gradle.
- No MapTiler key or map-tile integration is configured. OSM mobile User-Agent/cache-policy compliance is unverified and no OSM requests are enabled.

Security note (2026-12-13): npm audit reported **30 findings** in the full dependency tree (2 low, 15 moderate, 12 high, 1 critical); `npm audit --omit=dev` reported **6** (2 moderate, 4 high), including advisories affecting the explicitly pinned Angular `21.2.11` packages. The pinned versions were not changed because the approved stack specifies `21.2.11`; this is **not a clean audit**. Review the advisories and approve a same-line patch update before relying on this as a production release. `npm ci` also warned that install scripts for several optional native build dependencies were blocked by npm's script-approval defaults; the verified web build and tests still passed.
