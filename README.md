# R-C-Fitness

An offline-first Android fitness tracker for running, walking and cycling. The intended source of truth for workouts and preferences is a local Android Room database; Angular talks to it only through a typed Capacitor bridge. Maps, GPS tracking and any network tile requests are outside the current Phase 1 implementation.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for architecture, schema requirements, the native compatibility gate, privacy constraints, roadmap and test plan. [docs/PHASE1-REQUIREMENT-MAP.md](docs/PHASE1-REQUIREMENT-MAP.md) maps every remaining Phase 1 requirement to its current or intended code location and records its status.

## Phase 1 status

The approved Linux workflow has produced the Angular/Ionic/Capacitor web foundation, a responsive app shell and navigation, activity selection, route placeholders, local preference/permission guidance placeholders, and a dashboard that handles loading, native-storage-unavailable, query-error, genuinely-empty and populated states separately. The UI never seeds sample workouts or statistics. It shows an empty state only after a successful native query returns no rows.

A Capacitor Android Java shell was generated from `@capacitor/android@9.2.0` and synced. **It is not a Room-backed app yet:** Kotlin/KSP/Room/Google Play Services Location compatibility with the pinned Android toolchain is unresolved. No native Room schema, Kotlin database bridge, persistent settings or real database operations have been implemented or claimed. In the web preview the dashboard honestly reports that the Android database plugin is unavailable.

No GPS collection, location permission prompt, timer, distance/speed/pace/calorie calculation, background service, map, tile request, fake workout, login, backend or Phase 2 feature has been added. Do not begin Phase 2 without separate explicit approval.

## Approved stack

- Node.js `24.15.0` (`.nvmrc`) and npm `12.0.2` (`packageManager` / `engines`).
- Angular framework, CLI, build and compiler packages `21.2.11` (kept aligned); TypeScript `5.9.3`, RxJS `7.8.2`, Zone.js `0.16.4`.
- Ionic Angular `9.1.0`; Capacitor Core/CLI/Android `9.2.0`, Capacitor App `9.0.2`.
- Leaflet `1.9.4` and `@types/leaflet` `1.9.23` are installed for later map work; Phase 1 does not instantiate Leaflet or request tiles.
- Sass `1.109.0`; Vitest `4.1.12` and jsdom `28.1.0` for the web test runner.
- The generated Android shell uses AGP `9.4.1`, Gradle wrapper `9.8.2`, min SDK `26`, compile/target SDK `37`, and Java source/target `21`, as specified by the Capacitor 9.2.0 template.

### Native compatibility gate — open; implementation not approved

The 2026-12-13 official-source review found plausible candidates, but did not prove the exact resolved Gradle graph or a successful Android/Room build for AGP `9.4.1`, Gradle `9.8.2`, JDK `21` and SDK `37`. The required approval to implement Room has not been given, and no native dependency or Room source is integrated.

- Kotlin's current compatibility table lists KGP `2.5.0` as fully supported with AGP through `9.4.1` and Gradle through `9.8.1`. The pinned AGP is within that range; the pinned Gradle `9.8.2` is one patch above its fully supported maximum. Kotlin permits newer Gradle with caveats, so this is not proof of incompatibility but is not a fully supported KGP/Gradle pair. AGP 9.4's built-in Kotlin default/minimum KGP is `2.2.10`; `2.5.0` is not selected.
- KSP `2.3.15` publishes minimums of KGP `2.2.10+`, Gradle `8.13+`, and AGP `8.12+` (or AGP `9.0.0-alpha14+` with built-in Kotlin). Those floors are met but do not establish the exact Room/KSP integration or this project's build.
- AndroidX lists stable Room `2.8.5`; its Kotlin example uses matching Room runtime/compiler with KSP, and its min SDK 23 is below this app's 26. The Room compiler POM references KSP API `2.0.10-1.0.24`; KSP2 documents binary compatibility with KSP1 processors, but the actual processor classpath and code generation remain untested.
- Google's current setup guide lists Play Services Location `21.4.0`; its POM dependencies were inspected. The AAR metadata/final graph were not verified, and this GPS dependency is not needed or in scope for Phase 1.

