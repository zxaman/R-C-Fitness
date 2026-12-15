# Offline-First Running & Cycling Tracker — Architecture

**Current status (2026-12-13):** The Phase 1 Room/database foundation is implemented. The approved Phase 2 workout increment is also implemented: `/workout` now uses a typed Angular tracking facade, native active-session Room query and native invalidation event. Angular checks pass; Android Gradle/device verification remains outstanding. See [Phase 2 workout tracking](PHASE2-WORKOUT-TRACKING.md) for the added contract, snapshot semantics, scope and exact verification limits.

**Phase 1 verification record:** The historical Phase 1 audit recorded 16 web tests, an archived Windows 11/11 connected-test suite, and additional Android tests authored but not run in Arena. The Room v1 schema JSON is present from main commit `74ec845`. See the [Phase 1 audit](PHASE1-REQUIREMENT-MAP.md) for its test provenance and remaining gates.

**Target:** Android

**Scope of this document:** Sections below preserve the original Phase 1 architecture and implementation record. Plans that say GPS tracking, foreground services, timers or Phase 2 are out of scope describe the Phase 1 baseline, not the current Phase 2 increment. The current implemented workout behavior is documented in [PHASE2-WORKOUT-TRACKING.md](PHASE2-WORKOUT-TRACKING.md).

## 1. Confirmed product constraints

- Angular 21, Ionic, TypeScript, Capacitor and Kotlin for native Android behavior.
- Workouts, route points, timers, calculations, history and statistics are local-first and do not require internet, login, registration, a subscription or a backend.
- Kotlin Android `WorkoutForegroundService` is the sole owner of active GPS tracking; Android Room/SQLite is the single source of truth for workout data.
- GPS recording must continue when the screen is locked or the app is backgrounded. No mock GPS coordinates or fake workout records are used by the application.
- The GPS quality indicator uses the accuracy and freshness of actual Android location fixes. Permission denial, disabled location services, no fix and poor accuracy have distinct UI states.
- Map basemaps require internet. Users can select OpenStreetMap or MapTiler.
- There are no map-region downloads, tile prefetches, MBTiles packs or app-managed offline tile storage.
- Map-provider settings and attribution are local. GPS route points are not sent to map providers; ordinary tile requests can disclose the viewed area and client IP.

## 2. System architecture

```text
Ionic / Angular WebView
  ├─ Standalone, lazy-loaded feature routes
  ├─ Signals for screen state; RxJS for native event streams
  ├─ Workout/history/statistics/settings/map-provider facades
  └─ Typed Capacitor plugin wrappers
                   │ commands, queries, events
                   ▼
Kotlin Android layer
  ├─ WorkoutForegroundService (the sole active tracking service)
  ├─ Native location provider (Fused Location + platform fallback)
  ├─ WorkoutEngine and authoritative metric calculations
  ├─ Room repositories over SQLite; versioned migrations
  ├─ Ongoing notification and notification actions
  └─ Recovery and permission-state handling

Online map layer (optional to workouts)
  └─ Leaflet → selected OSM or MapTiler tile source → internet
```

### Architectural invariants

1. **The WebView is not the tracker.** It starts and controls a native session but is not responsible for keeping location updates or writes alive. If JavaScript is paused or the WebView is recreated, the Android service continues to own the session.
2. **One local source of truth.** AndroidX Room uses SQLite for workouts, GPS fixes, active-session segments and settings. Angular accesses it only through typed Capacitor bridge methods; UI components never issue SQL.
3. **No essential network calls.** The `INTERNET` permission is for online map tiles only. It is not checked before starting, pausing, resuming, finishing or viewing a workout.
4. **No fabricated route data.** Distance uses accepted GPS coordinates and a Haversine calculation. Invalid fixes and jumps are retained with a quality flag if useful for diagnosis, but do not add distance or appear in the accepted route.
5. **Metric calculations have one owner.** Native Kotlin is authoritative for distance, speed, pace and calorie estimates so calculations continue when Angular is suspended. Angular displays native results and does not reimplement them.
6. **No offline map feature.** The app will not expose a region-download UI or maintain a tile database. Live tile requests follow the selected provider's terms and HTTP caching directives; the app does not promise that cached tiles will work offline.
7. **GPS quality is measured, not simulated.** The UI receives the reported horizontal accuracy and age of real Android `Location` fixes. It must not display a fabricated signal score or silently count poor fixes.

### Native tracking lifecycle

1. The user selects Running, Walking or Cycling and starts from a visible app screen.
2. Angular performs a permission/location preflight and calls the typed native plugin.
3. Kotlin creates the workout and first active segment transactionally, then starts one location-type foreground service and its notification.
4. The service requests native location fixes. For each fix it validates coordinates, accuracy, timestamp and plausible movement; writes the sample and updates summary metrics in Room; then emits a UI event if the WebView is attached.
5. Pause closes the active segment and removes location updates. Resume creates a new active segment. Finish commits final values and stops the service. Discard removes the workout and its points in one transaction after confirmation.
6. On app resume, Angular queries native persisted state rather than trusting a stale in-memory timer or an event it may have missed.

