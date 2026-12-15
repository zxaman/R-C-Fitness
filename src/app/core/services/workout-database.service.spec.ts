import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { AppSettings } from '../models/app-settings';
import type { WorkoutSummary } from '../models/workout-summary';
import type { WorkoutDatabasePlugin } from '../native/workout-database.plugin';
import {
  WORKOUT_DATABASE_ENVIRONMENT,
  WORKOUT_DATABASE_PLUGIN,
  WorkoutDatabaseService,
  type WorkoutDatabaseEnvironment
} from './workout-database.service';

const settings: AppSettings = {
  distanceUnit: 'kilometers',
  speedUnit: 'kilometers-per-hour',
  theme: 'system',
  audioFeedbackEnabled: false,
  defaultActivity: 'running',
  mapProvider: 'osm',
  mapStyleId: null,
  bodyMassKg: null,
  updatedAt: 1_800_000_000_000
};

const workout: WorkoutSummary = {
  id: 'workout-a',
  activityType: 'running',
  startTime: 1_800_000_000_000,
  endTime: null,
  durationSeconds: 0,
  distanceMeters: 0,
  status: 'in_progress'
};

const pluginMock = {
  getRecentWorkouts: vi.fn<WorkoutDatabasePlugin['getRecentWorkouts']>(),
  getSettings: vi.fn<WorkoutDatabasePlugin['getSettings']>(),
  saveSettings: vi.fn<WorkoutDatabasePlugin['saveSettings']>()
} satisfies WorkoutDatabasePlugin;

const environmentMock = {
  isNativePlatform: vi.fn<WorkoutDatabaseEnvironment['isNativePlatform']>(),
  isPluginAvailable: vi.fn<WorkoutDatabaseEnvironment['isPluginAvailable']>()
} satisfies WorkoutDatabaseEnvironment;

describe('WorkoutDatabaseService', () => {
  let service: WorkoutDatabaseService;

  beforeEach(() => {
    pluginMock.getRecentWorkouts.mockReset();
    pluginMock.getSettings.mockReset();
    pluginMock.saveSettings.mockReset();
    environmentMock.isNativePlatform.mockReset().mockReturnValue(true);
    environmentMock.isPluginAvailable.mockReset().mockReturnValue(true);
    TestBed.configureTestingModule({
      providers: [
        WorkoutDatabaseService,
        { provide: WORKOUT_DATABASE_PLUGIN, useValue: pluginMock },
        { provide: WORKOUT_DATABASE_ENVIRONMENT, useValue: environmentMock }
      ]
    });
    service = TestBed.inject(WorkoutDatabaseService);
  });

  afterEach(() => TestBed.resetTestingModule());

  it('keeps native unavailability separate from a successful empty query', async () => {
    environmentMock.isNativePlatform.mockReturnValue(false);
    await expect(service.getRecentWorkouts()).resolves.toEqual({ status: 'unavailable' });
    expect(pluginMock.getRecentWorkouts).not.toHaveBeenCalled();
  });

  it('returns persisted rows without treating errors or empty arrays as the same state', async () => {
    pluginMock.getRecentWorkouts.mockResolvedValue({ workouts: [workout] });
    await expect(service.getRecentWorkouts(5)).resolves.toEqual({ status: 'available', workouts: [workout] });
    expect(pluginMock.getRecentWorkouts).toHaveBeenCalledWith({ limit: 5 });

    pluginMock.getRecentWorkouts.mockResolvedValue({ workouts: [] });
    await expect(service.getRecentWorkouts()).resolves.toEqual({ status: 'available', workouts: [] });

    pluginMock.getRecentWorkouts.mockRejectedValue(new Error('native failure'));
    await expect(service.getRecentWorkouts()).resolves.toEqual({ status: 'error' });
  });

  it('rejects an invalid query limit before crossing the native boundary', async () => {
    await expect(service.getRecentWorkouts(0)).resolves.toEqual({ status: 'error' });
    await expect(service.getRecentWorkouts(101)).resolves.toEqual({ status: 'error' });
    expect(pluginMock.getRecentWorkouts).not.toHaveBeenCalled();
  });

  it('loads and saves settings only through the registered native plugin', async () => {
    pluginMock.getSettings.mockResolvedValue({ settings });
    pluginMock.saveSettings.mockResolvedValue({ settings: { ...settings, theme: 'dark' } });

    await expect(service.getSettings()).resolves.toEqual({ status: 'available', settings });
    await expect(service.saveSettings({ ...settings, theme: 'dark' })).resolves.toEqual({
      status: 'available',
      settings: { ...settings, theme: 'dark' }
    });
    expect(pluginMock.saveSettings).toHaveBeenCalledWith({ settings: { ...settings, theme: 'dark' } });

    environmentMock.isPluginAvailable.mockReturnValue(false);
    await expect(service.getSettings()).resolves.toEqual({ status: 'unavailable' });
    await expect(service.saveSettings(settings)).resolves.toEqual({ status: 'unavailable' });
    expect(pluginMock.getSettings).toHaveBeenCalledTimes(1);
    expect(pluginMock.saveSettings).toHaveBeenCalledTimes(1);
  });
});
