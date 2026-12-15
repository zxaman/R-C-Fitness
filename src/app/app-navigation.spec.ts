import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { describe, expect, it, vi } from 'vitest';

import { routes } from './app.routes';
import type { SettingsResult } from './core/services/workout-database.service';
import { SettingsService } from './core/services/settings.service';
import { WorkoutDatabaseService, type RecentWorkoutsResult } from './core/services/workout-database.service';
import { DashboardPage } from './features/dashboard/dashboard.page';
import { SettingsPage } from './features/settings/settings.page';

describe('dashboard and settings navigation', () => {
  it('navigates between both routes with their Ionic scroll containers intact', async () => {
    const database = {
      getRecentWorkouts: vi.fn<() => Promise<RecentWorkoutsResult>>().mockResolvedValue({
        status: 'available',
        workouts: []
      })
    };
    const settings = {
      getSettings: vi.fn<() => Promise<SettingsResult>>().mockResolvedValue({ status: 'unavailable' }),
      saveSettings: vi.fn()
    };

    await TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        { provide: WorkoutDatabaseService, useValue: database },
        { provide: SettingsService, useValue: settings }
      ]
    }).compileComponents();

    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/home', DashboardPage);
    expect(TestBed.inject(Router).url).toBe('/home');
    expect(harness.routeNativeElement?.querySelector('ion-content.route-content')).not.toBeNull();

    await harness.navigateByUrl('/settings', SettingsPage);
    expect(TestBed.inject(Router).url).toBe('/settings');
    expect(harness.routeNativeElement?.querySelector('ion-content.route-content')).not.toBeNull();
    expect(harness.routeNativeElement?.querySelector('a.text-link')).not.toBeNull();
  });
});