The initial location request should be tuned on devices (a starting target is a few seconds between fixes with a small movement threshold). Accuracy limits and implausible-jump thresholds are centralized, configurable, and tested; they must not be copied into component code.

## 3. Proposed Angular folder structure

```text
src/
  app/
    app.config.ts
    app.routes.ts
    core/
      models/                 # ActivityType, Workout, LocationFix, Settings
      native/                 # Typed Capacitor plugin definitions/wrappers
      services/               # Application facades; no component-level SQL
      state/                  # Signals and derived UI state
      guards/
    features/
      onboarding/
      dashboard/
      activity-selection/
      workout/
        pages/
        components/
      history/
      workout-detail/
      statistics/
      map-settings/            # OSM/MapTiler choice; no offline map downloads
      settings/
      permissions/
    shared/
      components/
      pipes/
      utilities/
    theme/
      variables.scss
      global.scss
  environments/
    environment.ts
    environment.prod.ts        # Public client config only; never secret storage

android/app/src/main/java/<application-package>/
  plugins/                      # Capacitor bridge plugins
  tracking/
    WorkoutForegroundService.kt
    WorkoutEngine.kt
    location/
    domain/
    notification/
    recovery/
  data/
    FitnessDatabase.kt
    entities/
    dao/
    migrations/
  maps/                         # Online map config only; no tile pack storage
  permissions/
```

Use standalone Angular components and lazy feature routes. Keep activity selection, permission guidance, settings and map-provider selection separate from the active workout screen. The active screen should render only the persisted/native workout state and expose large controls.

## 4. Service responsibilities

### Angular / Capacitor-facing services

| Service | Responsibility |
|---|---|
| `WorkoutService` | Application-level start/pause/resume/finish/discard commands; exposes the current workout through Signals. It does not implement a GPS watcher. |
| `BackgroundTrackingService` | Typed wrapper around native service commands, active-session queries and native workout events. |
| `LocationTrackingService` | Converts native location/status events into typed RxJS streams, including actual accuracy in metres and fix age for the GPS-quality indicator; distinguishes no fix, poor accuracy, permission denial and disabled location services. It is not the Android collector. |
| `DatabaseService` | Typed Capacitor bridge to Room repositories and transactions. No direct DB access from components. |
| `WorkoutHistoryService` | Local history/detail queries, filters, sorts and delete requests. |
| `StatisticsService` | Requests local SQL/Room aggregates for dashboard and analytics; no cloud source. |
| `SettingsService` | Reads/writes typed preferences, including the chosen map provider and units. |
| `MapProviderService` | Creates/switches Leaflet tile layers, online/offline status, attribution and provider-specific configuration. |
| `PermissionService` | Presents the correct permission rationale and reads native permission/location-service state. |

### Kotlin services and repositories

| Native component | Responsibility |
|---|---|
| `WorkoutForegroundService` | Owns the active session while the app is backgrounded; requests location updates, maintains the ongoing notification and handles notification actions. Enforces a single service/session. |
| `LocationProvider` | Uses Fused Location Provider where available and Android `LocationManager` as a fallback. Reports real `Location` fixes, reported accuracy, fix age and provider/services state; no fabricated positions. |
| `WorkoutEngine` | Coordinates active/paused/interrupted/completed states, monotonic timer segments and transactional summary updates. |
| `DistanceCalculationService` | Filters inaccurate fixes/jumps and adds Haversine segment distances only between eligible fixes. |
| `SpeedCalculationService` | Derives current, average and maximum speed from valid fixes and elapsed time, with outlier handling. |
| `CaloriesCalculationService` | Produces an explicitly labelled estimate from activity, duration and locally stored body mass (or a documented fallback if the user skips weight). |
| Room DAOs/repositories | Own all workout, point, segment and settings reads/writes, indexes, transactions and migrations. |
| `RecoveryManager` | Detects stale or rebooted sessions and marks them interrupted; never fills missing time or route points. |

There is intentionally no `OfflineMapService`: offline map-region storage was explicitly removed from scope. Map functionality is online-only and represented by `MapProviderService`.

## 5. GPS data flow and background state

### GPS data flow

```text
Android location provider
  → Kotlin validation and quality classification
  → Room transaction: insert sample + update workout aggregate
  → Capacitor event (best-effort UI update while WebView is alive)
  → LocationTrackingService RxJS stream
  → WorkoutService Signals
  → active workout UI
```

Every persisted location contains latitude, longitude, recorded time, accuracy and optional altitude/speed. Add `distanceEligible`, sequence and rejection metadata so bad fixes are distinguishable from accepted route points. The native database remains authoritative if the UI misses events.

### GPS quality indicator and unavailable states

Expose a typed native status with `permissionDenied`, `locationServicesDisabled`, `searching`, `good`, `fair`, `poor` and `lost` states, plus `accuracyMeters` and `fixAgeMs` when available. The UI should display the actual horizontal accuracy (for example, “±8 m”) and a freshness-aware label. “Good/fair/poor” thresholds are configurable and tested; they are not claimed to be satellite signal bars. A stale fix becomes `lost` based on fix age, not an invented coordinate.

