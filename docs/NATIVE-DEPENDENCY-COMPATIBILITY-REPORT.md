# Native dependency compatibility report

**Updated:** 2026-12-13
**Branch:** `arena/bc02fb74-r-c-fitness`
**Status:** **Published-constraints-compatible Room/KSP candidate selected and implemented. The archive records 11 passing connected tests from the earlier suite; five added connected tests, six JVM unit tests, a KSP-exported schema, and current Windows build/test artifacts remain unverified.**

## Summary and decision

The checked-in Android platform pins remain Capacitor `9.2.0` / AGP `9.4.1` / Gradle `9.8.2` / JDK target `21` / SDK `37` / min SDK `26`. The implementation uses AGP 9's built-in Kotlin path (documented default KGP `2.2.10`), KSP `2.3.15`, and matching stable Room runtime/compiler `2.8.5`. It does **not** apply `org.jetbrains.kotlin.android`, select KGP `2.5.0`, add Play Services Location, or change an approved version pin.

Official documentation and the reviewed POMs show no published hard conflict for this candidate: KSP minimums are met, Room's API floor is below min SDK 26, and KSP2 processor compatibility means Room compiler's older KSP API coordinate is not by itself a demonstrated blocker. Arena has no JDK, Android SDK or `adb`; `./gradlew :app:testDebugUnitTest` cannot start because Java is absent. The supplied archive contains 11 passing connected-test results for the earlier suite; five new connected tests and six JVM unit tests are authored but unrun. Windows `assembleDebug` and `testDebugUnitTest` successes are user-reported only; the archive has no build log/APK, unit report, or generated Room schema JSON. Report, Git and observed container-clock timestamps align around 15-Dec; the session-declared date is 13-Dec. This is a session/environment clock discrepancy, not evidence by itself that the Windows report is invalid. See the [Phase 1 audit](PHASE1-REQUIREMENT-MAP.md) for provenance details and open acceptance gates.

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
- Android tests are under `android/app/src/androidTest/`. The archived Windows report shows all 9 `FitnessDatabaseInstrumentedTest` and both `DatabaseJsonMapperInstrumentedTest` cases passing. Five additional methods are now authored: workout-update persistence, settings persistence after file-backed DB reopen, exported-v1 `MigrationTestHelper` schema validation/production open, a `MigrationTestHelper.runMigrationsAndValidate` 0→1 Room bootstrap from a synthetic unversioned pre-Room fixture, and a Capacitor Bridge test that verifies MainActivity registration/methods and exercises settings/recent-workout calls against isolated Room. These five have not run. No historical Room v0 export exists, so the synthetic bootstrap fixture does not claim a previously shipped Room-to-Room transition. The prior direct-migration test remains and is not treated as a version-upgrade result.
- Six JVM unit test methods now cover workout/segment validation and enum-converter round trips/rejection. Before this update, `android/app/src/test` was empty; the current sources should prevent `NO-SOURCE`, but Gradle task execution has not been verified.

## Verification status and remaining gate

| Check | Status |
|---|---|
| Official documentation/POM review and selection | Completed; details in [the investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md). |
| Node `24.15.0` / npm `12.0.2`; `npm ci` | Passed in Arena using npm-registry binary packages. |
| Angular production build | Passed; initial bundle 536.77 kB raw / 145.54 kB estimated transfer. |
| Angular tests | Passed: 16 tests across five specs, including SettingsService integration/theme behavior. |
| `tsc --noEmit -p tsconfig.app.json` | Passed. |
| `npx cap sync android` | Passed; Capacitor App `9.0.2` was synchronized. |
| Host-side Python `sqlite3` smoke check | Passed: executed migration DDL/indexes and all eight integrity triggers, rejected an invalid coordinate, and verified workout-delete cascades. This does not validate Room schema matching or Android migration execution. |
| Windows `:app:assembleDebug` | User-reported `BUILD SUCCESSFUL`; build log/APK was not included, so not independently inspected. Arena could not run Gradle. |
| Windows `:app:testDebugUnitTest` | Prior user-reported `BUILD SUCCESSFUL` has no archived unit report and may have been `NO-SOURCE` (the old tree had no `src/test`). Six meaningful unit tests are now authored; the task could not start in Arena because Java/JDK is absent. Windows execution/report remains required. |
| Windows `:app:connectedDebugAndroidTest` | Archived XML/HTML: 11 earlier tests passed, 0 failures/errors/skips, exit code `0`. Five more connected tests are now authored and unrun; current expected source count is 16, not yet an execution result. |
| Generated Room schema JSON | Not in the archive or checkout. KSP export is configured and the schema directory is added as `androidTest` assets. Generate, review and commit the actual KSP output; it is needed by both new MigrationTestHelper tests. |
| Current Arena Gradle attempt | `./gradlew :app:testDebugUnitTest` stopped before Gradle configuration: `JAVA_HOME` unset and no `java` executable. No Android compile, KSP generation, unit task or connected task ran. |

**Conclusion:** The evidence-based candidate is selected and integrated for Phase 1 without changing existing toolchain pins. Arena web checks passed 16 tests across five specs. The archived Windows report verifies 11 tests from the earlier Android suite; all five added connected tests and six JVM unit tests remain unrun. The new suite includes exported-v1 schema validation and a `MigrationTestHelper`-driven Room 0→1 bootstrap from a synthetic unversioned fixture, validated against the v1 export. No historical Room v0 export exists, so it does not attest to a previously shipped Room-to-Room transition; the direct `MIGRATION_0_1` invocation is not counted as equivalent. The KSP schema JSON is missing and Gradle cannot start in Arena. Report/Git/container timestamps align with one another, though not with the session-declared date; the archive does not authenticate the Windows clock or tested source revision. Phase 1 remains open until Windows build, schema generation and current Android tests are verified or explicitly deferred. No GPS, foreground service, timer, calculation, maps, fake workouts, login/backend or Phase 2 feature was introduced. See [the detailed audit](PHASE1-REQUIREMENT-MAP.md).
