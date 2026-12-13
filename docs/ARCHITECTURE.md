# Offline-First Running & Cycling Tracker — Architecture

**Status:** Phase 1 architecture proposal

**Target:** Android

**Scope of this document:** Foundation and design only. It does not claim that GPS tracking, background tracking, maps, or database features have been implemented.

## 1. Confirmed product constraints

- Angular 21, Ionic, TypeScript, Capacitor and Kotlin where native Android behavior is required.
- Workouts, route points, timers, calculations, history and statistics are local-first and do not require internet, login, registration, a subscription or a backend.
- GPS recording must continue when the screen is locked or the app is backgrounded.
- Map basemaps require internet. Users can select OpenStreetMap or MapTiler.
- There are no map-region downloads, tile prefetches, MBTiles packs or app-managed offline tile storage.
- Map-provider settings and attribution are local. GPS route points are not sent to map providers.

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
| `LocationTrackingService` | Converts native location/status events into typed RxJS streams; unsubscribes with component/service lifetime. It is not the Android collector. |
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
| `LocationProvider` | Uses Fused Location Provider where available and Android `LocationManager` as a fallback. Reports real fixes and provider/GPS state; no fabricated positions. |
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

Capacitor Android 8.7.1 package metadata specifies defaults of min SDK 24, compile/target SDK 36, Java source/target 21 and Android Gradle Plugin 8.13.0. Use the matching generated Capacitor Gradle template, JDK 21 and Android SDK 36; review target-SDK permission behavior again when building/releasing.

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
- OSM uses the public tile service only for ordinary interactive display, with visible OpenStreetMap attribution and its current tile-usage policy respected. It has no application SLA and is not a general-purpose bulk tile host. Confirm the mobile/WebView request behavior satisfies its identification and caching rules; if not, use an OSM-data-based tile provider rather than disguising requests. Do not bulk request, prefetch, download regions or build a tile cache.
- MapTiler uses a configured style/tile endpoint and the required MapTiler attribution. Do not add a MapTiler SDK unless Leaflet cannot meet the specific tile/style requirement.
- If there is no connection, show a clear “Map needs internet” state. The workout timer, GPS service, persistence and controls continue; map failure must not pause or stop tracking.
- Normal map rendering necessarily transfers tile images. The app will not offer region downloads or maintain its own offline tile store, and it will not claim that incidental HTTP/WebView cache entries constitute offline maps. Respect provider cache headers; if “no tile bytes may persist at all” is required, resolve that separately because it can conflict with provider cache rules.

### MapTiler key and location privacy risks

A client-side MapTiler key in an APK/WebView is **not a secret**. Environment files and build-time injection prevent accidental source-control exposure but do not protect a key from extraction. Use a public/client key only, apply provider-supported application/origin/style restrictions and quotas, monitor usage, rotate it if abused, and never embed a private/server key. Confirm restrictions work for the production Capacitor origin and Android package; if the provider cannot apply useful mobile restrictions, accept the exposure explicitly or omit MapTiler rather than pretending the key is hidden. Do not log full tile URLs containing the key.

Tile requests disclose the client IP and tile coordinates/viewport to the chosen provider. When the map follows a live workout, tile coordinates can reveal approximate location even though GPS samples are never uploaded. Explain this in privacy information, let users switch providers or hide the basemap, and do not send route geometry or workout records to either provider. Disable Android cloud backup for the private workout database unless an explicit user-controlled backup feature is later approved.

## 9. Dependency and Android compatibility list

Compatibility metadata checked against npm registry on 2026-12-13. Recommended baseline is selected to work with this workspace's Node `v22.22.0` and npm `10.9.8`.

### Required npm packages

| Package | Proposed version line | Notes |
|---|---:|---|
| `@angular/core`, `common`, `compiler`, `forms`, `router`, `platform-browser` | `21.2.27` / aligned `21.2.x` | Keep Angular framework packages aligned. |
| `@angular/cli`, `@angular/build`, `@angular/compiler-cli` | aligned `21.2.x` | Angular CLI/build setup. Compiler metadata accepts TS `>=5.9 <6.1`; Angular build metadata accepts TS `<6.0`, so use TypeScript 5.9.x. |
| `typescript` | `5.9.x` | Satisfies the Angular 21.2 compiler/build ranges. |
| `rxjs` | `7.8.x` | Satisfies Angular and Ionic peer ranges. |
| `zone.js` | `0.16.x` | Angular 21.2 accepts `~0.15` or `~0.16`; choose 0.16.x. |
| `@ionic/angular` | `9.1.0` | Declared peers include Angular >=18, RxJS >=7.5 and Zone.js >=0.13; Angular 21 fits. |
| `@capacitor/core`, `@capacitor/cli`, `@capacitor/android` | `8.7.1` | Keep all Capacitor packages on the same version line; Android peer requires core `^8.7.0`. CLI requires Node >=22. |
| `@capacitor/app` | `8.1.2` | Optional official lifecycle plugin; peer accepts Capacitor >=8. Useful for app resume/state events, not background tracking. |
| `leaflet` | `1.9.4` | Map and route layer. |
| `@types/leaflet` | `1.9.23` | Development types. |
| `sass` | current compatible 1.x | SCSS build support. |

Ionic Angular 9.1.0 already depends on Ionic Core and Ionicons; avoid adding duplicate Ionic packages. Use Angular's built-in SVG/CSS for small charts initially rather than adding a chart library.