See [the native compatibility investigation](docs/NATIVE-COMPATIBILITY-INVESTIGATION.md), [the report](docs/NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md), and [section 9 of the architecture](docs/ARCHITECTURE.md#9-dependency-and-android-compatibility-list). The web build does not depend on a Windows SDK. Preserve all approved toolchain pins; do not implement Room or proceed to Phase 2 until the compatibility gate and required approval are resolved.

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

`npm run start` serves the Angular development preview on `0.0.0.0` and allows the Arena preview host; it is for development only, not a production server. The browser preview has no native Room plugin, so it displays the storage-unavailable state rather than fabricating an empty database.

Useful commands:

```sh
npm test
npm run build
./node_modules/.bin/tsc --noEmit -p tsconfig.app.json
npx cap sync android
```

`npx cap sync android` copies the latest web build into the generated Android shell and updates Capacitor plugins. Do not commit the generated copied web assets, local SDK paths or build outputs.

## Windows verification commands (PowerShell)

The Linux workflow verified Capacitor platform generation and sync without accessing the Windows SDK. It did **not** run an Android compilation because this sandbox has no Java, Android SDK or `adb`. On Windows, install JDK 21, Android SDK Platform 37 and SDK Build Tools 36.0.0 (AGP 9.4's documented default) in Android Studio; then run from the repository root with the pinned Node/npm versions on `PATH`:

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
.\gradlew.bat assembleDebug
Pop-Location

$Adb = Join-Path $SdkPath 'platform-tools\adb.exe'
& $Adb devices
& $Adb install -r .\android\app\build\outputs\apk\debug\app-debug.apk
```

Only an authorized device/emulator can be used for installation. After actual Room tests exist, run the applicable tasks; the instrumentation task needs a running emulator or connected device:

```powershell
Push-Location .\android
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
Pop-Location
```

**Current limitation:** no Room implementation or database test sources exist, and no Android build, Room test, APK install or device/database verification has run here. These Gradle test tasks are future commands; a successful task with no Room tests is not database verification. The compatibility gate remains open and explicit approval is still required before adding Room. Until then, `assembleDebug` and APK installation would verify only the generated Capacitor Java shell. See the [Phase 1 requirement-to-location checklist](docs/PHASE1-REQUIREMENT-MAP.md).

## Repository structure

```text
android/                        Capacitor 9.2.0 Java shell and Gradle wrapper
src/app/
  core/models/                   Typed activity, settings and workout-summary models
  core/native/                   Typed JavaScript plugin contract (no Kotlin Room plugin yet)
  core/services/                 Dashboard-facing Capacitor data boundary
  features/dashboard/            Honest native-storage and empty/error states
  features/activity-selection/   Running, walking and cycling selection
  features/placeholder/          Workout/history/settings/map/permission placeholders
  shared/components/app-icon/    Inline SVG icon component
  theme/                         Shared SCSS theme
src/environments/                Non-secret environment flags
public/                          Static web assets
docs/ARCHITECTURE.md             Architecture, native gate, schema and verification plan
```

## Verification record

Verified with the pinned Node.js `24.15.0` / npm `12.0.2` runtime on Linux (the host defaults were Node `22.22.3` / npm `10.9.8`):

- `npm ci` — passed from `package-lock.json`.
- `npm run build` — passed; Angular production output is `dist/r-c-fitness`, 525.02 kB raw initial bundle / 141.47 kB estimated transfer.
- `npm test` — passed, 3 web tests.
- `tsc --noEmit -p tsconfig.app.json` — passed.
- `npx cap add android` and `npx cap sync android` — passed using the Capacitor 9.2.0 template; one Android plugin (`@capacitor/app@9.0.2`) was detected.
- Android `assembleDebug`, Room schema/migration/CRUD/rollback/cascade tests, offline native empty-state verification and physical-device tests — **not performed**.
- No MapTiler key or map-tile integration is configured. OSM mobile User-Agent/cache-policy compliance is unverified and no OSM requests are enabled.

Security note (2026-12-13): npm audit reported **30 findings** in the full dependency tree (2 low, 15 moderate, 12 high, 1 critical); `npm audit --omit=dev` reported **6** (2 moderate, 4 high), including advisories affecting the explicitly pinned Angular `21.2.11` packages. The pinned versions were not changed because the approved stack specifies `21.2.11`; this is **not a clean audit**. Review the advisories and approve a same-line patch update before relying on this as a production release. `npm ci` also warned that install scripts for several optional native build dependencies were blocked by npm's script-approval defaults; the verified web build and tests still passed.
