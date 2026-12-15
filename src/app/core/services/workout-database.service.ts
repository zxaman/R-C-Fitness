import { InjectionToken, Injectable, inject } from '@angular/core';
import { Capacitor } from '@capacitor/core';

import {
  WORKOUT_DATABASE_PLUGIN_NAME,
  workoutDatabasePlugin,
  type WorkoutDatabasePlugin
} from '../native/workout-database.plugin';
import type { AppSettings } from '../models/app-settings';
import type { WorkoutSummary } from '../models/workout-summary';

export type RecentWorkoutsResult =
  | { readonly status: 'available'; readonly workouts: readonly WorkoutSummary[] }
  | { readonly status: 'unavailable' }
  | { readonly status: 'error' };

export type SettingsResult =
  | { readonly status: 'available'; readonly settings: AppSettings }
  | { readonly status: 'unavailable' }
  | { readonly status: 'error' };

export type SaveSettingsResult = SettingsResult;

export const WORKOUT_DATABASE_PLUGIN = new InjectionToken<WorkoutDatabasePlugin>('WorkoutDatabasePlugin', {
  providedIn: 'root',
  factory: () => workoutDatabasePlugin
});

export interface WorkoutDatabaseEnvironment {
  isNativePlatform(): boolean;
  isPluginAvailable(pluginName: string): boolean;
}

export const WORKOUT_DATABASE_ENVIRONMENT = new InjectionToken<WorkoutDatabaseEnvironment>(
  'WorkoutDatabaseEnvironment',
  {
    providedIn: 'root',
    factory: () => ({
      isNativePlatform: () => Capacitor.isNativePlatform(),
      isPluginAvailable: (pluginName) => Capacitor.isPluginAvailable(pluginName)
    })
  }
);

@Injectable({ providedIn: 'root' })
export class WorkoutDatabaseService {
  private readonly plugin = inject(WORKOUT_DATABASE_PLUGIN);
  private readonly environment = inject(WORKOUT_DATABASE_ENVIRONMENT);
  async getRecentWorkouts(limit = 3): Promise<RecentWorkoutsResult> {
    if (!this.isAvailable()) {
      return { status: 'unavailable' };
    }
    if (!Number.isInteger(limit) || limit < 1 || limit > 100) {
      return { status: 'error' };
    }

    try {
      const result = await this.plugin.getRecentWorkouts({ limit });
      return { status: 'available', workouts: result.workouts };
    } catch {
      // Keep native/database details out of the UI. Do not turn a failed query
      // into an apparently empty database.
      return { status: 'error' };
    }
  }

  async getSettings(): Promise<SettingsResult> {
    if (!this.isAvailable()) {
      return { status: 'unavailable' };
    }

    try {
      const result = await this.plugin.getSettings();
      return { status: 'available', settings: result.settings };
    } catch {
      return { status: 'error' };
    }
  }

  async saveSettings(settings: AppSettings): Promise<SaveSettingsResult> {
    if (!this.isAvailable()) {
      return { status: 'unavailable' };
    }

    try {
      const result = await this.plugin.saveSettings({ settings });
      return { status: 'available', settings: result.settings };
    } catch {
      return { status: 'error' };
    }
  }

  private isAvailable(): boolean {
    return this.environment.isNativePlatform() && this.environment.isPluginAvailable(WORKOUT_DATABASE_PLUGIN_NAME);
  }
}
