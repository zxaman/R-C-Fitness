import { registerPlugin, type PluginListenerHandle } from '@capacitor/core';

import type { ActivityType } from '../models/activity-type';

export const WORKOUT_TRACKING_PLUGIN_NAME = 'WorkoutTracking';

export type WorkoutTrackingCommandStatus =
  | 'started'
  | 'paused'
  | 'resumed'
  | 'finished'
  | 'discarded'
  | 'alreadyTracking'
  | 'activeWorkoutExists'
  | 'noActiveWorkout'
  | 'workoutNotPaused'
  | 'notVisible'
  | 'locationPermissionDenied'
  | 'approximateLocationOnly'
  | 'locationServicesDisabled'
  | 'notificationPermissionDenied'
  | 'serviceError'
  | 'serviceStartFailed';

export interface WorkoutTrackingCommandResult {
  readonly status: WorkoutTrackingCommandStatus;
  readonly workoutId?: string;
  readonly distanceMeters?: number;
  readonly durationSeconds?: number;
  readonly code?: string;
}

export interface WorkoutTrackingPermissionStatus {
  readonly locationAccess: 'precise' | 'approximate' | 'denied';
  readonly locationServicesEnabled: boolean;
  readonly notificationPermission: 'granted' | 'denied' | 'notRequired';
}

export type NativeWorkoutGpsStatus =
  | 'permissionDenied'
  | 'approximateOnly'
  | 'servicesDisabled'
  | 'searching'
  | 'fix'
  | 'poorAccuracy'
  | 'lost';

/** A Room-backed view of the one active native workout, if one exists. */
export interface NativeWorkoutSnapshot {
  readonly id: string;
  readonly activityType: ActivityType;
  readonly status: 'in_progress' | 'paused';
  readonly startTime: number;
  /** Exact accumulated segment milliseconds, calculated with Android elapsedRealtime. */
  readonly elapsedDurationMs: number;
  readonly distanceMeters: number;
  /** Last distance-eligible native GPS speed, or null when none is available. */
  readonly currentSpeedMetersPerSecond: number | null;
  /** Native Room distance divided by accumulated active segment time. */
  readonly averageSpeedMetersPerSecond: number | null;
  /** Native Room distance and active segment time, expressed as seconds per kilometre. */
  readonly averagePaceSecondsPerKm: number | null;
  readonly accuracyMeters: number | null;
  readonly lastLocationAt: number | null;
  readonly gpsStatus: NativeWorkoutGpsStatus;
}

export interface ActiveWorkoutStateResponse {
  readonly workout: NativeWorkoutSnapshot | null;
}

/** Event payload is only an invalidation signal; consumers must query Room again. */
export interface WorkoutTrackingStateEvent {
  readonly changed: true;
}

/** Native Kotlin service boundary; no JavaScript geolocation provider is used. */
export interface WorkoutTrackingPlugin {
  getPermissionStatus(): Promise<WorkoutTrackingPermissionStatus>;
  /** Reads the active session and metrics from Room; it never creates or resumes a session. */
  getActiveWorkoutState(): Promise<ActiveWorkoutStateResponse>;
  /** Subscribe to native Room/service changes; the event is a hint, not a data source. */
  addListener(
    eventName: 'workoutStateChanged',
    listener: (event: WorkoutTrackingStateEvent) => void
  ): Promise<PluginListenerHandle>;
  /** Call directly from a visible, explicit user action; never start tracking on app launch. */
  startWorkout(options: {
    readonly activityType: ActivityType;
  }): Promise<WorkoutTrackingCommandResult>;
  pauseWorkout(): Promise<WorkoutTrackingCommandResult>;
  resumeWorkout(): Promise<WorkoutTrackingCommandResult>;
  finishWorkout(): Promise<WorkoutTrackingCommandResult>;
  discardWorkout(): Promise<WorkoutTrackingCommandResult>;
}

export const workoutTrackingPlugin = registerPlugin<WorkoutTrackingPlugin>(WORKOUT_TRACKING_PLUGIN_NAME);