- **Permission denied:** explain why precise location is needed; provide a retry or app-settings route. Do not start a location-dependent session as though it were tracking.
- **Location services disabled:** show a clear warning and an Android location-settings action. If disabled during an active workout, preserve the route, continue the timer and resume fix processing only when real fixes return.
- **No fix yet / GPS unavailable:** show `searching` or `lost`; do not draw or persist placeholder coordinates. An active timer may continue, but no distance is added without eligible fixes.
- **Poor accuracy:** show the reported accuracy and warning; persist the sample with its quality metadata if useful, but do not let it contribute to route distance until it passes the configured filter.

Use the reported `Location.accuracy` value (with `hasAccuracy()` checked) and fix timestamp/elapsed-realtime age. Distance eligibility has its own tested threshold; the display band is not itself the distance filter.

### Screen lock, backgrounding and recovery

- Start a location foreground service from the visible activity, declare the location service type and call `startForeground` promptly.
- The service and Room database do not depend on an Angular timer, JavaScript background task or live WebView.
- Use `SystemClock.elapsedRealtime()` for duration measurement; wall-clock time is for display. Persist active segments/checkpoints and a boot identifier so wall-clock changes do not distort elapsed time.
- On screen unlock/app return, query the native session and latest persisted summary.
- `START_STICKY`/service recreation may improve recovery but is not a guarantee. Android force-stop, OEM task killers, permission revocation, reboot or exhausted battery can interrupt a workout. On detection, preserve existing rows and mark the workout `interrupted`; offer recovery/finalize/discard. A reboot-created gap is never represented as tracked distance.
- Battery-optimization guidance is informational and device-specific. Do not request blanket battery-optimization exemptions by default.

## 6. Android permissions and platform requirements

Request only what the chosen behavior needs. Start tracking from the visible app; do not request background location at onboarding.

| Permission | Use |
|---|---|
| `ACCESS_FINE_LOCATION` | Precise outdoor fixes for active workouts; runtime permission. |
| `ACCESS_COARSE_LOCATION` | Approximate location fallback; runtime permission. Explain that useful distance tracking needs precise access. |
| `FOREGROUND_SERVICE` | Required to run a foreground service. |
| `FOREGROUND_SERVICE_LOCATION` | Declare for the location service type on Android 14+ (API 34+). |
| `POST_NOTIFICATIONS` | Runtime notification permission on Android 13+ (API 33+). The app should explain that an ongoing notification is part of reliable tracking and guide the user if denied. |
| `ACCESS_BACKGROUND_LOCATION` | **Not requested in the initial design.** Add only if a separately approved feature truly needs to start/restart location tracking while the app is not visible; this has additional Android settings and policy requirements. |
| `INTERNET` | Online OSM/MapTiler tiles only. It is not a prerequisite for workout actions. |
| `ACCESS_NETWORK_STATE` | Optional convenience for an online-map-unavailable banner; not needed for tracking. |

The Android manifest must declare a `location` foreground-service type. Start it while the app is visible to comply with Android background-start and while-in-use location restrictions. If notification permission is denied on Android 13+, explain the consequence and provide a settings path; do not silently claim that the ongoing notification is visible.

The generated Capacitor Android 9.2.0 Java shell uses Android Gradle Plugin (AGP) 9.4.1, Gradle wrapper 9.8.2, min SDK 26, compile/target SDK 37 and Java source/target 21. These values apply only when compiling Android; the Linux Angular/Ionic workflow does not use or require the Windows SDK. The shell was generated and synced without an Android build. A later Android compile requires JDK 21 and Android SDK Platform 37; AGP 9.4 documents SDK Build Tools 36.0.0 as its minimum and default. Use the generated Gradle wrapper and do not guess or change its version.

## 7. Initial SQLite schema (Room, version 1)

Store timestamps as UTC epoch milliseconds. Store distance in metres, speed in metres/second, pace in seconds/kilometre and altitude in metres. `averagePaceSecondsPerKm` is nullable for cycling or workouts without a meaningful pace. `status` includes `interrupted` in addition to the requested statuses so paused and unexpectedly stopped workouts are not conflated.

### `workouts`

| Column | Type / rule |
|---|---|
| `id` | TEXT primary key (UUID) |
| `activityType` | TEXT, CHECK: `running`, `walking`, `cycling` |
| `startTime`, `endTime` | INTEGER UTC milliseconds; `endTime` nullable until finalization |
| `durationSeconds`, `movingDurationSeconds` | INTEGER, non-negative; duration is accumulated active time excluding user-paused segments |
| `distanceMeters`, `averageSpeed`, `maximumSpeed` | REAL, non-negative |
| `averagePaceSecondsPerKm` | REAL nullable |
| `calories` | REAL nullable; estimated only |
| `status` | TEXT CHECK: `in_progress`, `paused`, `interrupted`, `completed`, `discarded` |
| `timeZoneId` | TEXT, zone captured at workout start for display/grouping |
| `lastHeartbeatAt` | INTEGER nullable; recovery aid |
| `bootCount` | INTEGER nullable; distinguishes reboot from process recreation |
| `bodyMassKgSnapshot` | REAL nullable; documents input used for calorie estimate |
| `createdAt`, `updatedAt` | INTEGER UTC milliseconds |

### `workout_locations`