### Native Android dependencies

- AndroidX Room runtime/KTX and its Kotlin compiler integration (KSP or the supported compiler plugin chosen by the generated Android template). Pin a mutually compatible Room/Kotlin/KSP set when the Android project is generated; keep schema exports in Git.
- `com.google.android.gms:play-services-location` for `FusedLocationProviderClient`, with the Android platform `LocationManager` fallback. Location fixes do not require internet at workout time. Verify the Google Play services runtime on target phones; fallback remains available on devices without it.
- Capacitor custom Kotlin plugins for tracking and typed Room access. Do not add `@capacitor/geolocation` as the background tracker.

`@capacitor-community/sqlite` 8.1.1 declares a peer range of Capacitor >=8, but it is **not selected**: a JavaScript-owned DB plugin would create a second access path for a service that must persist while the WebView is gone. `androidx.room` remains the sole workout SQLite owner.

Capacitor 9.2.0 exists but its package metadata requires Node >=24. This proposal uses Capacitor 8.7.1 to match the current Node 22 workspace and the verified Capacitor 8 plugin line. If adopting Capacitor 9 is preferred, upgrade Node to 24 and re-run all plugin/Gradle compatibility checks before implementation.

## 10. Technical risks and verification requirements

| Risk | Mitigation / acceptance evidence |
|---|---|
| OEM battery management, Android background-start rules or OS process kill | Start FGS from visible UI; persistent notification; native persistence/recovery; test multiple physical manufacturers and do not promise recovery after force-stop. |
| GPS drift, poor accuracy, location jumps or a slow cold fix without assisted data | Filter using accuracy, elapsed time and plausible activity speed; retain quality metadata; compare recorded route/distance against known routes. GPS does not require internet, but a cold first fix can take longer. |
| Fused provider unavailable | Exercise `LocationManager` fallback on a device without working Play Services. |
| Notification/location permission denial | Permission guidance and explicit blocked/limited state; no silent “tracking” UI. |
| Reboot or time/zone changes | Monotonic segment clock, boot identifier and interrupted recovery; test reboot and manual clock/time-zone changes. |
| SQLite corruption, failed writes or migration | Room transactions, schema exports, migration tests, durable point writes and clear error/recovery UI. Never silently discard a failed location write. |
| Map provider/key limits or service policy changes | Provider adapter, attribution, usage-policy review, restricted public MapTiler key, quotas and a usable OSM alternative. |
| Map request privacy | Explain provider/IP/tile-coordinate disclosure; never include workout route payloads in requests. |
| Battery consumption | Measure 60+ minute runs with screen locked; tune request interval/accuracy and compare modes on physical hardware. |

### Required testing before claiming background tracking works

1. Run on a real Android phone, first online and then with Wi-Fi/mobile data disabled; keep location enabled. Start, pause, resume and finish workouts.
2. Lock/unlock the screen and switch to another app during a 30–60 minute run/ride. Confirm notification remains, fixes continue and saved totals match the database.
3. Use notification pause/finish actions and verify only one service/session exists.
4. Kill the app process and test recovery. Separately issue a force-stop: record that Android intentionally stops the service and verify data survives for recovery after the user relaunches.
5. Reboot during a workout and verify the session is marked interrupted with no invented points/time across the gap.
6. Disable location services, deny precise location and deny notification permission; verify explanations and safe behavior.
7. Compare route shape and measured distance against a known route; inspect rejected points, outliers, pace, speed and elapsed/moving duration.
8. Verify Room migration, transaction rollback and cascade deletion; reopen history and dashboard while offline.
9. Switch OSM ↔ MapTiler online; verify attribution, key restrictions and offline-map-unavailable UI. Confirm there is no region-download UI or app-managed tile store.
10. Measure battery and repeat on more than one Android manufacturer. Browser preview/emulator results do not prove physical-device FGS behavior.

No physical-device results are claimed by this architecture document.

## 11. Implementation checklist and approval gate

### Phase 1 — architecture and foundation

- [x] Confirm Android-only target, Angular/Ionic/Capacitor/Kotlin direction, offline workout constraint, OSM/MapTiler switch, and no offline tiles.
- [x] Document native-owned tracking, Room schema, permissions, map/key risks, folder layout and compatibility baseline.
- [ ] Review and approve this architecture.
- [ ] After approval, scaffold Angular/Ionic/Capacitor with aligned versions and the documented lazy route/folder layout.
- [ ] Add native Room v1 entities/DAOs/migration and typed Capacitor data bridge; verify insert/query/transaction/delete on Android.
- [ ] Add app shell, permission guidance routes, map-provider setting and empty dashboard state without mock workouts or fake GPS.
- [ ] Build the Angular bundle and Android debug APK; record SDK/Gradle versions and test migrations.

### Phase 2 — real workout tracking (blocked until approval)

- [ ] Implement real native location acquisition and permission preflight.
- [ ] Implement the native workout engine, filtering, Haversine distance, speed/pace/calorie estimates and transactional writes.
- [ ] Implement the location foreground service and persistent notification/actions; validate on physical Android devices.
- [ ] Implement active-session recovery and the GPS-off/poor-signal/permission-denied flows.

**Phase 2 must not begin until this architecture is approved.** No critical GPS/background feature is represented by a mock in the proposed design.
