import { DOCUMENT } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { AppSettings } from '../models/app-settings';
import { WorkoutDatabaseService, type SaveSettingsResult, type SettingsResult } from './workout-database.service';
import { SettingsService } from './settings.service';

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

describe('SettingsService', () => {
  const database = {
    getSettings: vi.fn<() => Promise<SettingsResult>>(),
    saveSettings: vi.fn<(settings: AppSettings) => Promise<SaveSettingsResult>>()
  };

  let service: SettingsService;
  let document: Document;

  beforeEach(() => {
    database.getSettings.mockReset();
    database.saveSettings.mockReset();
    TestBed.configureTestingModule({
      providers: [SettingsService, { provide: WorkoutDatabaseService, useValue: database }]
    });
    service = TestBed.inject(SettingsService);
    document = TestBed.inject(DOCUMENT);
    document.documentElement.removeAttribute('data-theme');
  });

  afterEach(() => {
    document.documentElement.removeAttribute('data-theme');
    TestBed.resetTestingModule();
  });

  it('initializes from the database service and applies a persisted theme', async () => {
    const persisted = { ...settings, theme: 'dark' as const };
    database.getSettings.mockResolvedValue({ status: 'available', settings: persisted });

    await expect(service.initialize()).resolves.toEqual({ status: 'available', settings: persisted });
    expect(database.getSettings).toHaveBeenCalledOnce();
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
  });

  it('saves through the database service and applies the returned theme only on success', async () => {
    const requested = { ...settings, theme: 'light' as const };
    const persisted = { ...requested, updatedAt: requested.updatedAt + 1 };
    database.saveSettings.mockResolvedValue({ status: 'available', settings: persisted });

    await expect(service.saveSettings(requested)).resolves.toEqual({ status: 'available', settings: persisted });
    expect(database.saveSettings).toHaveBeenCalledWith(requested);
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');

    database.saveSettings.mockResolvedValue({ status: 'unavailable' });
    await expect(service.saveSettings({ ...requested, theme: 'dark' })).resolves.toEqual({ status: 'unavailable' });
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
  });

  it('removes an explicit theme when persisted settings select system theme', async () => {
    document.documentElement.setAttribute('data-theme', 'dark');
    database.getSettings.mockResolvedValue({ status: 'available', settings });

    await service.getSettings();

    expect(document.documentElement.hasAttribute('data-theme')).toBe(false);
  });
});
