import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { WorkoutTrackingPlugin } from '../native/workout-tracking.plugin';
import {
  WORKOUT_TRACKING_ENVIRONMENT,
  WORKOUT_TRACKING_PLUGIN,
  WorkoutTrackingService,
  type WorkoutTrackingEnvironment
} from './workout-tracking.service';

const permission = {
  locationAccess: 'precise',
  locationServicesEnabled: true,
  notificationPermission: 'granted'
} as const;

const activeWorkoutState = {
  workout: {
    id: 'room-workout-1',
    activityType: 'running',
    status: 'in_progress',
    startTime: 1_800_000_000_000,
    elapsedDurationMs: 18_500,
    distanceMeters: 125,
    currentSpeedMetersPerSecond: 3.2,
    averageSpeedMetersPerSecond: 2.1,
    averagePaceSecondsPerKm: 476.2,
    accuracyMeters: 6,
    lastLocationAt: 1_800_000_000_000,
    gpsStatus: 'fix'
  }
} as const;

const pluginMock = {
  getPermissionStatus: vi.fn<WorkoutTrackingPlugin['getPermissionStatus']>(),
  getActiveWorkoutState: vi.fn<WorkoutTrackingPlugin['getActiveWorkoutState']>(),
  addListener: vi.fn<WorkoutTrackingPlugin['addListener']>(),
  startWorkout: vi.fn<WorkoutTrackingPlugin['startWorkout']>(),
  pauseWorkout: vi.fn<WorkoutTrackingPlugin['pauseWorkout']>(),
  resumeWorkout: vi.fn<WorkoutTrackingPlugin['resumeWorkout']>(),
  finishWorkout: vi.fn<WorkoutTrackingPlugin['finishWorkout']>(),
  discardWorkout: vi.fn<WorkoutTrackingPlugin['discardWorkout']>()
} satisfies WorkoutTrackingPlugin;

const environmentMock = {
  isNativePlatform: vi.fn<WorkoutTrackingEnvironment['isNativePlatform']>(),
  isPluginAvailable: vi.fn<WorkoutTrackingEnvironment['isPluginAvailable']>()
} satisfies WorkoutTrackingEnvironment;

describe('WorkoutTrackingService', () => {
  let service: WorkoutTrackingService;

  beforeEach(() => {
    pluginMock.getPermissionStatus.mockReset();
    pluginMock.getActiveWorkoutState.mockReset();
    pluginMock.addListener.mockReset();
    pluginMock.startWorkout.mockReset();
    pluginMock.pauseWorkout.mockReset();
    pluginMock.resumeWorkout.mockReset();
    pluginMock.finishWorkout.mockReset();
    pluginMock.discardWorkout.mockReset();
    environmentMock.isNativePlatform.mockReset().mockReturnValue(true);
    environmentMock.isPluginAvailable.mockReset().mockReturnValue(true);
    TestBed.configureTestingModule({
      providers: [
        WorkoutTrackingService,
        { provide: WORKOUT_TRACKING_PLUGIN, useValue: pluginMock },
        { provide: WORKOUT_TRACKING_ENVIRONMENT, useValue: environmentMock }
      ]
    });
    service = TestBed.inject(WorkoutTrackingService);
  });

  afterEach(() => TestBed.resetTestingModule());

  it('reads permission and active-session state only through the native plugin', async () => {
    pluginMock.getPermissionStatus.mockResolvedValue(permission);
    pluginMock.getActiveWorkoutState.mockResolvedValue(activeWorkoutState);

    await expect(service.getPermissionStatus()).resolves.toEqual({ status: 'available', value: permission });
    await expect(service.getActiveWorkoutState()).resolves.toEqual({
      status: 'available',
      value: activeWorkoutState
    });
    expect(pluginMock.getPermissionStatus).toHaveBeenCalledOnce();
    expect(pluginMock.getActiveWorkoutState).toHaveBeenCalledOnce();
  });

  it('keeps unsupported platforms separate from an empty Room session', async () => {
    environmentMock.isNativePlatform.mockReturnValue(false);

    await expect(service.getActiveWorkoutState()).resolves.toEqual({ status: 'unavailable' });
    await expect(service.startWorkout('running')).resolves.toEqual({ status: 'unavailable' });
    await expect(service.subscribeToStateChanges(vi.fn())).resolves.toEqual({ status: 'unavailable' });
    expect(pluginMock.getActiveWorkoutState).not.toHaveBeenCalled();
    expect(pluginMock.startWorkout).not.toHaveBeenCalled();
    expect(pluginMock.addListener).not.toHaveBeenCalled();
  });

  it('subscribes to the native invalidation event without treating its payload as a session snapshot', async () => {
    const handle = { remove: vi.fn<() => Promise<void>>().mockResolvedValue() };
    const listener = vi.fn();
    pluginMock.addListener.mockResolvedValue(handle);

    await expect(service.subscribeToStateChanges(listener)).resolves.toEqual({ status: 'available', value: handle });
    expect(pluginMock.addListener).toHaveBeenCalledWith('workoutStateChanged', listener);
    await handle.remove();
    expect(handle.remove).toHaveBeenCalledOnce();
  });

  it('forwards explicit user commands and prevents overlapping native commands', async () => {
    let finishStart!: () => void;
    pluginMock.startWorkout.mockImplementation(() => new Promise((resolve) => {
      finishStart = () => resolve({ status: 'started' });
    }));

    const startPromise = service.startWorkout('cycling');
    await expect(service.pauseWorkout()).resolves.toEqual({ status: 'busy' });
    expect(pluginMock.startWorkout).toHaveBeenCalledWith({ activityType: 'cycling' });
    expect(pluginMock.pauseWorkout).not.toHaveBeenCalled();

    finishStart();
    await expect(startPromise).resolves.toEqual({
      status: 'available',
      value: { status: 'started' }
    });

    pluginMock.pauseWorkout.mockResolvedValue({ status: 'paused' });
    pluginMock.resumeWorkout.mockResolvedValue({ status: 'resumed' });
    pluginMock.finishWorkout.mockResolvedValue({ status: 'finished' });
    pluginMock.discardWorkout.mockResolvedValue({ status: 'discarded' });
    await expect(service.pauseWorkout()).resolves.toMatchObject({ value: { status: 'paused' } });
    await expect(service.resumeWorkout()).resolves.toMatchObject({ value: { status: 'resumed' } });
    await expect(service.finishWorkout()).resolves.toMatchObject({ value: { status: 'finished' } });
    await expect(service.discardWorkout()).resolves.toMatchObject({ value: { status: 'discarded' } });
  });

  it('turns native rejections into an explicit error instead of an empty state', async () => {
    pluginMock.getActiveWorkoutState.mockRejectedValue(new Error('Room unavailable'));
    pluginMock.startWorkout.mockRejectedValue(new Error('service failed'));

    await expect(service.getActiveWorkoutState()).resolves.toEqual({ status: 'error' });
    await expect(service.startWorkout('walking')).resolves.toEqual({ status: 'error' });
  });

  it('re-queries native state when the app lifecycle reports a state change', async () => {
    const listener = vi.fn();
    const result = await service.subscribeToAppState(listener);
    expect(result.status).toBe('available');
    if (result.status !== 'available') return;

    document.dispatchEvent(new Event('visibilitychange'));
    expect(listener).toHaveBeenCalled();
    await result.value.remove();
  });
});
