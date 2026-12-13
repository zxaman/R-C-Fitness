import { Injectable } from '@angular/core';
import { Capacitor } from '@capacitor/core';

import { WORKOUT_DATABASE_PLUGIN_NAME, workoutDatabasePlugin } from '../native/workout-database.plugin';
import type { WorkoutSummary } from '../models/workout-summary';

export type RecentWorkoutsResult =
  | { readonly status: 'available'; readonly workouts: readonly WorkoutSummary[] }
  | { readonly status: 'unavailable' }
  | { readonly status: 'error' };

@Injectable({ providedIn: 'root' })
export class WorkoutDatabaseService {
  async getRecentWorkouts(limit = 3): Promise<RecentWorkoutsResult> {
    if (!Capacitor.isPluginAvailable(WORKOUT_DATABASE_PLUGIN_NAME)) {
      return { status: 'unavailable' };
    }

    try {
      const result = await workoutDatabasePlugin.getRecentWorkouts({ limit });
      return { status: 'available', workouts: result.workouts };
    } catch {
      // Keep native/database details out of the UI; the bridge must surface a
      // clear error state rather than treating a failed query as an empty DB.
      return { status: 'error' };
    }
  }
}