| Column | Type / rule |
|---|---|
| `id` | INTEGER primary key |
| `workoutId` | TEXT foreign key to `workouts.id`, `ON DELETE CASCADE` |
| `sequenceNumber` | INTEGER, unique within workout |
| `latitude`, `longitude` | REAL, coordinate range checks |
| `altitude` | REAL nullable, metres |
| `accuracy` | REAL, metres |
| `speed` | REAL nullable, metres/second |
| `recordedAt` | INTEGER UTC milliseconds |
| `distanceEligible` | INTEGER/Boolean; false for a persisted but filtered sample |
| `rejectionReason` | TEXT nullable, diagnostic reason for a rejected sample |

Indexes: `(workoutId, recordedAt)`, `(workoutId, sequenceNumber)` unique, and `recordedAt`. Apply accepted-route ordering by sequence/time, not by arrival order alone.

### `workout_segments`

Persist active intervals separately to make pause/resume and recovery explicit. Columns: `id`, `workoutId` (foreign key, cascade delete), `startedAt`, `endedAt` nullable, `startElapsedRealtimeMs`, `endElapsedRealtimeMs` nullable, and `bootCount`. A process restart during the same boot can recover the current interval; a changed boot count marks it interrupted instead of treating the reboot gap as exercise time.

### `app_settings`

One typed singleton settings row with: `distanceUnit`, `speedUnit`, `theme`, `audioFeedbackEnabled`, `defaultActivity`, `mapProvider` (`osm`/`maptiler`), `mapStyleId`, optional `bodyMassKg`, and `updatedAt`. GPS interval/accuracy preferences are deliberately not included in Phase 1. **Do not store the MapTiler key in SQLite.**

Use Room migrations, foreign keys and transactions. Deleting a workout deletes its points and segments in the same transaction. Add indexes for activity/start-time and start-time history queries. Keep Room schema exports under version control and test each migration against a prior schema; do not use destructive migration in release builds.

## 8. Online map providers (no offline regions)

- Render routes with Leaflet polylines from locally stored accepted points. The polyline itself is local; tile imagery is requested online.
- Provide a `MapProvider` abstraction with `osm` and `maptiler` implementations. Switching providers replaces the Leaflet tile layer and updates the persisted preference and attribution.
- The proposed OSM endpoint is `https://tile.openstreetmap.org/{z}/{x}/{y}.png`. It is conditionally suitable for ordinary interactive mobile display only when the app complies with the [OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/): visible attribution, an identifiable app User-Agent, provider-directed HTTP caching, and no bulk requests, prefetching or offline downloads. The public service has no app SLA and is not a general-purpose tile host.
- Leaflet image requests do not allow a per-request User-Agent, so the Android WebView must append a stable app name/version identifier to its User-Agent. Verify the actual outgoing request on-device before enabling the OSM option. If that identification or any current policy condition cannot be met, do not call the public endpoint; select an OSM-data-based tile host whose mobile terms permit this use instead. Never disguise or spoof the client identity.
- MapTiler uses a configured style/tile endpoint and the required MapTiler attribution. Do not add a MapTiler SDK unless Leaflet cannot meet the specific tile/style requirement.
- If there is no connection, show a clear “Map needs internet” state. The workout timer, GPS service, persistence and controls continue; map failure must not pause or stop tracking.
- Normal map rendering necessarily transfers tile images. The app will not offer region downloads or maintain its own offline tile store, and it will not claim that incidental HTTP/WebView cache entries constitute offline maps. Respect provider cache headers; if “no tile bytes may persist at all” is required, resolve that separately because it can conflict with provider cache rules.

### MapTiler key and location privacy risks

A client-side MapTiler key in an APK/WebView is **not a secret** and can be extracted from the built bundle. Nevertheless, it must never be committed to source control or printed in build/runtime logs. Supply it through a local/CI environment variable (for example `MAPTILER_API_KEY`), keep local secret files ignored, redact CI output, and scan the repository/history before release. Build-time injection prevents accidental source-control exposure; it does not hide the key in the APK.

Use only a public/client key, apply provider-supported application/origin/style restrictions and quotas, monitor usage, and rotate it if abused; never embed a private/server key. Verify restrictions against the production Capacitor origin and Android package. Do not store the key in Room, settings, screenshots, error reports or full logged tile URLs. If MapTiler cannot apply useful restrictions to the mobile client, explicitly accept the public-key exposure or omit that provider rather than claiming the key is secret.

Tile requests disclose the client IP and tile coordinates/viewport to the chosen provider. When the map follows a live workout, tile coordinates can reveal approximate location even though GPS samples are never uploaded. Explain this in privacy information, let users switch providers or hide the basemap, and do not send route geometry or workout records to either provider. Disable Android cloud backup for the private workout database unless an explicit user-controlled backup feature is later approved.

## 9. Dependency and Android compatibility list

Compatibility metadata was reviewed on 2026-12-13 against the requested web and Android toolchains. The host defaults are Node `22.22.3` and npm `10.9.8`; Node `24.15.0` and npm `12.0.2` were provisioned from npm-registry binary packages for web verification. `npm ci` completed from the committed lockfile. Existing Capacitor/AGP/Gradle/SDK/JDK pins remain unchanged; only KSP and Room dependencies were added for the Phase 1 database implementation.

