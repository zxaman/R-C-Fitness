# Phase 1 requirement-to-location checklist

**Updated:** 2026-12-13
**Current status:** The user-authorized Phase 1 Room/KSP candidate is selected and implemented against published compatibility constraints. Exact Android dependency resolution, KSP code generation, the generated schema JSON, Android compilation and native tests are still pending Windows/JDK 21/SDK 37 verification. See [Architecture §9](ARCHITECTURE.md#9-dependency-and-android-compatibility-list) and the [native compatibility investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md).

| Requirement | Implementation / specification | Status |
|---|---|---|
| Preserve the pinned web and Capacitor stack | `package.json`, `package-lock.json`, `.nvmrc`, `.npmrc`, `capacitor.config.ts`, `android/gradle/wrapper/gradle-wrapper.properties`, `android/build.gradle`, `android/app/build.gradle`, `android/variables.gradle` | **Implemented.** Existing Capacitor `9.2.0` / AGP `9.4.1` / Gradle `9.8.2` / JDK target `21` / SDK `37` / min SDK `26` are unchanged. KSP/Room dependencies were added. Web build/tests and `cap sync` pass; Android compile is unverified. |
| Establish the Kotlin/KSP/Room path from official docs and POMs | [Architecture §9](ARCHITECTURE.md#9-dependency-and-android-compatibility-list), [native investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md), [compatibility report](NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md), official Maven POMs listed in the investigation | **Selected and integrated; published constraints met.** AGP built-in Kotlin (KGP `2.2.10` default) + KSP `2.3.15` + Room `2.8.5`; KGP `2.5.0` and Play Services Location are not selected. Exact resolution and code generation still require a Windows build. |
| Implement Room schema v1, constraints, indexes, cascades, export and migrations | `android/app/src/main/java/com/rcfitness/app/data/` (database, converters, entities, DAOs, integrity triggers, migration and repositories); schema export configured in `android/app/build.gradle`; `android/app/schemas/README.md`; full field specification in [Architecture §7](ARCHITECTURE.md#7-initial-sqlite-schema-room-version-1) | **Source implemented.** Version 1 includes workouts, workout locations, workout segments and singleton settings. Foreign keys cascade, repositories validate values, an additive/idempotent bootstrap migration is registered, and destructive fallback is disabled. **Generated Room schema JSON is still outstanding** because KSP could not be run here; generate/review/commit it on Windows. No prior production schema existed to migrate. |
| Keep SQL/transactions inside native repositories | `android/app/src/main/java/com/rcfitness/app/data/repository/`; no SQL in Angular | **Implemented in source.** Workout/settings/location/segment repository methods use DAO operations; parent/segment creation is transactional. |
| Implement a typed Capacitor-to-Room bridge and register it | `android/app/src/main/java/com/rcfitness/app/plugins/WorkoutDatabasePlugin.kt`, `DatabaseJsonMapper.kt`, `android/app/src/main/java/com/rcfitness/app/MainActivity.java`; TypeScript contract in `src/app/core/native/workout-database.plugin.ts` | **Implemented in source.** Bridge methods are `getRecentWorkouts`, `getSettings` and `saveSettings`; Android database work is dispatched off the UI thread. Plugin registration is explicit. No workout-tracking/location-start API is exposed. Runtime remains unverified until Android build/device tests. |
| Keep dashboard states honest | `src/app/core/services/workout-database.service.ts`, `src/app/features/dashboard/dashboard.page.ts`, `.html`, `.scss`, `src/app/features/dashboard/dashboard.page.spec.ts` | **Implemented and web-tested.** Loading, native unavailable, query error, successful empty and populated rows are distinct. No fake workout rows are created by the application. |
| Persist and edit settings through Room | `src/app/core/services/settings.service.ts`, `src/app/features/settings/settings.page.*`, `src/app/core/models/app-settings.ts`, native `SettingsRepository` and plugin | **Implemented in source.** Unit/speed/theme/audio/default-activity/map-provider/body-mass settings are read/written through Room only. Browser preview does not fall back to `localStorage`. Theme is applied after native settings load; map preference causes no tile request. |
| Test Angular service, dashboard and settings | `src/app/core/services/workout-database.service.spec.ts`, `src/app/features/dashboard/dashboard.page.spec.ts`, `src/app/features/settings/settings.page.spec.ts`, `src/app/app.spec.ts` | **Passed:** 13 Angular tests across four specs. Includes native-unavailable/error/empty states, plugin boundary, dashboard rows and settings persistence/error validation. |
| Test Room, migration, transaction, cascade and bridge serialization | `android/app/src/androidTest/java/com/rcfitness/app/data/FitnessDatabaseInstrumentedTest.kt`, `android/app/src/androidTest/java/com/rcfitness/app/plugins/DatabaseJsonMapperInstrumentedTest.kt` | **Authored, not run.** Tests cover query sorting/limit, settings, direct-DAO rejection of invalid latitude/longitude, all four valid coordinate boundaries, trigger creation/restoration on fresh/opened/migrated databases, cascade deletes, rollback, migration data preservation and bridge JSON mapping. Run with an emulator/device after Windows Gradle build. |
| Verify web install/build/type-check and Capacitor sync | `README.md` verification record | **Passed in Arena:** Node `24.15.0`, npm `12.0.2`, `npm ci`, `npm run build`, `npm test` (13 passed), `tsc --noEmit -p tsconfig.app.json`, and `npm run cap:sync`. |
| Verify Android build, schema export and native behavior | Windows commands below | **Outstanding.** Arena has no Java/JDK, Android SDK or `adb`; no Gradle resolution, KSP generation, `assembleDebug`, Room instrumentation or native offline empty-state test has run. |
| Keep Phase 2 and excluded behavior out | `src/app/`, `android/app/src/main/`, [Architecture](ARCHITECTURE.md), [README](../README.md) | **Scope preserved.** No GPS collection, location permission prompts, timers, distance/speed/pace/calorie calculations, foreground/background services, maps, tiles, fake workouts, login/backend, second JS-owned workout DB or Phase 2 behavior. Map-provider selection is only a local setting. |

## Windows PowerShell verification commands

From the repository root with Node `24.15.0` and npm `12.0.2` on `PATH`; install JDK 21, Android SDK Platform 37 and SDK Build Tools 36.0.0 through Android Studio:

```powershell
node --version  # v24.15.0
npm --version   # 12.0.2
npm ci
npm run build
npm test
npx cap sync android

$SdkPath = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { throw 'Set ANDROID_HOME or ANDROID_SDK_ROOT to the Windows Android SDK location.' }
$env:ANDROID_HOME = $SdkPath
$env:ANDROID_SDK_ROOT = $SdkPath
java -version  # Must report JDK 21.

Push-Location .\android
.\gradlew.bat --version
.\gradlew.bat :app:dependencies
.\gradlew.bat :app:assembleDebug
Test-Path .\app\schemas\com.rcfitness.app.data.FitnessDatabase\1.json
.\gradlew.bat :app:connectedDebugAndroidTest
Pop-Location
```

The Room schema JSON is generated by KSP during the Android build. Inspect it and commit the actual processor output; do not manually create an identity hash. The connected instrumentation task requires an authorized running emulator/device. A successful `assembleDebug` alone does not prove Room migration/runtime behavior; require passing instrumentation tests as well.

**Current limitation:** Angular verification and Capacitor sync passed. Android dependency resolution, KSP generation, schema export, compilation, instrumentation and physical-device checks did not run here. The feature code and tests are present, but native verification remains a required Windows follow-up. Phase 1 is complete in source only; no Phase 2 work is authorized or included.
