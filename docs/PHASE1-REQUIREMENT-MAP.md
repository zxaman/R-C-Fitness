# Phase 1 requirement-to-location checklist

**Inspected:** 2026-12-13

**Current status:** Web foundation and Capacitor Java shell exist. Native Room work is stopped at the unresolved compatibility gate in [Architecture §9](ARCHITECTURE.md#9-dependency-and-android-compatibility-list). This is a location/status map, not a claim that the proposed native files or database tests exist.

| Requirement | Existing implementation / specification | Status and intended implementation location |
|---|---|---|
| Preserve the pinned web and Capacitor stack | `package.json`, `package-lock.json`, `.nvmrc`, `.npmrc`, `capacitor.config.ts`, `android/gradle/wrapper/gradle-wrapper.properties`, `android/build.gradle`, `android/app/build.gradle`, `android/variables.gradle` | **Implemented.** Web dependencies are locked; the Android shell reflects Capacitor 9.2.0 / AGP 9.4.1 / Gradle 9.8.2 / JDK 21 / SDK 37 / min SDK 26. Web build/test and Capacitor sync passed previously. Android compilation remains **untested**. |
| Establish a compatible Kotlin/KGP, KSP, stable Room/compiler and Play Services Location tuple | Evidence: [Architecture §9](ARCHITECTURE.md#9-dependency-and-android-compatibility-list), [dated native compatibility investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md), and [dependency report](NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md) | **Candidate evidence assessed; gate remains open and no versions are selected.** Current Kotlin docs list KGP 2.5.0 (AGP 9.4.1 is within range; Gradle 9.8.2 is one patch above the fully supported maximum). KSP 2.3.15 minimums are met but are not an exact project/Room matrix. Stable Room 2.8.5 and the current Google `play-services-location` 21.4.0/POM are verified as published candidates, not build proof. No Gradle resolution/build ran, and explicit approval for Room implementation has not been obtained. Preserve all pins and do not implement Room yet. |
| Implement Room schema v1 with workout, location, segment and settings fields, validation, indexes, cascades, schema export and non-destructive migrations | Full field/rule specification: [Architecture §7](ARCHITECTURE.md#7-initial-sqlite-schema-room-version-1). No Room entity or database file currently exists. | **Blocked / not implemented.** Only after the compatibility gate passes and the required explicit approval is obtained, intended source is `android/app/src/main/java/com/rcfitness/app/data/` (database, entities, DAOs, repositories and migrations); exported schema snapshots should be checked in under an explicitly configured schema directory such as `android/app/schemas/`. Add no destructive fallback. |
| Keep SQL, DAO access and transactions in the native repository layer | `src/app/core/native/workout-database.plugin.ts` and `src/app/core/services/workout-database.service.ts` are only the current JavaScript contract/facade. | **Bridge not implemented.** The Angular boundary may call typed plugin methods only. Add native Room DAOs/repositories under `android/app/src/main/java/com/rcfitness/app/data/`; Angular components must never issue SQL and no second JavaScript-owned workout database may be added. |
| Implement a functioning Capacitor-to-Room bridge (initialization, CRUD, locations/segments, settings, transactions, status and errors) | Existing JS seam: `src/app/core/native/workout-database.plugin.ts`; current query facade: `src/app/core/services/workout-database.service.ts`; Android activity: `android/app/src/main/java/com/rcfitness/app/MainActivity.java`. | **Not implemented.** Only after the compatibility gate passes and the required explicit approval is obtained, add the Kotlin Capacitor plugin under `android/app/src/main/java/com/rcfitness/app/plugins/`, register it from `MainActivity.java`, and extend the TypeScript contract/facade with validated result and error types. The existing TypeScript interface is not a native implementation. |
| Preserve honest dashboard states: loading, native unavailable, query failure, successful empty, populated | `src/app/features/dashboard/dashboard.page.ts`, `.html`, `.scss`; service states in `src/app/core/services/workout-database.service.ts`. | **UI branches implemented; database behavior unverified.** Unavailable and query error are distinct from a successful empty result in the presentation logic. Only a successful native query with zero rows may show “No workouts yet.” There is no Room plugin, so no genuine Android empty query has been demonstrated. Add state-transition tests alongside the dashboard after bridge work. |
| Validate and persist local settings through Room | Type model: `src/app/core/models/app-settings.ts`; map-provider type: `src/app/core/models/map-provider.ts`; current settings route is configured in `src/app/app.routes.ts` and renders `src/app/features/placeholder/placeholder.page.*`. | **Not implemented.** Add a real settings feature/form and a settings service/facade; validate values at the boundary and persist via the same Room database/bridge. No browser storage, MapTiler key or separate settings database. |
| Test Angular state, native plugin, Room constraints/CRUD/migrations/rollback/cascades | Existing web test: `src/app/app.spec.ts` (3 web tests). No custom Kotlin, Room, unit-test or instrumentation-test sources are present under `android/app/src/`. | **Web tests passed previously; native tests absent.** Add focused Angular tests (for example beside the dashboard/settings feature) and Room/plugin tests under `android/app/src/test/` and/or `android/app/src/androidTest/`. A passing Gradle task with no Room tests is not database verification. |
| Document and run Windows verification without assuming Linux has the Windows SDK | Commands and environment prerequisites: [README — Windows verification commands](../README.md#windows-verification-commands-powershell); status record: [Architecture §12](ARCHITECTURE.md#12-phase-1-implementation-checklist--active-and-authorized). | **Commands documented; Android/device/database checks unrun.** Linux has no Java, Android SDK or `adb`. On Windows, install the specified JDK/SDK locally and use the Gradle wrapper; run Room database tests only after they actually exist. |
| Keep explicitly excluded features out of Phase 1 | Existing source scan and scope limits in `README.md` and `docs/ARCHITECTURE.md`. | **Deferred / out of scope:** GPS collection, workout timers/calculations, foreground/background services, location permissions, maps/tile requests or downloads, login/backend, mock workouts, another workout database and Phase 2. No MapTiler credential belongs in source or Room. Stop after Phase 1 and wait for approval. |

## Windows PowerShell verification commands

From the repository root, with Node `24.15.0` and npm `12.0.2` available on `PATH`. For Android, install JDK 21, Android SDK Platform 37, and SDK Build Tools 36.0.0 (AGP 9.4's documented default) in Android Studio:

```powershell
node --version
npm --version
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

After native Room tests have been implemented, run the applicable Gradle test tasks from the repository root. The instrumented task requires an authorized, running emulator or connected Android device:

```powershell
Push-Location .\android
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
Pop-Location
```

**Current limitation:** the native compatibility gate remains open, the repository has no Room implementation or database test sources, explicit implementation approval is still required, and these Gradle commands have not been run here. Do not interpret an empty test task as Room verification. `assembleDebug` and APK installation would verify only the generated shell until native Room code is later approved and added.