### npm / web toolchain (installed and verified in Linux)

| Package/tool | Selected version | Compatibility / verification |
|---|---:|---|
| Node.js | `24.15.0` | Within Angular CLI 21.2.11's `^20.19.0 || ^22.12.0 || >=24.0.0` range and Capacitor CLI 9.2.0's `>=24.0.0` requirement. Pinned in `.nvmrc` and `package.json`. |
| npm | `12.0.2` | Satisfies Angular CLI's declared npm `>=8.0.0` range. The repo enforces the requested engine range. |
| `@angular/cli` and Angular framework/build/compiler packages | `21.2.11` aligned | Installed from the lockfile; CLI, core/common/compiler/forms/router/platform-browser/build/compiler-cli are aligned. |
| TypeScript | `5.9.3` | Angular compiler-cli 21.2.11 accepts `>=5.9 <6.1`; Angular build 21.2.11 accepts `>=5.9 <6.0`. `tsc --noEmit` passed. |
| RxJS | `7.8.2` | Satisfies Angular 21 and Ionic's `>=7.5.0` peer requirement. |
| Zone.js | `0.16.4` | Angular 21.2.11 accepts `~0.15.0` or `~0.16.0`; Ionic accepts `>=0.13.0`. |
| `@ionic/angular` | `9.1.0` | Installed; declared Angular peer is `>=18.0.0`; RxJS/Zone.js peers include the selected ranges. |
| `@capacitor/core`, `@capacitor/cli`, `@capacitor/android` | `9.2.0` | Installed and aligned. `@capacitor/android` peers on core `^9.2.0`; CLI requires Node >=24. |
| `@capacitor/app` | `9.0.2` | Installed lifecycle plugin; it is not the GPS tracker. |
| `leaflet`, `@types/leaflet` | `1.9.4`, `1.9.23` | Installed for later route/map work; Phase 1 makes no tile requests. |
| `sass` | `1.109.0` | Installed stable Sass 1.x for SCSS. |
| `vitest`, `jsdom` | `4.1.12`, `28.1.0` | Installed test-runner dependencies; `npm test` passed (16 tests across app, dashboard, database/settings services and settings-page specs). |

`npm run build` passed with an initial bundle of 536.77 kB raw / 145.54 kB estimated transfer. `npm test` passed all 16 web tests across five specs, including the `SettingsService` database/theme boundary; `tsc --noEmit -p tsconfig.app.json` passed. `npm audit` on 2026-12-13 reported 30 findings (2 low, 15 moderate, 12 high, 1 critical); `npm audit --omit=dev` reported 6 (2 moderate, 4 high). The audit identifies advisories in pinned Angular `21.2.11` and build-tool transitive dependencies, with non-major same-line patch fixes offered by npm. The requested `21.2.11` pin was preserved; do not treat the audit as clean, and obtain approval before changing that pinned version.

Ionic Angular includes Ionic Core and Ionicons; do not add duplicate Ionic packages. Small charts can initially use Angular SVG/CSS, avoiding a chart dependency. MapTiler needs no additional JS SDK for the planned Leaflet tile layer.

### Native Android baseline and compatibility investigation

The checked-in Capacitor Android shell keeps its approved pins: Capacitor `9.2.0`, AGP `9.4.1`, Gradle `9.8.2`, Java/Kotlin target `21`, compile/target SDK `37`, and min SDK `26`. The implementation selects AGP 9's built-in Kotlin path (documented default KGP `2.2.10`), KSP `2.3.15`, and stable Room runtime/compiler `2.8.5`. It deliberately does not add the external `org.jetbrains.kotlin.android` plugin, KGP `2.5.0`, or Play Services Location.

The selection is based on official documentation and Maven POMs recorded in [the detailed native compatibility investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md) and [the compatibility report](NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md). It meets published KSP minimums and Room's min-SDK floor without changing existing pins. Arena has no JDK/Android SDK and did not run Gradle. The supplied Windows archive records 11 tests from the earlier connected suite; additional tests are authored but unrun. Windows `assembleDebug`/`testDebugUnitTest` success is user-reported, with no build log/APK or unit report supplied. The Room v1 JSON is now present at `android/app/schemas/com.rcfitness.app.data.FitnessDatabase/1.json` from main commit `74ec845`; it matches the updated archive and has identity hash `83e5b50516c5100a94c591aa73e42f35`. Arena did not regenerate it or run Android Gradle. See the [Phase 1 audit](PHASE1-REQUIREMENT-MAP.md) for provenance and remaining verification gates.

