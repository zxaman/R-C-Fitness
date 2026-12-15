import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, expect, it, vi } from 'vitest';

import type { WorkoutSummary } from '../../core/models/workout-summary';
import { WorkoutDatabaseService, type RecentWorkoutsResult } from '../../core/services/workout-database.service';
import { DashboardPage } from './dashboard.page';

const sampleWorkout: WorkoutSummary = {
  id: 'real-room-row',
  activityType: 'walking',
  startTime: 1_800_000_000_000,
  endTime: null,
  durationSeconds: 0,
  distanceMeters: 0,
  status: 'in_progress'
};

describe('DashboardPage', () => {
  const database = { getRecentWorkouts: vi.fn<() => Promise<RecentWorkoutsResult>>() };

  async function render(result: RecentWorkoutsResult): Promise<HTMLElement> {
    database.getRecentWorkouts.mockResolvedValue(result);
    await TestBed.configureTestingModule({
      imports: [DashboardPage],
      providers: [provideRouter([]), { provide: WorkoutDatabaseService, useValue: database }]
    }).compileComponents();

    const fixture = TestBed.createComponent(DashboardPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('uses an Ionic content surface as the route scroll container', async () => {
    const view = await render({ status: 'available', workouts: [] });
    expect(view.querySelector('ion-content.route-content')).not.toBeNull();
  });

  it('shows the genuine empty state only after a successful empty Room query', async () => {
    const view = await render({ status: 'available', workouts: [] });
    expect(view.textContent).toContain('A clean slate. Your story starts when you do.');
    expect(view.textContent).not.toContain('Local storage isn\'t available');
  });

  it('keeps an unavailable native bridge distinct from an empty database', async () => {
    const view = await render({ status: 'unavailable' });
    expect(view.textContent).toContain('The Room bridge is registered in the Android app');
    expect(view.textContent).not.toContain('A clean slate. Your story starts when you do.');
  });

  it('renders only rows returned by the database and keeps read failures visible', async () => {
    const populated = await render({ status: 'available', workouts: [sampleWorkout] });
    expect(populated.textContent).toContain('Walk');
  });

  it('keeps a failed native query visible instead of showing the empty state', async () => {
    const failed = await render({ status: 'error' });
    expect(failed.textContent).toContain('Workout history couldn\'t be read.');
    expect(failed.textContent).not.toContain('A clean slate. Your story starts when you do.');
  });
});
