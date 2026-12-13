# Offline-First Running & Cycling Tracker — Architecture

**Status:** Architecture refinements incorporated; Phase 1 implementation awaits approval.

**Target:** Android

**Scope of this document:** Architecture and implementation plan only. No runnable app, GPS tracking, foreground service, map UI or database implementation is claimed here.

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

The verified Capacitor Android 9.2.0 template uses Android Gradle Plugin (AGP) 9.4.1, Gradle wrapper 9.8.2, min SDK 26, compile/target SDK 37 and Java source/target 21. Use JDK 21 and install Android SDK Platform 37; use the generated Gradle wrapper rather than independently guessing a Gradle version. Confirm the user's installed Android Studio, JDK and SDK meet these requirements before adding native dependencies. The current coding sandbox has no Java/Android SDK installed, so no Android build is claimed.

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

Compatibility metadata checked on 2026-12-13 against the user-specified target environment: Node.js `24.15.0`, npm `12.0.2` and Angular CLI `21.2.11`. No dependencies have been installed. Versions below do not downgrade the specified Node/npm/Angular CLI.

### npm / web toolchain

| Package/tool | Proposed version | Compatibility finding |
|---|---:|---|
| Node.js | `24.15.0` | Within Angular CLI 21.2.11's `^20.19.0 || ^22.12.0 || >=24.0.0` range and Capacitor CLI 9.2.0's `>=24.0.0` requirement. |
| npm | `12.0.2` | Satisfies Angular CLI's declared npm `>=8.0.0` range. |
| `@angular/cli` and Angular framework/build/compiler packages | `21.2.11` aligned | The requested CLI release exists. Keep core/common/compiler/forms/router/platform-browser/build/compiler-cli on the same patch. |
| TypeScript | `5.9.x` | Angular compiler-cli 21.2.11 accepts `>=5.9 <6.1`; Angular build 21.2.11 accepts `>=5.9 <6.0`, so 5.9.x is the common range. |
| RxJS | `7.8.x` | Satisfies Angular 21 and Ionic's `>=7.5.0` peer requirement. |
| Zone.js | `0.16.x` | Angular 21.2.11 accepts `~0.15.0` or `~0.16.0`; Ionic accepts `>=0.13.0`. |
| `@ionic/angular` | `9.1.0` | Declared Angular peer is `>=18.0.0`; RxJS/Zone.js peers also include the selected ranges. |
| `@capacitor/core`, `@capacitor/cli`, `@capacitor/android` | `9.2.0` | Keep versions aligned. `@capacitor/android` peers on core `^9.2.0`; CLI requires Node >=24, met by 24.15.0. |
| `@capacitor/app` | `9.0.2` | Official lifecycle plugin; peer accepts Capacitor >=9. It is not the GPS tracker. |
| `leaflet`, `@types/leaflet` | `1.9.4`, `1.9.23` | Leaflet route/map layer and TypeScript declarations. |
| `sass` | compatible stable 1.x | SCSS compilation. |

Ionic Angular includes Ionic Core and Ionicons; do not add duplicate Ionic packages. Small charts can initially use Angular SVG/CSS, avoiding a chart dependency. MapTiler needs no additional JS SDK for the planned Leaflet tile layer.

### Native Android compatibility

The Capacitor 9.2.0 Android package/template was inspected. Its current template pins:

| Component | Capacitor 9.2.0 template requirement |
|---|---|
| Android Gradle Plugin | `9.4.1` |
| Gradle wrapper | `9.8.2` |
| Android min SDK | `26` |
| Android compile/target SDK | `37` |
| JDK / Java source target | JDK `21`, Java source/target `21` |

Use those template values unless a verified compatibility issue requires a documented change. The user has not provided installed Android Studio, JDK, SDK or Kotlin/Room versions. The current coding sandbox itself reports Node `22.22.3`, npm `10.9.8`, and no Java or Android SDK; therefore metadata compatibility was checked, but no Android build or local-environment compatibility claim is made.

Before installing native dependencies, Phase 1 must confirm the actual machine has JDK 21 and Android SDK Platform 37 and that its Android Studio/Gradle setup supports AGP 9.4.1. Then select and verify a compatible Kotlin compiler/build integration, Room release and KSP version against that exact AGP/Gradle/JDK combination. The Capacitor starter template is Java-based; adding Kotlin and Room is a separate native-build decision and must pass a minimal Gradle compile/migration smoke test before being accepted. Do not guess or silently fall back to older AGP, SDK, Kotlin or Capacitor versions.

- Use AndroidX Room as the only workout-data SQLite owner, with schema exports and migrations. Do not add `@capacitor-community/sqlite` or a second JavaScript-owned workout database.
- Add `com.google.android.gms:play-services-location` only for the native Fused Location implementation; retain Android `LocationManager` fallback and verify Play Services availability on target phones. GPS fixes do not require internet.
- Implement custom Capacitor 9 Kotlin plugins for the foreground service and typed Room access. Do not use `@capacitor/geolocation` as a substitute for a service.

