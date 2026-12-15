# Phase 1 requirement-to-location checklist and final audit

**Updated:** 2026-12-13
**Branch under audit:** `arena/bc02fb74-r-c-fitness`
**Scope:** Phase 1 only. No GPS collection, tracking UI, foreground service, maps, or Phase 2 work is included.

## Evidence summary

- **Arena web verification (previous pinned-runtime run):** Node `24.15.0` / npm `12.0.2`; `npm test` passed 13 tests in four specs, production build passed (536.77 kB raw / 145.54 kB estimated initial transfer), `tsc --noEmit -p tsconfig.app.json` passed, and `npm run cap:sync` passed. A host-side Python `sqlite3` DDL smoke check also passed, but it is not a Room/Android test.
- **Windows instrumentation report:** `phase1-test-reports.zip` (added in commit `30edb2d`) contains connected-test HTML and XML. The XML records **11 tests, 0 failures, 0 errors, 0 skipped**, and `test-result-exit-code.txt` contains `0`. The report directory is labelled `CPH2185 - 10`; XML reports device ID `S8CAT8VK4TSS5HZ5`.
- **Report timestamp anomaly:** XML timestamp is `2026-12-15T05:50:15`; HTML says Gradle generated the report on 15-Dec-2026. This is later than the current Arena date, 2026-12-13. The report contents are recorded below, but confirm the Windows machine clock/provenance before using this as a dated release attestation.
- **Windows task results without reports:** The user reports `:app:assembleDebug` and `:app:testDebugUnitTest` as `BUILD SUCCESSFUL`. The ZIP contains no build log/APK and no unit-test report. There are no files under `android/app/src/test`; therefore no unit-test count or result can be independently verified from this checkout. Do not infer that the unit-test task executed tests merely from its successful task status.
- **Room schema export:** No generated `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json` is in this checkout or the ZIP; only `android/app/schemas/README.md` is present. The generated schema and identity hash remain uninspected/uncommitted.

## Requirement status

