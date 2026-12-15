import { registerPlugin } from '@capacitor/core';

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

/** Native Kotlin service boundary; no JavaScript geolocation provider is used. */
export interface WorkoutTrackingPlugin {
  getPermissionStatus(): Promise<WorkoutTrackingPermissionStatus>;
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
