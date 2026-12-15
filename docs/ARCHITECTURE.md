# Offline-First Running & Cycling Tracker — Architecture

**Status:** The Angular/Ionic web foundation and Capacitor Java shell are implemented. Official-source review identifies candidate KSP/Room versions, but the exact native dependency resolution and Android build remain unverified; the compatibility gate is open and Room implementation has not been approved.

**Target:** Android

**Scope of this document:** Architecture, implementation plan and status record for the Phase 1 foundation. The native Room schema/bridge, GPS tracking, foreground service and map UI are not implemented or claimed.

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

One typed settings row (or equivalent Room entity) with: `distanceUnit`, `speedUnit`, `theme`, `audioFeedbackEnabled`, `defaultActivity`, `mapProvider` (`osm`/`maptiler`), `mapStyleId`, GPS interval/accuracy preferences, optional `bodyMassKg`, and `updatedAt`. **Do not store the MapTiler key in SQLite.**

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

Compatibility metadata was checked on 2026-12-13 against the requested web toolchain. The host defaults are Node `22.22.3` and npm `10.9.8`; the web install, tests and build used a separately downloaded Node `24.15.0` / npm `12.0.2` runtime, not the host defaults. `npm ci` completed from the committed lockfile. Versions below preserve the approved Angular patch and do not downgrade the specified toolchain.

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
| `vitest`, `jsdom` | `4.1.12`, `28.1.0` | Installed test-runner dependencies; `npm test` passed (3 tests). |

`npm run build` passed with an initial bundle of 525.02 kB raw / 141.47 kB estimated transfer. `npm audit` on 2026-12-13 reported 30 findings (2 low, 15 moderate, 12 high, 1 critical); `npm audit --omit=dev` reported 6 (2 moderate, 4 high). The audit identifies advisories in pinned Angular `21.2.11` and build-tool transitive dependencies, with non-major same-line patch fixes offered by npm. The requested `21.2.11` pin was preserved; do not treat the audit as clean, and obtain approval before changing that pinned version.

Ionic Angular includes Ionic Core and Ionicons; do not add duplicate Ionic packages. Small charts can initially use Angular SVG/CSS, avoiding a chart dependency. MapTiler needs no additional JS SDK for the planned Leaflet tile layer.

### Native Android baseline and compatibility investigation

The checked-in Capacitor Android shell retains its existing pins: Capacitor `9.2.0`, AGP `9.4.1`, Gradle `9.8.2`, Java source/target `21`, compile/target SDK `37`, and min SDK `26`. Capacitor platform generation and `npx cap sync android` completed earlier; this Linux workspace has no JDK or Android SDK, so no Gradle resolution, Android build, schema generation, or native test ran.

The 2026-12-13 official-source review is recorded in [the detailed native compatibility investigation](NATIVE-COMPATIBILITY-INVESTIGATION.md) and [the compatibility report](NATIVE-DEPENDENCY-COMPATIBILITY-REPORT.md). It corrects older report claims about missing KGP documentation, Room stability, and Play Services metadata:

| Candidate / constraint | Official evidence | Assessment |
|---|---|---|
| AGP / Gradle / SDK / JDK baseline | [AGP 9.4 notes](https://developer.android.com/build/releases/agp-9-4-0-release-notes): AGP 9.4 supports API 37, requires Gradle 9.6+ / JDK 17+, and defaults to Build Tools 36.0.0. [Gradle 9.8.2 compatibility](https://docs.gradle.org/9.8.2/userguide/compatibility.html) includes JDK 21 and stable AGP 9.4.1. | Published platform constraints cover the pinned baseline; this is not an app build result. |
| KGP `2.5.0` | [Kotlin compatibility table](https://kotlinlang.org/docs/gradle-configure-project.html): fully supported with Gradle 8.14–9.8.1 and AGP 8.8.2–9.4.1. | AGP is within range; the pinned wrapper 9.8.2 is one patch above the fully supported Gradle maximum. Kotlin allows later Gradle with caveats; this is not proof of failure, but not fully supported. Not selected. |
| AGP built-in Kotlin | [Android built-in Kotlin guidance](https://developer.android.com/build/migrate-to-built-in-kotlin): AGP 9.0–9.5 has runtime/default/minimum KGP 2.2.10; built-in Kotlin replaces `org.jetbrains.kotlin.android`. | This is the AGP default path; do not add an external Kotlin Android plugin. Choosing external KGP 2.5.0 would be a separate build decision. |
| KSP `2.3.15` | [Versioned KSP README](https://github.com/google/ksp/blob/2.3.15/README.md): minimum KGP 2.2.10, Gradle 8.13, AGP 8.12 (or AGP 9.0-alpha14+ with built-in Kotlin); KSP 2.x is decoupled from Kotlin. | Published floors are met, but no exact project/Room compatibility matrix or build result exists. |
| Room `2.8.5` | [AndroidX Room release page](https://developer.android.com/jetpack/androidx/releases/room): stable; Kotlin sample uses matching runtime/compiler with KSP; Room 2.8.x min SDK 23. Compiler POM references KSP API 2.0.10-1.0.24; [KSP2 docs](https://github.com/google/ksp/blob/main/docs/ksp2api.md) describe binary compatibility with KSP1 processors. | Plausible candidate with app min SDK 26, not code-generation/resolution verified. The POM/API difference alone proves neither a conflict nor successful compilation. |
| Play Services Location `21.4.0` | [Google setup guide](https://developers.google.com/android/guides/setup) lists the coordinate and Android API 24+ test-device baseline; [release notes](https://developers.google.com/android/guides/releases) list the June 2026 update. POM direct edges are documented in the investigation. | Candidate metadata is available, but AAR metadata/final dependency resolution were not verified. Location is not needed or authorized for Phase 1. |

The Kotlin/KSP/Room evidence identifies **candidate versions for further verification only**. No Kotlin/KSP/Room dependency, schema, native bridge, database-backed settings, or GPS library is selected or integrated. POM/module metadata and dependency availability do not prove the complete resolved graph or generated Room code. The native compatibility gate remains **open**, and the separate explicit approval required before Room implementation has **not** been obtained. Preserve the approved toolchain; do not implement Room or proceed to Phase 2.

The Google Play Services Location POM `21.4.0` declares Play Services base `18.9.0`, basement `18.9.0`, tasks `18.4.0`, Kotlin stdlib `1.9.0`, and coroutines `1.7.3`. No AAR metadata or complete Gradle-resolved graph is available in this workspace. Since Phase 1 does not collect GPS, do not add this dependency now; reassess only for a separately approved location feature.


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

## 12. Phase 1 implementation checklist — active and authorized

**Scope:** Phase 1 web foundation work is authorized and has proceeded in Linux without access to or dependence on the Windows SDK. The native database implementation remains blocked on the compatibility findings in section 9. Do not implement GPS tracking, background services, maps, tile requests, fake data, or Phase 2 features. For the requirement-to-file mapping and current statuses, see [the Phase 1 requirement map](PHASE1-REQUIREMENT-MAP.md).

### A. Environment and dependency compatibility gate

- [x] Use Node `24.15.0`, npm `12.0.2` and Angular CLI/framework/build/compiler `21.2.11`; keep Angular packages aligned and use TypeScript `5.9.x`, RxJS `7.8.x`, Zone.js `0.16.x`, Ionic Angular `9.1.0` and Capacitor `9.2.0`. The host defaults are Node `22.22.3` / npm `10.9.8`; the verified web workflow used the separate pinned runtime.
- [ ] Verify JDK 21, Android SDK Platform 37, SDK Build Tools 36.0.0 (AGP 9.4 default), and Android Studio compatibility on Windows. The Linux host has no Java or Android SDK, and this does not block the web workflow; no Android compilation is claimed.
- [ ] Close the native compatibility gate. The 2026-12-13 source review identifies candidate KSP `2.3.15` / Room `2.8.5` versions and corrects prior metadata claims, but no exact Gradle dependency resolution, Room code generation or Android build has run. KGP `2.5.0` is one patch outside its fully supported Gradle maximum. No native dependency is selected; preserve the pinned toolchain and obtain the required explicit approval before any Room implementation.
- [ ] Validate the OSM mobile tile-policy requirements and prove the Android WebView sends the planned app-identifying User-Agent and respects provider caching before enabling OSM. This is a later map feature; no tile traffic is enabled in Phase 1.
- [ ] Keep MapTiler key injection on an untracked local/CI source and exclude secrets. `.env.example` is blank/documentary only; no real key or map request exists. Do not store a key in Room or Angular source.

### B. Project and database foundation

- [x] Scaffold the standalone Angular 21.2.11 + Ionic 9.1.0 project with SCSS and Capacitor 9.2.0; install pinned dependencies and retain `package-lock.json`.
- [x] Add/sync the Android Java shell from the Capacitor 9.2.0 template. Template AGP/Gradle/SDK/JDK values are preserved; the Android debug build is not verified.
- [x] Create the Angular shell, lazy route skeleton, responsive shared theme, typed activity/settings models and the Phase 1 feature folders. Remaining route placeholders share a component until their native-backed features are approved. Components remain presentation-focused; Angular has no SQL or JavaScript-owned workout database.
- [ ] Implement Room schema version 1: `workouts`, `workout_locations`, `workout_segments` and `app_settings`, with documented enums/constraints, foreign keys and cascades, indexes, schema export, non-destructive migration and transaction behavior. Blocked by unresolved native compatibility and the missing required implementation approval.
- [ ] Implement and verify the native typed Capacitor-to-Room bridge, including real create/query/update/delete, transaction rollback and cascade tests. Proceed only after the compatibility gate passes and the required explicit approval is obtained. The current TypeScript plugin contract is only a UI integration seam; it is not a Room implementation.
- [ ] Complete the database-backed dashboard. The current UI distinguishes plugin-unavailable and query-error states from an actual database response containing zero workouts; it will show “no workouts yet” only after a successful empty response. No Room plugin exists yet, so the current preview is not database-backed.
- [ ] Add Room-backed settings for units/theme/audio feedback/default activity/map-provider preference/optional body mass. Current settings and map preference routes are placeholders; nothing is persisted in browser storage.
- [x] Add permission-guidance/navigation placeholders without requesting location at startup. Runtime GPS permission flow remains out of scope.

### C. Phase 1 verification and exit criteria

- [x] Run `npm ci`, `npm run build`, `npm test` and `tsc --noEmit -p tsconfig.app.json` using the pinned Node/npm runtime. Production build, strict type check and the three web tests passed.
- [x] Run `npx cap sync android`; the Capacitor Android platform was generated and sync completed.
- [ ] Run the Android debug build with JDK 21 and SDK 37. It was not run on this Linux host; see the PowerShell commands and local SDK prerequisites in [README](../README.md#windows-verification-commands-powershell).
- [ ] Verify Room schema export, fresh-install creation, migration, transaction rollback and workout-to-location/segment cascade deletion on Android. Not performed because no Room implementation/toolchain tuple is approved.
- [ ] Verify an offline, database-backed genuine empty state on Android. Not performed; the current preview correctly reports native storage as unavailable.
- [x] Scan source, generated web assets and tracked/unignored files for credential patterns; none were found and `MAPTILER_API_KEY` is empty. No application logs are persisted, and source inspection found no tile-request/download or geolocation implementation. OSM policy/User-Agent compliance remains unverified.
- [x] Report all passed checks and limitations. Stop after Phase 1; do not begin Phase 2 without separate explicit approval.

**Current result:** Angular/Ionic/Capacitor web foundation, responsive navigation and honest dashboard/feature placeholders are implemented; web build/tests and Capacitor sync passed as recorded in `README.md`. The Java Capacitor shell was generated and synced, but Android compilation/device/database tests were not run. The native Kotlin/Room/KSP/Location compatibility gate is unresolved, so Room schema v1, a functioning database bridge, a database-backed dashboard, settings persistence and Room tests remain unimplemented. No GPS, timers, calculations, fake workouts, maps, tile requests, login/backend, second workout database or Phase 2 behavior was added.
workout database or Phase 2 behavior was added.