### Compatibility gate result

Verified from package/template metadata: Node 24.15.0 + npm 12.0.2 + Angular CLI/framework 21.2.11 + Ionic Angular 9.1.0 + Capacitor 9.2.0 are peer/engine-compatible. Capacitor's Android template baseline is known as above. Exact Kotlin/Room/KSP compatibility and the user's installed Android Studio/JDK/SDK remain **pre-install checks**, not assumed facts. No native dependency will be installed until those checks pass.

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

## 12. Phase 1 implementation checklist — approval required

**Phase 1 scope:** establish and verify the application foundation only. Do not implement active GPS tracking or claim background tracking until later phases. No code changes will be made until this exact checklist is approved.

### A. Environment and dependency compatibility gate

- [ ] Run `node --version`, `npm --version` and `ng version`; confirm `v24.15.0`, `12.0.2` and Angular CLI `21.2.11`. Keep Angular framework/build/compiler packages aligned to `21.2.11`; use TypeScript 5.9.x, RxJS 7.8.x and Zone.js 0.16.x.
- [ ] Run `java -version` and `sdkmanager --list` (or inspect SDK Platforms/Tools in Android Studio); confirm JDK 21 and Android SDK Platform/Build Tools 37. Confirm Android Studio can use AGP 9.4.1 and the generated Gradle wrapper 9.8.2; min SDK is 26.
- [ ] Before adding native dependencies, record the exact Kotlin compiler/build integration, Room release, KSP/compiler-plugin version and `play-services-location` version, and verify their published compatibility with AGP 9.4.1, Gradle 9.8.2, JDK 21 and SDK 37. Run a minimal Android compile/migration smoke check before locking them. Do not downgrade the requested toolchain; if a verified incompatibility requires a change, document the evidence and request approval first.
- [ ] Validate the OSM mobile tile-policy requirements and prove the Android WebView sends the planned app-identifying User-Agent and respects provider caching before enabling the OSM provider. This is a Phase 7 feature, but its service choice is a Phase 1 architecture gate.
- [ ] Define `MAPTILER_API_KEY` injection from an untracked local/CI environment source, add secret-file exclusions, and add source/log checks. Never commit or log an actual key; do not put one in Room or Angular source files.

### B. Project and database foundation

- [ ] Scaffold the standalone Angular 21.2.11 + Ionic 9.1.0 project with SCSS and Capacitor 9.2.0; add only the compatible dependencies selected in section 9. Keep `package-lock.json` under version control.
- [ ] Add/sync the Android platform from the Capacitor 9.2.0 template; use the verified AGP/Gradle/JDK/SDK baseline and confirm the debug Android build.
- [ ] Create the documented Angular folder structure, app shell, lazy route skeleton and shared theme. Keep components presentation-focused and use Signals/RxJS through typed service boundaries.
- [ ] Implement Room schema version 1: `workouts`, `workout_locations`, `workout_segments` and `app_settings`, including enums/constraints, foreign keys, cascade deletion, requested indexes, schema export and a non-destructive migration test.
- [ ] Add the typed Capacitor data bridge to Room. Verify create/query/update/delete and transaction behavior on Android; components must not access SQL directly.
- [ ] Add a dashboard shell that queries Room and displays a genuine empty state. Do not seed fake workout records or mock GPS coordinates.
- [ ] Add settings storage for units/theme/default activity and map-provider selection. Do not implement tile requests or map downloads in Phase 1.
- [ ] Add permission-guidance/navigation placeholders without requesting location at startup. The actual runtime GPS permission flow belongs to Phase 2.

### C. Phase 1 verification and exit criteria

- [ ] Run `npm ci`, `npm run build` (or the exact Angular CLI production-build script added to `package.json`) and static/type checks using the pinned toolchain.
- [ ] Run `npx cap sync android`, then `cd android && ./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`) with the verified JDK/SDK/Gradle versions.
- [ ] Verify Room schema export, fresh-install creation, migration behavior, transaction rollback and workout-to-location/segment cascade deletion.
- [ ] Verify the app opens to a database-backed empty state offline; no fake records or GPS provider are present.
- [ ] Verify no MapTiler key is tracked or emitted in logs; record the OSM mobile-policy/User-Agent decision without enabling unverified tile traffic.
- [ ] Report build/test results and any environment limitations. Stop after Phase 1 and request separate approval before Phase 2.

**Approval gate:** wait for approval of this Phase 1 checklist before making application code changes. Phase 2 must not start until Phase 1 is implemented and verified and the user explicitly approves proceeding.
