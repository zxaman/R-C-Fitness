# Phase 1 requirement-to-location checklist and acceptance audit

**Updated:** 2026-12-13
**Branch under audit:** `arena/bc02fb74-r-c-fitness`
**Status:** Phase 1 acceptance is **not complete**. The Room v1 export is now present in the current tree from main commit `74ec845`; Windows Android build/unit/connected execution and native smoke tests remain unverified.
**Scope:** Phase 1 only. No GPS collection, tracking UI, foreground service, maps, or Phase 2 work is included.

## Evidence and provenance

- **Current Arena web checks:** Node `24.15.0` / npm `12.0.2`. `npm ci` passed; `npm test` passed **16 tests across 5 specs** (app, database service, settings service, dashboard and settings page); `npm run build` passed at 536.77 kB raw / 145.54 kB estimated initial transfer; `tsc --noEmit -p tsconfig.app.json` passed. The new settings-service spec verifies loading/saving through the service boundary and applying only a successfully persisted theme. These are web/unit checks, not native Capacitor/Room runtime checks.
- **Earlier Arena SQLite check:** Host-side Python `sqlite3` executed the migration DDL/indexes and integrity triggers, rejected invalid coordinates, accepted boundary coordinates, restored triggers and preserved rows. This is not Room/KSP schema validation or Android execution.
- **Archived Windows connected report:** The current `phase1-test-reports.zip` comes from main commit `74ec845` and contains Gradle HTML/XML, `test-result.pb`, per-test logcat, device metadata, an exit-code file, and a root `1.json` schema export. `debug/TEST-CPH2185 - 10.xml` records **11 tests, 0 failures, 0 errors, 0 skipped**; `debug/test-result-exit-code.txt` is `0`. The report covers the original 9 database tests and 2 mapper tests listed below—not the tests added in this audit update.
- **Report and schema provenance checked:** Per-test logcat paths name `D:\Projects\R-C-Fitness\android\app\build\outputs\androidTest-results\connected\debug\CPH2185 - 10\...`; `device-info.pb` records device ID `S8CAT8VK4TSS5HZ5` and OPPO/`CPH2185` metadata (including `29` and ARM ABIs). The HTML footer identifies Gradle `9.8.2`. XML time is `2026-12-15T05:50:15` with no timezone marker; report ZIP entries show about 11:20 on 15-Dec, while the archived `1.json` entry is at 11:06:40. The committed `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json`, added on main in commit `74ec845` (2026-12-15 11:40:10 +0530), is byte-identical to that archive entry; its identity hash is `83e5b50516c5100a94c591aa73e42f35`. The times are consistent with the report chronology, but the artifact does not state the XML timezone or authenticate the Windows clock/operator/tested Git SHA. The observed Arena clock and earlier audit commits were also on 15-Dec, while session-level date metadata is 13-Dec. Preserve fresh build/test outputs and source/toolchain versions for release provenance; Arena did not regenerate the schema or run Android Gradle.
- **Windows task summaries without artifacts:** The user reports `:app:assembleDebug` and `:app:testDebugUnitTest` as successful. The ZIP has no build log/APK or unit-test report. The checkout before this update had no `android/app/src/test` source, so the earlier unit task may have been `NO-SOURCE`; its actual Gradle outcome cannot be determined from the ZIP.
- **Current unit-test sources:** This update adds 6 JVM unit test methods in `android/app/src/test`. Source inspection shows the task now has test source files; whether Gradle compiles and executes them remains unverified.
- **KSP schema:** `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json` is present in the current tree from main commit `74ec845` and byte-identical to the updated archive's root `1.json`; identity hash `83e5b50516c5100a94c591aa73e42f35`. This is the checked-in export artifact, not a local KSP run. Arena has no Java/JDK, Android SDK or `adb`; `./gradlew :app:testDebugUnitTest` stops before Gradle starts with `JAVA_HOME is not set and no 'java' command could be found`.

## Requirement status

