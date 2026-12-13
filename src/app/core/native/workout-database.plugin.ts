import { registerPlugin } from '@capacitor/core';

import type { WorkoutSummary } from '../models/workout-summary';

export const WORKOUT_DATABASE_PLUGIN_NAME = 'WorkoutDatabase';

export interface WorkoutDatabasePlugin {
  /** Returns persisted Room rows in descending start-time order. */
  getRecentWorkouts(options: { readonly limit: number }): Promise<{
    readonly workouts: readonly WorkoutSummary[];
  }>;
}

/**
 * Typed JavaScript boundary for the future Android Room plugin.
 * The Kotlin implementation is intentionally not registered until its native
 * dependencies and database operations can be built and tested on Android.
 */
export const workoutDatabasePlugin = registerPlugin<WorkoutDatabasePlugin>(WORKOUT_DATABASE_PLUGIN_NAME);
