# Native dependency compatibility report

**Updated:** 2026-12-13
**Branch:** `arena/bc02fb74-r-c-fitness`
**Status:** **Published-constraints-compatible Room/KSP candidate selected and implemented. The supplied Windows connected-test report records 11/11 passing tests; build/unit task outcomes and the generated schema remain incompletely evidenced.**

## Summary and decision

The checked-in Android platform pins remain Capacitor `9.2.0` / AGP `9.4.1` / Gradle `9.8.2` / JDK target `21` / SDK `37` / min SDK `26`. The implementation uses AGP 9's built-in Kotlin path (documented default KGP `2.2.10`), KSP `2.3.15`, and matching stable Room runtime/compiler `2.8.5`. It does **not** apply `org.jetbrains.kotlin.android`, select KGP `2.5.0`, add Play Services Location, or change an approved version pin.

Official documentation and the reviewed POMs show no published hard conflict for this candidate: the KSP minimums are met, Room's API floor is below min SDK 26, and KSP2 processor compatibility explains why Room compiler's older KSP API coordinate is not by itself a blocker. Arena has no JDK, Android SDK or `adb`. The user reports Windows `:app:assembleDebug` and `:app:testDebugUnitTest` success; the supplied `phase1-test-reports.zip` contains connected instrumentation XML/HTML with 11 tests, 0 failures/errors/skips and exit code 0. The archive contains no build log/APK, unit-test report, or generated Room schema JSON. Its test timestamp (2026-12-15) is future relative to the current Arena date (2026-12-13), so confirm the host clock/provenance before using it as a dated release attestation.

## Candidate matrix

| Component | Official evidence | Decision / verification |
|---|---|---|
| Kotlin/KGP | [Android built-in Kotlin guidance](https://developer.android.com/build/migrate-to-built-in-kotlin): AGP `9.0–9.5` supplies built-in Kotlin with KGP `2.2.10` as its documented runtime/default/minimum. The Kotlin compatibility table lists KGP `2.5.0` as fully supported through Gradle `9.8.1` and AGP `9.4.1`. | Use AGP built-in Kotlin/default KGP `2.2.10`; do not apply the external Kotlin Android plugin. KGP `2.5.0` is unnecessary and Gradle `9.8.2` is one patch beyond its fully supported maximum. |
| KSP `2.3.15` | [Versioned KSP README](https://github.com/google/ksp/blob/2.3.15/README.md): KGP `2.2.10+`, Gradle `8.13+`, AGP `8.12+` minimums (or AGP 9 built-in Kotlin); KSP 2.x is decoupled from Kotlin. Its POM declares KSP API/common artifacts at `2.3.15`. | Added to the Android Gradle build. Published minima are met; exact plugin resolution on this project remains untested. |
| Room `2.8.5` | [AndroidX Room release page](https://developer.android.com/jetpack/androidx/releases/room): stable, matching runtime/compiler example using KSP, Room 2.8.x min SDK 23. Compiler POM references KSP API `2.0.10-1.0.24`; [KSP2 API notes](https://github.com/google/ksp/blob/main/docs/ksp2api.md) state binary compatibility with KSP1 processors. | Added Room runtime/compiler and Room v1 sources. App min SDK 26 meets the published floor. The KSP API coordinate difference alone neither proves conflict nor successful code generation. |
| AGP / Gradle / JDK / SDK | [AGP 9.4 notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes): API 37, Gradle 9.6+, JDK 17+, Build Tools 36.0.0 default. [Gradle 9.8.2 compatibility](https://docs.gradle.org/9.8.2/userguide/compatibility.html) includes JDK 21. | Existing pins are preserved and meet the documented platform floors. No Android project build has run here. |
| Play Services Location `21.4.0` | Google's setup guide lists the coordinate; POM direct edges are recorded in the [investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md). | Not selected or added: Phase 1 does not request location or collect GPS. |

## Implementation added

- `android/build.gradle` loads KSP `2.3.15`; `android/app/build.gradle` applies KSP, adds Room `2.8.5`, and configures Room schema export.
- `FitnessDatabase` is schema version 1 with workout, location, segment and singleton settings entities, enum converters, DAOs, repositories, transaction handling, foreign-key cascades, indexes and SQLite integrity triggers. Production and instrumentation builders share `configureBuilder`, which attaches the migration and trigger callbacks; guards are installed on creation/open and by the bootstrap migration.
- The database builder has an additive/idempotent bootstrap migration and intentionally does not enable destructive migration fallback. The project had no shipped Room schema before v1; later schema changes require explicit migrations and generated schema snapshots.
- `WorkoutDatabasePlugin` is registered in `MainActivity` and exposes recent-workout queries plus settings read/write only. It does not expose GPS tracking/session-start calls.
- Angular dashboard/settings use the typed Capacitor facade; browser preview remains unavailable rather than silently writing to browser storage.
- Android instrumentation tests are under `android/app/src/androidTest/`. The supplied Windows report shows all 9 `FitnessDatabaseInstrumentedTest` cases and both `DatabaseJsonMapperInstrumentedTest` cases passing. These include direct-DAO coordinate constraints/boundaries, cascades, transaction rollback and trigger installation. The migration test calls `MIGRATION_0_1.migrate` directly; it is not a `MigrationTestHelper` or prior-version Room open test. No connected app/plugin UI smoke test is included.

## Verification status and remaining gate

| Check | Status |
|---|---|
| Official documentation/POM review and selection | Completed; details in [the investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md). |
| Node `24.15.0` / npm `12.0.2`; `npm ci` | Passed in Arena using npm-registry binary packages. |
| Angular production build | Passed; initial bundle 536.77 kB raw / 145.54 kB estimated transfer. |
| Angular tests | Passed: 13 tests across four specs. |
| `tsc --noEmit -p tsconfig.app.json` | Passed. |
| `npx cap sync android` | Passed; Capacitor App `9.0.2` was synchronized. |
| Host-side Python `sqlite3` smoke check | Passed: executed migration DDL/indexes and all eight integrity triggers, rejected an invalid coordinate, and verified workout-delete cascades. This does not validate Room schema matching or Android migration execution. |
| Windows `:app:assembleDebug` | User-reported `BUILD SUCCESSFUL`; build log/APK was not included, so not independently inspected. Arena could not run Gradle. |
| Windows `:app:testDebugUnitTest` | User-reported `BUILD SUCCESSFUL`; no unit report was included and there are no `android/app/src/test` sources. Test count/result is unverified. |
| Windows `:app:connectedDebugAndroidTest` | Supplied XML/HTML report: 11 tests passed, 0 failures/errors/skips, exit code `0`. Report timestamp is 2026-12-15, future relative to current Arena date 2026-12-13. |
| Generated Room schema JSON | Not present in the archive or checkout. KSP export is configured under `android/app/schemas/`; generate, review and commit the actual processor-produced snapshot. |

**Conclusion:** The evidence-based candidate is selected and integrated for Phase 1 without changing existing toolchain pins. Arena web checks passed; the supplied Windows instrumentation report records 11 connected tests passing. Windows build/unit-task successes are user-reported but lack build/unit artifacts, the generated schema JSON is missing, and the report timestamp needs confirmation. Migration-helper/version-transition, native plugin invocation and UI/restart checks remain unverified. No GPS, foreground service, timer, calculation, maps, fake workouts, login/backend or Phase 2 feature was introduced. See [the detailed audit](PHASE1-REQUIREMENT-MAP.md).