| Requirement | Implementation / evidence | Audit status |
|---|---|---|
| Preserve pinned web and Capacitor stack | `package.json`, lockfile, Capacitor and Android Gradle files | **Implemented.** Pins remain Capacitor `9.2.0` / AGP `9.4.1` / Gradle `9.8.2` / JDK target `21` / SDK `37` / min SDK `26`. Current Arena web checks passed above. Windows Android build is user-reported but has no archived build artifact. |
| Kotlin/KSP/Room compatibility | [Architecture §9](ARCHITECTURE.md#9-dependency-and-android-compatibility-list), [compatibility report](NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md) | **Selected against published constraints; exact project resolution unverified.** No Gradle dependency/build output was supplied, and Arena cannot start Gradle without Java. |
| Room schema v1, constraints, indexes, cascades and migrations | `android/app/src/main/java/com/rcfitness/app/data/`, Gradle KSP setup and `android/app/schemas/README.md` | **Source implemented; v1 export artifact present.** The committed `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json` from main commit `74ec845` matches the updated archive's root `1.json` and has identity hash `83e5b50516c5100a94c591aa73e42f35`. KSP is configured and the schema directory is included in test assets; Arena did not regenerate the artifact or verify Android code generation. |
| Database creation and trigger lifecycle | `FitnessDatabase.configureBuilder`, `FitnessDatabase.getInstance`, `DatabaseIntegrity`, `DatabaseMigrations.kt` | **Original cases report-backed:** fresh database trigger install and same-version reopen trigger restoration both passed. The reopen case is not a version upgrade. The new persistent settings reopen test is authored but unrun. |
| CRUD, constraints and cascades | Repositories and `FitnessDatabaseInstrumentedTest.kt` | **Partially verified.** Archived tests pass inserts/reads, settings update, parent/segment transaction rollback, cascade deletion, repository validation and direct-DAO latitude/longitude checks including ±90/±180 boundaries. A new workout `@Upsert` update/readback/count assertion is authored but unrun. |
| Room migration safety | `MIGRATION_0_1`, archived direct migration test, `FitnessDatabaseMigrationInstrumentedTest.kt` | The archived test directly invokes `MIGRATION_0_1.migrate`; it is **not** a Room upgrade test. New coverage has two parts: a v1 export/production-open validation, and a `MigrationTestHelper.runMigrationsAndValidate` case that starts from a synthetic unversioned pre-Room fixture and runs Room's registered 0→1 migration while validating against exported v1. This is a genuine Room-managed bootstrap upgrade, not direct migration invocation. No historical Room v0 schema was exported or shipped, so the synthetic fixture does not attest to a previously released Room-to-Room schema transition. Both new tests remain unrun; the required v1 schema export is now present. |
| Capacitor registration and plugin invocation | `MainActivity.java`, `WorkoutDatabasePlugin.kt`, `WorkoutDatabasePluginIntegrationInstrumentedTest.kt` | Source registration is present. A new Android test launches `MainActivity`, verifies the `WorkoutDatabase` `PluginHandle` and exact exposed method set, invokes `saveSettings`, `getSettings`, and `getRecentWorkouts` through `Bridge.callPluginMethod`, and uses an isolated in-memory Room database. **Authored, not executed.** |
| Angular dashboard/settings integration | Dashboard/settings pages, services and `*.spec.ts` | **Web-tested.** 16 Angular tests pass across five specs, including dashboard states, typed database service boundary, settings page editing, and new `SettingsService` load/save/theme behavior. No supplied Windows report exercises the Angular WebView screens. |
| Native settings persistence | `FitnessDatabaseInstrumentedTest.kt` and plugin integration test | A test that saves settings, closes a file-backed Room database, reopens it and checks the row is authored; the bridge test also saves then rereads settings through the registered plugin. Both are **unrun** until the Windows connected suite executes. Full Android UI/process-restart persistence remains unverified. |
| Phase 2 exclusion | `src/app/`, `android/app/src/main/`, [Architecture](ARCHITECTURE.md), [README](../README.md) | **Preserved.** No GPS collection, tracking, foreground service, timer, calculations, maps/tiles, fake workouts, login/backend or Phase 2 feature was added. |

## Archived Windows connected tests — verified results

Evidence files: `phase1-test-reports.zip`, `debug/TEST-CPH2185 - 10.xml`, `debug/index.html`, class/package HTML reports, per-test logcat, `test-result.pb`, `device-info.pb`, and `debug/test-result-exit-code.txt`. These archived results predate the new tests below.

### `FitnessDatabaseInstrumentedTest` — 9/9 passed in the archive

| Test | Coverage indicated by test | Archived result |
|---|---|---|
| `defaultSettingsAreCreatedOnceAndUpdatesPersistInRoom` | Default settings and update/readback in in-memory Room | **PASS** |
| `deletingWorkoutCascadesToLocationAndSegmentRows` | Workout deletion cascades to locations and segments | **PASS** |
| `failedParentAndSegmentWriteRollsBackBothChanges` | Transaction rollback on segment insert failure | **PASS** |
| `bootstrapMigrationPreservesRowsAndRestoresLocationTriggers` | Direct migration invocation preserves row/restores triggers | **PASS**, but not a Room migration-helper test |
| `freshDatabaseInstallsLocationIntegrityTriggers` | Fresh DB has location insert/update triggers | **PASS** |
| `repositoryRejectsInvalidValuesBeforeTheyReachRoom` | Repository validation | **PASS** |
| `databaseTriggersRejectInvalidCoordinatesAndAcceptValidBoundariesThroughDao` | Direct DAO rejects out-of-range latitude/longitude and accepts all four ±90/±180 corners | **PASS** |
| `recentWorkoutsAreSortedAndLimitedByNativeQuery` | Native query ordering and limit | **PASS** |
| `openingExistingDatabaseRestoresTriggersWithoutDroppingWorkoutRows` | Same-version reopen restores triggers and preserves workout | **PASS**, not a version upgrade |

### `DatabaseJsonMapperInstrumentedTest` — 2/2 passed in the archive

| Test | Coverage indicated by test | Archived result |
|---|---|---|
| `unsupportedEnumValuesAreRejectedAtTheNativeBridge` | Reject unsupported enum wire value | **PASS** |
| `settingsJsonRoundTripsEveryPersistedPreferenceAndNullableValue` | Persisted settings/nullable fields JSON round-trip | **PASS** |

## Tests added in this update — source coverage only, not yet run

### Connected Android tests (current source: 16 methods total)

The prior 11 test methods above remain. Five additions are not present in the archive and have **no execution result yet**:

| Test | Intended coverage | Result |
|---|---|---|
| `workoutUpdatesPersistByIdWithoutCreatingDuplicateRows` | Workout update via repository `@Upsert`, readback and row count | **NOT RUN** |
| `settingsSurviveReopeningThePersistentRoomDatabase` | Settings remain stored after closing and reopening a file-backed DB | **NOT RUN** |
| `exportedVersionOneSchemaIsValidatedAndCanBeOpenedByProductionRoom` (`FitnessDatabaseMigrationInstrumentedTest`) | `MigrationTestHelper` creates/validates generated v1 export; production Room opens it, preserves a row and restores triggers | **NOT RUN; requires generated v1 JSON. Schema validation only.** |
| `migrationTestHelperRunsRoomBootstrapMigrationFromUnversionedLegacyFixture` | `MigrationTestHelper.runMigrationsAndValidate` runs registered `MIGRATION_0_1` from a synthetic unversioned legacy fixture, checks row preservation/triggers and validates exported v1 | **NOT RUN; requires generated v1 JSON. No historical Room v0 schema exists; this does not claim a previously shipped Room upgrade.** |
| `mainActivityRegistersPluginAndBridgeCallsPersistSettingsAndReturnRecentRows` | MainActivity registration, exposed method set, bridge invocation, Room-backed settings round-trip and empty query | **NOT RUN** |

The current suite is expected to report 16 connected tests after a successful Windows run. That is a source-derived expected count, not a test result.

### JVM unit tests (6 methods; task not executed)

- `WorkoutRepositoryValidationTest`: `acceptsAConsistentWorkoutRecord`, `rejectsNegativeAndNonFiniteMeasurements`, `rejectsInconsistentWorkoutTimesAndDurations`, `rejectsMismatchedSegmentEndMarkers`.
- `DatabaseConvertersTest`: `everyPersistedEnumRoundTripsItsStableWireValue`, `unsupportedStoredEnumValuesFailInsteadOfSilentlyDefaulting`.

Before this update there were no files under `android/app/src/test`. These tests give `testDebugUnitTest` source inputs, but the Gradle task must run on Windows to prove compilation and execution. The earlier user-reported task success is not an artifact-backed result and may have been `NO-SOURCE` at that time.

## Verification in this turn

- `npm ci` with pinned Node `24.15.0` / npm `12.0.2` — **passed**.
- `npm test` — **passed**, 16 tests across 5 specs.
- `npm run build` — **passed**, 536.77 kB raw / 145.54 kB estimated initial transfer.
- `tsc --noEmit -p tsconfig.app.json` — **passed**.
- Tree-sitter Kotlin syntax parse — **passed**, 26 Android Kotlin source/test files, 0 parse errors. This is not Kotlin compilation.
- `./gradlew :app:testDebugUnitTest` — **could not start**: `JAVA_HOME` unset and no `java` executable. No Android test/build task was executed in Arena.

## Remaining Windows acceptance gates

- [ ] Use JDK 21 and Android SDK Platform 37 / Build Tools 36.0.0; run Gradle dependency resolution and `:app:assembleDebug` with logs/APK retained.
- [ ] Run `:app:testDebugUnitTest`; confirm the six authored unit tests compile and pass (not `NO-SOURCE`). Archive the unit XML/HTML report.
- [ ] Run `:app:connectedDebugAndroidTest` with an emulator/device using the committed v1 export; confirm all five new tests and existing cases pass, and retain fresh XML/HTML/logcat/exit-code artifacts.
- [x] Room v1 export artifact is present at `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json`, added in main commit `74ec845`, with identity hash `83e5b50516c5100a94c591aa73e42f35`; it matches the updated archive's root `1.json` byte-for-byte. Arena did not regenerate it, so processor/build provenance is not independently reproduced here.
- [ ] Run both `MigrationTestHelper` tests using the committed v1 export: schema/production-open validation and the Room-managed 0→1 bootstrap migration from the synthetic unversioned fixture. The latter calls `runMigrationsAndValidate(..., MIGRATION_0_1)` and validates against exported v1; it does not claim to cover a previously shipped Room schema because no historical v0 export exists. The archived direct migration invocation remains **not** an upgrade test.
- [ ] For any fresh Android test run, preserve Gradle/JDK/SDK versions, source commit, device/API details, command/task, local time/zone, XML/HTML/logcat/exit-code, build log and APK. Existing report/Git/container timestamps align on 15-Dec, while the session-declared date is 13-Dec; the report does not authenticate the Windows clock or tested SHA.
- [ ] On-device smoke-test the Angular dashboard's native empty state and settings save/reload across process restart. Unit and Bridge tests do not fully substitute for WebView-to-plugin UI testing.
- [x] Keep Phase 2 and all excluded GPS/tracking features out of scope.

**Conclusion:** The original archive verifies 11 earlier connected tests; five added connected tests—including a `MigrationTestHelper`-driven Room 0→1 bootstrap from a synthetic unversioned fixture—and six JVM unit tests still require Windows execution. Current Angular tests/build/type-check pass. The Room v1 schema artifact is now present and matches the archive export, but Arena cannot regenerate it or run Gradle. No historical Room v0 export exists, so the authored bootstrap test does not claim a previously shipped Room-to-Room transition; the archived direct `MIGRATION_0_1` invocation is still not treated as an upgrade test. Phase 1 is **not marked complete**; Windows build and current test-suite gates remain open.
