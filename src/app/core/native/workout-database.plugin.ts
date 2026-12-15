import { registerPlugin } from '@capacitor/core';

import type { AppSettings } from '../models/app-settings';
import type { WorkoutSummary } from '../models/workout-summary';

export const WORKOUT_DATABASE_PLUGIN_NAME = 'WorkoutDatabase';

export interface WorkoutDatabasePlugin {
  /** Returns persisted Room rows in descending start-time order. */
  getRecentWorkouts(options: { readonly limit: number }): Promise<{
    readonly workouts: readonly WorkoutSummary[];
  }>;
  /** Creates the singleton preferences row with native defaults when absent. */
  getSettings(): Promise<{ readonly settings: AppSettings }>;
  /** Saves preferences through the native Room repository. */
  saveSettings(options: { readonly settings: AppSettings }): Promise<{
    readonly settings: AppSettings;
  }>;
}

/** Typed Capacitor boundary. The Android implementation is registered by MainActivity. */
export const workoutDatabasePlugin = registerPlugin<WorkoutDatabasePlugin>(WORKOUT_DATABASE_PLUGIN_NAME);