| Requirement | Implementation / evidence | Audit status |
|---|---|---|
| Preserve pinned web and Capacitor stack | `package.json`, `package-lock.json`, `.nvmrc`, `.npmrc`, `capacitor.config.ts`, `android/build.gradle`, `android/app/build.gradle`, `android/variables.gradle` | **Implemented.** Existing Capacitor `9.2.0` / AGP `9.4.1` / Gradle `9.8.2` / JDK target `21` / SDK `37` / min SDK `26` remain unchanged. Arena web checks passed as listed above. Windows `assembleDebug` is **user-reported successful**, but the Gradle output/APK and actual JDK/SDK version evidence were not included. |
| Kotlin/KSP/Room compatibility | [Architecture §9](ARCHITECTURE.md#9-dependency-and-android-compatibility-list), [compatibility report](NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md) | **Selected and implemented against published constraints.** The user reports Windows build success; the attached archive does not include dependency-resolution or build logs. Treat exact Windows resolution/build as user-reported, not independently inspected. |
| Room v1 schema, constraints, indexes, cascades and migrations | `android/app/src/main/java/com/rcfitness/app/data/`; `android/app/build.gradle`; `android/app/schemas/README.md` | **Source implemented.** Schema version 1 has workout, location, segment and settings entities; FK cascades, validation and SQLite triggers. Destructive fallback is disabled. Instrumentation evidence covers direct-DAO coordinate checks and cascade behavior. **Generated JSON is missing.** Migration test limitations are described below. |
| Database creation and integrity trigger registration | `FitnessDatabase.configureBuilder`, `FitnessDatabase.getInstance`, `DatabaseIntegrity`, `DatabaseMigrations.kt` | **Report-backed for tested cases.** `freshDatabaseInstallsLocationIntegrityTriggers` passes; `openingExistingDatabaseRestoresTriggersWithoutDroppingWorkoutRows` passes. The latter reopens a same-version DB, not a version upgrade. |
| CRUD, constraints and cascades | Repositories and `FitnessDatabaseInstrumentedTest.kt` | **Partially covered.** Workout/settings insert/read and settings update, workout delete with location/segment cascade, transaction rollback, repository validation, and direct-DAO latitude/longitude checks/boundaries passed in the supplied instrumentation report. No explicit workout-update assertion exists. |
| Room migration safety | `MIGRATION_0_1`, `bootstrapMigrationPreservesRowsAndRestoresLocationTriggers` | **Partially covered.** The report shows this test passes; it invokes `MIGRATION_0_1.migrate` directly and checks row preservation/trigger restoration. It does not use `MigrationTestHelper` or verify Room opening a prior-version schema through a real version transition. No prior production Room schema existed. |
| Capacitor plugin registration and Angular integration | `MainActivity.java`, `WorkoutDatabasePlugin.kt`, `workout-database.plugin.ts`, `workout-database.service.ts`, dashboard/settings services and routes | **Source-verified; native end-to-end not tested.** Plugin names match and `MainActivity` registers the plugin; Angular checks native/plugin availability and routes reads/settings through the typed boundary. Mapper tests pass, but there is no instrumentation test invoking the registered plugin through Capacitor or exercising dashboard/settings on-device. Plugin exposes recent-workout reads and settings read/write only; workout writes are not exposed through the bridge in this Phase 1 slice. |
| Dashboard/settings UI | Angular dashboard/settings pages and their specs | **Web-tested.** Arena reports 13 Angular tests passing. The Windows instrumentation report does not test the Angular screens, app restart persistence, or a fresh-device offline empty state. |
| Phase 2 exclusion | `src/app/`, `android/app/src/main/`, [Architecture](ARCHITECTURE.md), [README](../README.md) | **Preserved in source.** No GPS acquisition, tracking, foreground service, calculations, map tiles, fake workout data, login/backend, or Phase 2 feature was added. |

## Windows connected Android instrumentation results

Evidence: `phase1-test-reports.zip`, specifically `debug/TEST-CPH2185 - 10.xml`, `debug/index.html`, the two class HTML reports, the two package HTML reports, and `debug/test-result-exit-code.txt`. The XML and HTML agree on 11 tests: **11 passed, 0 failed, 0 errored, 0 skipped**; task exit code is `0`.

### Room/database tests — `FitnessDatabaseInstrumentedTest` (9/9 passed)

| Test | Coverage indicated by test | Result in XML/HTML |
|---|---|---|
| `defaultSettingsAreCreatedOnceAndUpdatesPersistInRoom` | Defaults and settings update/readback in the same in-memory Room DB | **PASS** |
| `deletingWorkoutCascadesToLocationAndSegmentRows` | Workout deletion cascades to location and segment rows | **PASS** |
| `failedParentAndSegmentWriteRollsBackBothChanges` | Transaction rollback when segment insert fails | **PASS** |
| `bootstrapMigrationPreservesRowsAndRestoresLocationTriggers` | Direct migration invocation preserves a row and reinstalls triggers | **PASS**; not a Room migration-helper/version-transition test |
| `freshDatabaseInstallsLocationIntegrityTriggers` | Fresh DB has location insert/update triggers | **PASS** |
| `repositoryRejectsInvalidValuesBeforeTheyReachRoom` | Repository rejects an invalid workout value | **PASS** |
| `databaseTriggersRejectInvalidCoordinatesAndAcceptValidBoundariesThroughDao` | Direct DAO rejects out-of-range latitude/longitude and accepts all four ±90/±180 boundary pairs | **PASS** |
| `recentWorkoutsAreSortedAndLimitedByNativeQuery` | Recent query ordering and limit | **PASS** |
| `openingExistingDatabaseRestoresTriggersWithoutDroppingWorkoutRows` | Same-version DB reopen restores triggers and preserves a row | **PASS**; does not simulate a version upgrade |

### Capacitor JSON mapper instrumentation — `DatabaseJsonMapperInstrumentedTest` (2/2 passed)

| Test | Coverage indicated by test | Result in XML/HTML |
|---|---|---|
| `unsupportedEnumValuesAreRejectedAtTheNativeBridge` | Unsupported enum value rejected by JSON mapper | **PASS** |
| `settingsJsonRoundTripsEveryPersistedPreferenceAndNullableValue` | Settings JSON fields and nullable values round-trip | **PASS** |

### Missing or unverified Windows test/build evidence

- `:app:testDebugUnitTest`: user reports `BUILD SUCCESSFUL`, but no unit-test HTML/XML is included; `android/app/src/test` contains no test sources. Test count/result is **unverified** (the task may have been `NO-SOURCE`).
- `:app:assembleDebug`: user reports `BUILD SUCCESSFUL`, but no Gradle output, APK, or build report is included. Marked **user-reported**, not independently artifact-verified.
- Generated Room schema JSON / identity hash: **missing** from both the ZIP and repository; schema export itself is not confirmed from an artifact.
- Exact Windows JDK/SDK/Gradle environment versions: **not evidenced** in the ZIP.
- Room migration framework test from an exported prior schema, workout update coverage, registered Capacitor method invocation, native Angular screen flow, persistence after process restart, and offline fresh-install empty-state test: **not covered by the supplied test report**.
- The 11 connected instrumentation test results above are the only per-test Windows results available in the submitted archive. No failures were reported there; missing unit/build/schema artifacts are not treated as passes.

## Arena verification recorded before Windows evidence

- Pinned Node `24.15.0` / npm `12.0.2` web run: `npm test` 13 tests passed across four specs; `npm run build` passed at 536.77 kB raw / 145.54 kB estimated initial transfer; `tsc --noEmit -p tsconfig.app.json` passed; `npm run cap:sync` passed.
- Host-side Python `sqlite3` smoke check passed for migration DDL, trigger enforcement of out-of-range coordinates, valid boundary coordinates, trigger reinstallation and row preservation. This is not Android Room/KSP verification.
- Kotlin syntax parsing passed for 22 Kotlin source/test files in Arena; this is not a Kotlin/Android compile.

## Remaining acceptance work

- [ ] Obtain/retain the `testDebugUnitTest` report or confirm the task was `NO-SOURCE`; add actual unit tests if a unit-test requirement is intended.
- [ ] Commit the actual KSP-generated `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json`; inspect the identity hash and schema before treating schema export as verified.
- [ ] Add a real Room migration test against an exported prior schema/Room migration path when a prior version exists; current bootstrap test invokes the migration object directly.
- [ ] Add an explicit workout-update test if full workout CRUD is an acceptance requirement.
- [ ] Add a native Capacitor-plugin invocation test and on-device dashboard/settings smoke tests if native Angular/bridge integration must be verified end-to-end.
- [ ] Confirm why Windows report timestamps are dated 2026-12-15 while the current Arena date is 2026-12-13 before using them as a dated release attestation.
- [x] Keep Phase 2 out of this branch.

**Audit conclusion:** The supplied Windows XML/HTML provides concrete evidence that all 11 connected instrumentation cases passed, including the coordinate trigger regression. Arena web checks are recorded as passing. Windows `assembleDebug` and `testDebugUnitTest` remain user-reported only; the unit report and generated Room schema JSON are absent. Migration framework upgrade coverage and native plugin/UI end-to-end coverage remain incomplete or unverified. No Phase 2 work is authorized or included.
