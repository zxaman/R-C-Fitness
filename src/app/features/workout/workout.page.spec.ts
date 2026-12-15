import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type {
  ActiveWorkoutStateResponse,
  NativeWorkoutSnapshot,
  WorkoutTrackingPermissionStatus
} from '../../core/native/workout-tracking.plugin';
import { WorkoutTrackingService, type TrackingBridgeResult } from '../../core/services/workout-tracking.service';
import { WorkoutPage } from './workout.page';

const precisePermission = {
  locationAccess: 'precise',
  locationServicesEnabled: true,
  notificationPermission: 'granted'
} as const;

const emptyState = { workout: null } as const;

const pausedWorkout: NativeWorkoutSnapshot = {
  id: 'restored-room-session',
  activityType: 'cycling',
  status: 'paused',
  startTime: 1_800_000_000_000,
  elapsedDurationMs: 13_500,
  distanceMeters: 1_275,
  currentSpeedMetersPerSecond: 4,
  averageSpeedMetersPerSecond: 3.1,
  averagePaceSecondsPerKm: 510,
  accuracyMeters: 42,
  lastLocationAt: 1_800_000_000_000,
  gpsStatus: 'poorAccuracy'
};

describe('WorkoutPage', () => {
  const tracking = {
    getPermissionStatus: vi.fn<WorkoutTrackingService['getPermissionStatus']>(),
    getActiveWorkoutState: vi.fn<WorkoutTrackingService['getActiveWorkoutState']>(),
    subscribeToStateChanges: vi.fn<WorkoutTrackingService['subscribeToStateChanges']>(),
    subscribeToAppState: vi.fn<WorkoutTrackingService['subscribeToAppState']>(),
    startWorkout: vi.fn<WorkoutTrackingService['startWorkout']>(),
    pauseWorkout: vi.fn<WorkoutTrackingService['pauseWorkout']>(),
    resumeWorkout: vi.fn<WorkoutTrackingService['resumeWorkout']>(),
    finishWorkout: vi.fn<WorkoutTrackingService['finishWorkout']>(),
    discardWorkout: vi.fn<WorkoutTrackingService['discardWorkout']>()
  };
  let eventCallback: ((event: { readonly changed: true }) => void) | undefined;
  let appStateCallback: ((isActive: boolean) => void) | undefined;

  beforeEach(() => {
    eventCallback = undefined;
    appStateCallback = undefined;
    tracking.getPermissionStatus.mockReset().mockResolvedValue({ status: 'available', value: precisePermission });
    tracking.getActiveWorkoutState.mockReset().mockResolvedValue({ status: 'available', value: emptyState });
    tracking.subscribeToStateChanges.mockReset().mockImplementation(async (listener) => {
      eventCallback = listener;
      return { status: 'available', value: { remove: vi.fn<() => Promise<void>>().mockResolvedValue() } };
    });
    tracking.subscribeToAppState.mockReset().mockImplementation(async (listener) => {
      appStateCallback = listener;
      return { status: 'available', value: { remove: vi.fn<() => Promise<void>>().mockResolvedValue() } };
    });
    tracking.startWorkout.mockReset().mockResolvedValue({
      status: 'available',
      value: { status: 'started' }
    });
    tracking.pauseWorkout.mockReset().mockResolvedValue({ status: 'available', value: { status: 'paused' } });
    tracking.resumeWorkout.mockReset().mockResolvedValue({ status: 'available', value: { status: 'resumed' } });
    tracking.finishWorkout.mockReset().mockResolvedValue({ status: 'available', value: { status: 'finished' } });
    tracking.discardWorkout.mockReset().mockResolvedValue({ status: 'available', value: { status: 'discarded' } });
  });

  afterEach(() => TestBed.resetTestingModule());

  async function render(options: {
    readonly permission?: TrackingBridgeResult<WorkoutTrackingPermissionStatus>;
    readonly session?: TrackingBridgeResult<ActiveWorkoutStateResponse>;
    readonly activity?: string | null;
  } = {}) {
    if (options.permission) tracking.getPermissionStatus.mockResolvedValue(options.permission);
    if (options.session) tracking.getActiveWorkoutState.mockResolvedValue(options.session);

    await TestBed.configureTestingModule({
      imports: [WorkoutPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: (key: string) => key === 'activity' ? options.activity ?? null : null } } } },
        { provide: WorkoutTrackingService, useValue: tracking }
      ]
    }).compileComponents();

    const fixture = TestBed.createComponent(WorkoutPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.componentInstance, view: fixture.nativeElement as HTMLElement };
  }

  it('loads the selected activity and never creates idle metrics before a native session exists', async () => {
    const { view, page } = await render({ activity: 'walking' });

    expect(page.selectedActivity()).toBe('walking');
    expect(view.textContent).toContain('Walking');
    expect(view.textContent).toContain('Ready when you start');
    expect(view.textContent).toContain('—');
    expect(tracking.getPermissionStatus).toHaveBeenCalled();
    expect(tracking.getActiveWorkoutState).toHaveBeenCalled();
  });

  it('restores the Room session and shows its persisted GPS quality and metrics', async () => {
    const { view, page } = await render({
      session: { status: 'available', value: { workout: pausedWorkout } }
    });

    expect(page.session()?.id).toBe('restored-room-session');
    expect(page.selectedActivity()).toBe('cycling');
    expect(view.textContent).toContain('00:00:13');
    expect(view.textContent).toContain('1.28 km');
    expect(view.textContent).toContain('14.4 km/h');
    expect(view.textContent).toContain('11.2 km/h');
    expect(view.textContent).toContain('8:30 /km');
    expect(view.textContent).toContain('Poor accuracy');
    expect(view.textContent).toContain('42 m');
    expect(view.textContent).toContain('PAUSED');
    expect(tracking.subscribeToStateChanges).toHaveBeenCalledOnce();
  });

  it('keeps native unavailability distinct from a successful empty state', async () => {
    const unavailable: TrackingBridgeResult<{ readonly workout: NativeWorkoutSnapshot | null }> = { status: 'unavailable' };
    const { view, page } = await render({
      session: unavailable,
      permission: { status: 'unavailable' }
    });

    expect(page.pageStatus()).toBe('unavailable');
    expect(view.textContent).toContain('No native tracker is connected here.');
    expect(view.textContent).not.toContain('Start workout');
    expect(tracking.startWorkout).not.toHaveBeenCalled();
  });

  it('allows Start to request denied location permission only after an explicit click', async () => {
    tracking.getPermissionStatus.mockResolvedValue({
      status: 'available',
      value: { ...precisePermission, locationAccess: 'denied' }
    });
    tracking.startWorkout.mockResolvedValue({
      status: 'available',
      value: { status: 'locationPermissionDenied' }
    });
    const { fixture, view, page } = await render({ activity: 'walking' });

    expect(page.canStart()).toBe(true);
    expect(view.textContent).toContain('Permission denied');
    expect(tracking.startWorkout).not.toHaveBeenCalled();
    view.querySelector<HTMLButtonElement>('.control-primary')!.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(tracking.startWorkout).toHaveBeenCalledOnce();
    expect(tracking.startWorkout).toHaveBeenCalledWith('walking');
    expect(view.textContent).toContain('Precise location permission was not granted');
  });

  it('blocks Resume for approximate-only access and ignores invalid pause transitions', async () => {
    tracking.getPermissionStatus.mockResolvedValue({
      status: 'available',
      value: { ...precisePermission, locationAccess: 'approximate' }
    });
    const { fixture, view, page } = await render({
      session: { status: 'available', value: { workout: pausedWorkout } }
    });

    expect(page.canResume()).toBe(false);
    await page.pauseWorkout();
    expect(tracking.pauseWorkout).not.toHaveBeenCalled();
    view.querySelector<HTMLButtonElement>('.control-primary')!.click();
    await fixture.whenStable();
    expect(tracking.resumeWorkout).not.toHaveBeenCalled();
    expect(view.textContent).toContain('Android currently allows approximate location only');
  });

  it('treats native events and app resume as refresh hints, then re-reads Room', async () => {
    const { fixture, page } = await render();
    tracking.getActiveWorkoutState.mockResolvedValue({ status: 'available', value: { workout: pausedWorkout } });

    eventCallback?.({ changed: true });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.session()?.id).toBe(pausedWorkout.id);

    tracking.getActiveWorkoutState.mockResolvedValue({ status: 'available', value: emptyState });
    appStateCallback?.(true);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.session()).toBeNull();
    expect(tracking.getActiveWorkoutState).toHaveBeenCalledTimes(4);
  });

  it('refreshes Room from browser focus when the native app-state listener is unavailable', async () => {
    tracking.subscribeToAppState.mockResolvedValue({ status: 'error' });
    const { fixture, page } = await render();
    const previousQueryCount = tracking.getActiveWorkoutState.mock.calls.length;
    tracking.getActiveWorkoutState.mockResolvedValue({
      status: 'available',
      value: { workout: pausedWorkout }
    });

    expect(page.appResumeListenerUnavailable()).toBe(true);
    window.dispatchEvent(new Event('focus'));
    await fixture.whenStable();
    fixture.detectChanges();

    expect(tracking.getActiveWorkoutState).toHaveBeenCalledTimes(previousQueryCount + 1);
    expect(page.session()?.id).toBe(pausedWorkout.id);
  });

  it('prevents duplicate Start taps while the native command is unresolved', async () => {
    let finishCommand!: () => void;
    tracking.startWorkout.mockImplementation(() => new Promise((resolve) => {
      finishCommand = () => resolve({ status: 'available', value: { status: 'started' } });
    }));
    const { page } = await render();

    const first = page.startWorkout();
    const second = page.startWorkout();
    expect(tracking.startWorkout).toHaveBeenCalledOnce();
    expect(page.commandInFlight()).toBe(true);

    finishCommand();
    await Promise.all([first, second]);
    expect(page.commandInFlight()).toBe(false);
  });

  it('requires an explicit second confirmation before discarding a saved session', async () => {
    const { fixture, view, page } = await render({
      session: { status: 'available', value: { workout: pausedWorkout } }
    });
    tracking.discardWorkout.mockImplementation(async () => {
      tracking.getActiveWorkoutState.mockResolvedValue({ status: 'available', value: emptyState });
      return { status: 'available', value: { status: 'discarded' } };
    });

    view.querySelector<HTMLButtonElement>('.button-danger')!.click();
    fixture.detectChanges();
    expect(view.textContent).toContain('Discard this workout?');
    expect(tracking.discardWorkout).not.toHaveBeenCalled();

    view.querySelector<HTMLButtonElement>('.discard-actions .button-danger')!.click();
    await fixture.whenStable();
    expect(tracking.discardWorkout).toHaveBeenCalledOnce();
    expect(page.session()).toBeNull();
  });
});
