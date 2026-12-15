# Phase 2 — Workout UI and native tracking integration

**Status:** Implemented on the Arena Phase 2 branch; Angular verification passes. Android Gradle and on-device behavior remain unverified in this environment. This increment is limited to workout start/control, native persisted-state restoration, and live tracking status for running, walking, and cycling.

## Native contract: additions and rationale

The original `WorkoutTracking` plugin exposed `getPermissionStatus()`, `startWorkout({ activityType })`, `pauseWorkout()`, `resumeWorkout()`, `finishWorkout()`, and `discardWorkout()`. It did not expose an active-session query or an event listener, so Angular could not restore a WebView from Room or refresh metrics when the native service persisted a new GPS sample. Two minimal APIs were added:

- `getActiveWorkoutState()` returns `{ workout: snapshot | null }`. The native plugin reads the active Room workout, its timing segments, and its latest location rows in one read transaction. It is used on page entry, after commands, on app resume, and after a WebView recreation. While a session is in progress, the page also polls this native Room query every five seconds so a silent GPS provider can age into the `lost` state; it does not poll any browser location API. `null` means Room confirmed there is no active session; a bridge/database failure remains an error rather than an empty state.
- `addListener('workoutStateChanged', callback)` emits `{ changed: true }` after the foreground service commits a start, pause, resume, finish, discard, automatic safe-pause, or persisted GPS sample. This is intentionally only an invalidation signal: Angular ignores event values and calls `getActiveWorkoutState()` again. Missed, delayed, or transient JavaScript events therefore cannot become the workout source of truth.

The service and bridge communicate through an in-process native event bus. No database table, entity, migration, persisted status, or permission was added for events.

## Snapshot semantics

The native snapshot contains:

- Room workout id, activity, lifecycle status, start time and accumulated distance.
- `elapsedDurationMs`, calculated from `WorkoutSegmentEntity` using `SystemClock.elapsedRealtime()`. Closed segments are summed; for a currently open segment the native monotonic clock supplies the endpoint. Paused intervals have no open segment and are excluded. Angular advances the last native duration using `performance.now()` only while the session is `in_progress`, and reconciles it with each new Room snapshot without moving the displayed clock backwards.
- Current speed from the latest distance-eligible Room location row when that row has a fresh native speed sample; otherwise `null`.
- Average speed and average pace projected in Kotlin from Room distance and accumulated active segment time; both remain `null` until distance and positive active duration support them.
- Last stored horizontal accuracy and location time, plus a typed GPS state.

The GPS state distinguishes `permissionDenied`, `approximateOnly`, `servicesDisabled`, `searching` (no persisted fix yet), `poorAccuracy` (reported accuracy exceeds the existing 35 m engine threshold), `lost` (no recent persisted location for 15 seconds), and `fix`. No UI-side GPS provider, synthetic coordinates, interpolated distance, or generated workout record is used. `navigator.geolocation` is not used.

The existing plugin's visible-action permission flow is retained: `getPermissionStatus()` reports current permission/service state; an explicit Start or Resume lets the native plugin request required permissions and then dispatches to the foreground service. Approximate-only access and disabled location services are reported separately and block Start/Resume in the UI. Notification permission is displayed and handled by the existing native command flow.

## Workout page behavior

`/workout?activity=running|walking|cycling` now loads a responsive workout screen. It exposes Start, Pause, Resume, Finish & save, and a two-step Discard confirmation. The page and singleton facade guard invalid transitions and overlapping commands. A native command result is followed by a Room state query. Native app-resume events trigger another query; if the Capacitor app-state listener is unavailable, window focus and document visibility changes provide the fallback. Unsupported web previews, permission denial, approximate access, disabled services, notification denial, searching, poor accuracy, lost GPS, and native query/command failures are represented explicitly.

## Scope and limitations

- No history, analytics, map, backend, login, background-location permission, or Room schema change was added.
- WebView recreation restoration is supported by querying Room while the native session/service remains available. Process-death and reboot recovery are not implemented; no interrupted-session recovery flow is introduced.
- Current speed can be absent if Android has not provided a speed value on an eligible fix. Pace and average speed remain absent until distance and active duration permit a native calculation.
- Location freshness uses the persisted Android location timestamp; it is a UI quality label, not a guarantee about satellite conditions.

## Verification

Angular service tests cover native availability, persisted-state queries, listener setup, command serialization and failures. Workout-page tests cover selected activity, Room restoration, metrics/status rendering, permission-denied/approximate states, invalid transitions, native event/app-resume re-queries, browser-focus fallback, duplicate taps, and discard confirmation. Native JVM tests cover segment-based monotonic duration, paused-time exclusion, Room-derived averages, persisted speed/accuracy, and GPS-state distinctions. A Capacitor integration test covers plugin registration, empty and persisted-session queries, and the invalidation event.

Arena verification commands: `npm test`, `npm run build`, `./node_modules/.bin/tsc --noEmit -p tsconfig.app.json`, and `git diff --check`. The Android Gradle unit/instrumentation tests could not be run without a JDK/Android environment. Windows JDK 21 / Android SDK Gradle verification and physical-device checks remain outstanding, including permission prompts, notification foreground tracking, GPS acquisition/loss/accuracy, pause-resume timing, Room restoration after WebView recreation, and safe service behavior.
