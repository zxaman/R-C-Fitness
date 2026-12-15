import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, expect, it, vi } from 'vitest';

import type { AppSettings } from '../../core/models/app-settings';
import { SettingsService } from '../../core/services/settings.service';
import type { SettingsResult } from '../../core/services/workout-database.service';
import { SettingsPage } from './settings.page';

const baseSettings: AppSettings = {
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

describe('SettingsPage', () => {
  const settingsService = {
    getSettings: vi.fn<() => Promise<SettingsResult>>(),
    saveSettings: vi.fn<(settings: AppSettings) => Promise<SettingsResult>>()
  };

  async function create(result: SettingsResult) {
    settingsService.getSettings.mockClear();
    settingsService.saveSettings.mockClear();
    settingsService.getSettings.mockResolvedValue(result);
    await TestBed.configureTestingModule({
      imports: [SettingsPage],
      providers: [provideRouter([]), { provide: SettingsService, useValue: settingsService }]
    }).compileComponents();
    const fixture = TestBed.createComponent(SettingsPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('uses an Ionic content surface as the route scroll container', async () => {
    const fixture = await create({ status: 'unavailable' });
    expect(fixture.nativeElement.querySelector('ion-content.route-content')).not.toBeNull();
  });

  it('does not pretend browser preview preferences were loaded or saved', async () => {
    const fixture = await create({ status: 'unavailable' });
    expect(fixture.nativeElement.textContent).toContain('will not create a second copy in browser storage');
    expect(fixture.componentInstance.draft()).toBeNull();
  });

  it('edits and persists settings through the Room service boundary', async () => {
    const fixture = await create({ status: 'available', settings: baseSettings });
    const updated = { ...baseSettings, distanceUnit: 'miles' as const, theme: 'dark' as const };
    settingsService.saveSettings.mockResolvedValue({ status: 'available', settings: updated });

    fixture.componentInstance.setDistanceUnit('miles');
    fixture.componentInstance.setTheme('dark');
    await fixture.componentInstance.saveSettings();
    fixture.detectChanges();

    expect(settingsService.saveSettings).toHaveBeenCalledWith(expect.objectContaining({
      distanceUnit: 'miles',
      theme: 'dark'
    }));
    expect(fixture.componentInstance.saveState()).toBe('saved');
    expect(fixture.nativeElement.textContent).toContain('Saved to Room on this device.');
  });

  it('blocks invalid optional body mass without losing valid preferences', async () => {
    const fixture = await create({ status: 'available', settings: baseSettings });
    fixture.componentInstance.setDistanceUnit('miles');
    fixture.componentInstance.setBodyMass('0');
    await fixture.componentInstance.saveSettings();

    expect(fixture.componentInstance.bodyMassError()).toContain('from 1 to 500 kg');
    expect(settingsService.saveSettings).not.toHaveBeenCalled();
    expect(fixture.componentInstance.draft()?.distanceUnit).toBe('miles');
  });
});
