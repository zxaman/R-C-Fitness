import { App } from '@capacitor/app';
import { InjectionToken, Injectable, inject } from '@angular/core';
import { Capacitor, type PluginListenerHandle } from '@capacitor/core';

import type { ActivityType } from '../models/activity-type';
import {
  WORKOUT_TRACKING_PLUGIN_NAME,
  workoutTrackingPlugin,
  type ActiveWorkoutStateResponse,
  type WorkoutTrackingCommandResult,
  type WorkoutTrackingPermissionStatus,
  type WorkoutTrackingPlugin,
  type WorkoutTrackingStateEvent
} from '../native/workout-tracking.plugin';

export type TrackingBridgeResult<T> =
  | { readonly status: 'available'; readonly value: T }
  | { readonly status: 'unavailable' }
  | { readonly status: 'error' }
  | { readonly status: 'busy' };

export interface WorkoutTrackingEnvironment {
  isNativePlatform(): boolean;
  isPluginAvailable(pluginName: string): boolean;
}

export const WORKOUT_TRACKING_PLUGIN = new InjectionToken<WorkoutTrackingPlugin>('WorkoutTrackingPlugin', {
  providedIn: 'root',
  factory: () => workoutTrackingPlugin
});

export const WORKOUT_TRACKING_ENVIRONMENT = new InjectionToken<WorkoutTrackingEnvironment>(
  'WorkoutTrackingEnvironment',
  {
    providedIn: 'root',
    factory: () => ({
      isNativePlatform: () => Capacitor.isNativePlatform(),
      isPluginAvailable: (pluginName) => Capacitor.isPluginAvailable(pluginName)
    })
  }
);

@Injectable({ providedIn: 'root' })
export class WorkoutTrackingService {
  private readonly plugin = inject(WORKOUT_TRACKING_PLUGIN);
  private readonly environment = inject(WORKOUT_TRACKING_ENVIRONMENT);
  private commandPending = false;

  async getPermissionStatus(): Promise<TrackingBridgeResult<WorkoutTrackingPermissionStatus>> {
    return this.read(() => this.plugin.getPermissionStatus());
  }

  async getActiveWorkoutState(): Promise<TrackingBridgeResult<ActiveWorkoutStateResponse>> {
    return this.read(() => this.plugin.getActiveWorkoutState());
  }

  async subscribeToStateChanges(
    listener: (event: WorkoutTrackingStateEvent) => void
  ): Promise<TrackingBridgeResult<PluginListenerHandle>> {
    if (!this.isAvailable()) {
      return { status: 'unavailable' };
    }

    try {
      return {
        status: 'available',
        value: await this.plugin.addListener('workoutStateChanged', listener)
      };
    } catch {
      return { status: 'error' };
    }
  }

  /** App lifecycle events trigger a fresh Room query after foreground/resume. */
  async subscribeToAppState(
    listener: (isActive: boolean) => void
  ): Promise<TrackingBridgeResult<PluginListenerHandle>> {
    try {
      return {
        status: 'available',
        value: await App.addListener('appStateChange', (state) => listener(state.isActive))
      };
    } catch {
      return { status: 'error' };
    }
  }

  startWorkout(activityType: ActivityType): Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>> {
    return this.command(() => this.plugin.startWorkout({ activityType }));
  }

  pauseWorkout(): Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>> {
    return this.command(() => this.plugin.pauseWorkout());
  }

  resumeWorkout(): Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>> {
    return this.command(() => this.plugin.resumeWorkout());
  }

  finishWorkout(): Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>> {
    return this.command(() => this.plugin.finishWorkout());
  }

  discardWorkout(): Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>> {
    return this.command(() => this.plugin.discardWorkout());
  }

  private async read<T>(operation: () => Promise<T>): Promise<TrackingBridgeResult<T>> {
    if (!this.isAvailable()) {
      return { status: 'unavailable' };
    }

    try {
      return { status: 'available', value: await operation() };
    } catch {
      return { status: 'error' };
    }
  }

  private async command(
    operation: () => Promise<WorkoutTrackingCommandResult>
  ): Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>> {
    if (!this.isAvailable()) {
      return { status: 'unavailable' };
    }
    if (this.commandPending) {
      return { status: 'busy' };
    }

    this.commandPending = true;
    try {
      return { status: 'available', value: await operation() };
    } catch {
      return { status: 'error' };
    } finally {
      this.commandPending = false;
    }
  }

  private isAvailable(): boolean {
    return (
      this.environment.isNativePlatform() &&
      this.environment.isPluginAvailable(WORKOUT_TRACKING_PLUGIN_NAME)
    );
  }
}