| Component | Official evidence | Implementation / verification status |
|---|---|---|
| AGP / Gradle / SDK / JDK baseline | [AGP 9.4 notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes): AGP 9.4 supports API 37, requires Gradle 9.6+ / JDK 17+, and defaults to Build Tools 36.0.0. [Gradle 9.8.2 compatibility](https://docs.gradle.org/9.8.2/userguide/compatibility.html) includes JDK 21. | Existing values are preserved. They meet published platform floors, but this is not an app-build result. |
| Kotlin | [Android built-in Kotlin guidance](https://developer.android.com/build/migrate-to-built-in-kotlin): AGP 9.0–9.5 supplies built-in Kotlin with KGP `2.2.10` as its documented default/minimum; do not apply `org.jetbrains.kotlin.android` on this path. | Built-in Kotlin selected; external KGP `2.5.0` is not needed. Its published fully supported Gradle maximum is `9.8.1`, one patch below the pinned wrapper `9.8.2`. |
| KSP `2.3.15` | [Versioned KSP README](https://github.com/google/ksp/blob/2.3.15/README.md): minimum KGP `2.2.10`, Gradle `8.13`, AGP `8.12` (or AGP 9 built-in Kotlin); KSP 2.x is decoupled from Kotlin. Its POM declares matching `2.3.15` API/common components. | Added to the Android build. Published floors are met; exact project/plugin resolution remains to be run on Windows. |
| Room `2.8.5` | [AndroidX Room release page](https://developer.android.com/jetpack/androidx/releases/room): stable; Kotlin sample uses matching runtime/compiler with KSP; Room 2.8.x min SDK 23. The compiler POM references KSP API `2.0.10-1.0.24`; [KSP2 docs](https://github.com/google/ksp/blob/main/docs/ksp2api.md) describe binary compatibility with KSP1 processors. | Runtime/compiler added with KSP. App min SDK 26 exceeds Room's floor. The v1 schema JSON is now present from main commit `74ec845` and matches the updated archive; Arena did not regenerate it or verify generated code/project compilation. The POM/API difference alone is neither a demonstrated conflict nor proof of successful processing. |
| Play Services Location `21.4.0` | Google's setup guide lists the coordinate; its POM edges are documented in the investigation. | Not added. GPS/location acquisition is explicitly out of scope for Phase 1. |

Implementation details and boundaries:

- `FitnessDatabase` declares schema version 1 and entities for workouts, locations, active-session segments, and the singleton app-settings row. `configureBuilder` is shared by production and instrumented tests so the registered migration callback and integrity lifecycle are applied consistently. SQLite triggers are installed on fresh creation and database open; direct DAO inserts remain constrained without repository validation. SQLite treats `user_version` 0 as a fresh database and calls Room's creation path, so the registered 0→1 migration is not a supported upgrade path for existing unversioned files. Repositories validate records and Room transactions/foreign keys provide atomic writes and cascades. No location source, tracker, timer, calculations, or mock workout data is included.
- `WorkoutDatabasePlugin` exposes only the Phase 1 bridge methods `getRecentWorkouts`, `getSettings`, and `saveSettings`; it is registered in `MainActivity`. Angular dashboard/settings call this typed Capacitor boundary. There is no browser database or second JavaScript-owned store.
- Schema export is enabled through KSP at `android/app/schemas/`; the v1 JSON from main commit `74ec845` matches the updated archive export. It has not been regenerated in Arena, and the first Android build/KSP task is still unverified. See `android/app/schemas/README.md` for provenance.
- Android tests are under `android/app/src/androidTest/`. The archived Windows report records 9/9 `FitnessDatabaseInstrumentedTest` and 2/2 `DatabaseJsonMapperInstrumentedTest` cases passing (11 total). Five additional tests are authored but unrun: workout update, file-backed settings persistence after reopen, exported-v1 `MigrationTestHelper` schema validation/production open, fresh file-backed database creation through the production builder, and a Bridge invocation test for MainActivity plugin registration/methods/settings/recent rows. The fresh-database test is not a migration test: Room treats `user_version` 0 as an uninitialized database, and no historical Room v0 schema or supported v0 upgrade path exists. Six JVM unit tests cover repository validation and enum converters. No Android compile/test task ran in Arena because Java/JDK and Android SDK are absent.

The Google Play Services Location POM `21.4.0` declares Play Services base `18.9.0`, basement `18.9.0`, tasks `18.4.0`, Kotlin stdlib `1.9.0`, and coroutines `1.7.3`. It remains unselected because Phase 1 does not collect GPS. Reassess only for a separately authorized location feature.

## 10. Technical risks and verification requirements

| Risk | Mitigation / acceptance evidence |
|---|---|
| OEM battery management, Android background-start rules or OS process kill | Start FGS from visible UI; persistent notification; native persistence/recovery; test multiple physical manufacturers and do not promise recovery after force-stop. |
| GPS drift, poor accuracy, location jumps or a slow cold fix without assisted data | Filter using real accuracy, elapsed time and plausible activity speed; retain quality metadata; compare recorded route/distance against known routes. GPS does not require internet, but a cold first fix can take longer. |
| Misleading GPS signal indicator | Display Android's reported horizontal accuracy and fix age; separate no-fix, stale/lost, poor accuracy, permission-denied and services-disabled states. Never synthesize signal values. |
| Fused provider unavailable | Exercise `LocationManager` fallback on a device without working Play Services. |
| Notification/location permission denial | Permission guidance and explicit blocked/limited state; no silent “tracking” UI. |
| Reboot or time/zone changes | Monotonic segment clock, boot identifier and interrupted recovery; test reboot and manual clock/time-zone changes. |
| SQLite corruption, failed writes or migration | Room transactions, schema exports, migration tests, durable point writes and clear error/recovery UI. Never silently discard a failed location write. |
| OSM mobile tile policy or service availability | Identify the app in WebView requests, honor attribution/cache directives, avoid bulk requests and verify actual on-device requests; retain MapTiler as a selectable alternative. |
| Map provider/key limits or service policy changes | Provider adapter, attribution, restricted public MapTiler key, quotas and a usable OSM alternative. |
| Map request privacy / key leakage | Explain provider/IP/tile-coordinate disclosure; never send workout routes; keep key out of source control and logs and verify release restrictions. |
| Battery consumption | Measure 60+ minute runs with screen locked; tune request interval/accuracy and compare modes on physical hardware. |

### Required testing before claiming background tracking works

1. Run on a real Android phone, first online and then with Wi-Fi/mobile data disabled; keep location enabled. Start, pause, resume and finish workouts.
2. Lock/unlock the screen and switch to another app during a 30–60 minute run/ride. Confirm notification remains, fixes continue and saved totals match the database.
3. Use notification pause/finish actions and verify only one service/session exists.
4. Kill the app process and test recovery. Separately issue a force-stop: record that Android intentionally stops the service and verify data survives for recovery after the user relaunches.
5. Reboot during a workout and verify the session is marked interrupted with no invented points/time across the gap.
6. Disable location services, deny precise location and deny notification permission; verify separate explanations, settings actions and safe behavior. Feed real fixes with known reported accuracies and stale/no-fix intervals on device; confirm the indicator shows actual accuracy and never fabricates a quality value.
7. Compare route shape and measured distance against a known route; inspect rejected points, outliers, pace, speed and elapsed/moving duration.
8. Verify Room migration, transaction rollback and cascade deletion; reopen history and dashboard while offline.
9. Switch OSM ↔ MapTiler online; verify attribution, the OSM mobile User-Agent/cache policy, MapTiler key restrictions and offline-map-unavailable UI. Scan source, build logs and release artifacts for an unintended committed/logged key. Confirm there is no region-download UI or app-managed tile store.
10. Measure battery and repeat on more than one Android manufacturer. Browser preview/emulator results do not prove physical-device FGS behavior.

No physical-device results are claimed by this architecture document.

## 11. Eight-phase development roadmap

1. **Foundation:** Angular/Ionic/Capacitor project, Android shell, navigation, theme, folder structure and Room schema/migrations. Dashboard starts from real local queries and an empty state; no fake workout data.
2. **Basic workout tracking:** Real location permission flow and native location acquisition for running, walking and cycling; the Kotlin location Foreground Service is already the sole owner of GPS collection, even while the UI is visible. Add timer, accuracy filtering, Haversine distance, speed/pace/calorie calculations and Room persistence; initially verify the tracking path while the app is foregrounded.
3. **Reliable Android background tracking:** Harden the same Foreground Service for screen-lock/app-switch lifecycle, location service type/permissions, persistent notification/actions, process restart and physical-device background tests. Do not introduce a JavaScript GPS watcher.
4. **Recovery and reliability:** Process/service termination, interrupted sessions/reboot, GPS unavailable/poor accuracy, permission/location-services changes, duplicate-service protection, database failures and battery testing.
5. **Workout history and details:** Local history, route details, filters/sorts, transactional deletion and route rendering.
6. **Statistics and analytics:** Daily/weekly/monthly/lifetime summaries, activity totals, records, frequency and offline charts from Room data.
7. **Online maps and provider switching:** Leaflet with selectable OSM/MapTiler live tile layers, attribution, OSM mobile-policy validation and protected MapTiler-key handling. No map downloads, prefetch or app-managed tile storage.
8. **Production hardening and release:** Permission/privacy review, migration and failure hardening, physical-device test matrix, battery/performance checks, release signing and APK validation.

This eight-gate plan retains the requested scope while separating recovery from background-service work and history from analytics. Map functionality is online-only by decision.

## 12. Phase 1 implementation checklist — authorized scope

**Scope:** The user authorized completing the remaining Phase 1 native database, bridge, dashboard and settings work after reviewing official compatibility evidence. The implementation keeps all existing Android pins and stops before GPS tracking/Phase 2. For requirement-to-file locations and verification commands, see [the Phase 1 requirement map](PHASE1-REQUIREMENT-MAP.md).

### A. Compatibility and dependencies

- [x] Review official Kotlin/AGP built-in Kotlin, KSP, Room, AGP, Gradle, and exact published POM evidence. Select AGP 9 built-in Kotlin/KGP `2.2.10` default + KSP `2.3.15` + Room `2.8.5` without an external Kotlin Android plugin or changing Capacitor `9.2.0`, AGP `9.4.1`, Gradle `9.8.2`, JDK target `21`, SDK `37`, or min SDK `26`.
- [x] Add KSP and matching Room runtime/compiler to Android Gradle configuration; enable schema export under `android/app/schemas/`.
- [ ] On Windows, verify JDK 21, Android SDK Platform 37, SDK Build Tools 36.0.0 (AGP 9.4 default), Android Studio, full Gradle dependency resolution, KSP processing, and Android compilation. Published constraints do not replace this verification.
- [x] Commit the Room v1 schema JSON under `android/app/schemas/`; main commit `74ec845` supplies it and the archive contains an identical `1.json` entry. Identity hash: `83e5b50516c5100a94c591aa73e42f35`. The Arena workspace has no JDK/Android SDK, so it did not regenerate or independently verify the processor output.
- [ ] Validate OSM mobile tile-policy requirements and WebView User-Agent/cache behavior before enabling OSM in a later map feature. Phase 1 makes no map requests.
- [x] Keep the MapTiler key out of the database and source; no real key or map request is configured.

### B. Phase 1 data and application features

- [x] Preserve the standalone Angular/Ionic/Capacitor web foundation and generated Android Java shell.
- [x] Implement Room schema version 1 entities, enum converters, indexes, foreign keys/cascades, integrity triggers, DAOs, and repositories for workouts, location rows, segments and singleton app settings. The source is under `android/app/src/main/java/com/rcfitness/app/data/`.
- [x] Disable destructive Room fallback. `MIGRATION_0_1` remains registered, but SQLite treats `user_version` 0 as an uninitialized database, so it is not a supported upgrade path for an existing unversioned file. The app has no historical Room v0 schema; later releases must add and test explicit migrations from real versioned schemas.
- [x] Implement/register the Kotlin `WorkoutDatabase` Capacitor plugin from `MainActivity`; its Phase 1 surface is recent-workout queries and settings read/write only. It performs database work off the UI thread and does not expose tracking/location-start commands.
- [x] Connect the Angular dashboard to Room-backed recent rows, preserving loading, native-unavailable, query-error, genuine-empty and populated states.
- [x] Replace the settings placeholder with native-backed unit/theme/audio/default-activity/map-preference/body-mass controls. Theme preference is applied in the app; map choice is only stored and does not request tiles.
- [x] Keep Angular limited to the typed bridge; no SQL, browser persistence or second JavaScript-owned workout database was added. No fake workout rows are created by the application.
- [x] Keep GPS acquisition, location permissions, timers, distance/speed/pace/calorie calculations, foreground/background services, maps/tile requests, login/backend and Phase 2 out of scope.

### C. Verification and exit criteria

- [x] Using Node `24.15.0` / npm `12.0.2`, run `npm ci`, `npm run build`, `npm test`, and `tsc --noEmit -p tsconfig.app.json`. The production build passed at 536.77 kB raw / 145.54 kB estimated initial transfer; all 16 Angular tests across five specs passed; strict app type-check passed.
- [x] Run `npm run cap:sync` (`cap sync android`) after dependency installation; Capacitor App `9.0.2` was detected and sync passed. Generated web assets remain build output, not committed source.
- [x] Add Android test sources for database operations, coordinate triggers, cascades, rollback, update persistence, settings reopen, exported-v1 validation, fresh production database creation, registered Capacitor Bridge calls, JSON mapping and JVM validation/converters. The previous Windows report verifies only the original 11 connected tests; the new five connected tests and six JVM unit tests are not yet executed.
- [x] Inspect the Windows archive: its XML records 11 tests passed, 0 failures/errors/skips and exit code 0. User-reported `:app:assembleDebug` / `:app:testDebugUnitTest` successes have no archived build/unit artifacts. Before this update `src/test` was empty; it now contains six unit methods. Gradle could not start in Arena (`JAVA_HOME` unset/no `java`), so no current task result is claimed. Timestamp/provenance analysis is in [the Phase 1 audit](PHASE1-REQUIREMENT-MAP.md).
- [ ] On Windows, run the current unit/connected suite, provide build/test artifacts, verify the committed Room v1 schema against the KSP task output, execute the exported-v1 `MigrationTestHelper` schema validation and production-open test, the fresh production database test, and plugin invocation. No test claims a version-0 upgrade: an existing `user_version` 0 file follows Room's creation path, and no historical Room v0 schema exists. The archived direct migration-object test is not equivalent.
- [ ] Verify the Android dashboard returns a successful empty Room result offline on a fresh install and that settings survive app restart. The browser preview correctly reports the native plugin as unavailable.
- [ ] Run the Phase 1 source/secret scan after final edits. No MapTiler key is configured; OSM/User-Agent compliance is deferred.
- [x] Stop after Phase 1; do not add Phase 2 without separate explicit authorization.

**Current result:** Room v1 source, Kotlin bridge, repositories/tests, Angular dashboard and Room-backed settings are implemented. Arena web install/build/type-check and all 16 Angular tests passed. The Windows archive verifies 11 earlier connected Android tests; five added connected tests and six JVM unit tests remain unrun. The attempted Android Gradle unit task could not start because Java/JDK is absent. The committed Room v1 schema JSON is present, but Arena did not regenerate it or run KSP. Windows build/test artifacts, current native test execution, and on-device WebView UI/restart smoke tests remain open. The archive timestamps and commit chronology align internally but do not authenticate the Windows clock/source revision; see the [Phase 1 requirement audit](PHASE1-REQUIREMENT-MAP.md). No GPS, timers, calculations, foreground services, maps, tile requests, fake workouts, login/backend, second JavaScript database or Phase 2 behavior was added.
