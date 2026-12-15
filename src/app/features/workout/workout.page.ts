import { DOCUMENT } from '@angular/common';
import { Component, HostListener, NgZone, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink, ActivatedRoute } from '@angular/router';
import { IonContent } from '@ionic/angular';
import type { PluginListenerHandle } from '@capacitor/core';

import { ACTIVITY_TYPES, type ActivityType } from '../../core/models/activity-type';
import type {
  NativeWorkoutGpsStatus,
  NativeWorkoutSnapshot,
  WorkoutTrackingCommandResult,
  WorkoutTrackingPermissionStatus
} from '../../core/native/workout-tracking.plugin';
import { WorkoutTrackingService, type TrackingBridgeResult } from '../../core/services/workout-tracking.service';
import { AppIconComponent, type AppIconName } from '../../shared/components/app-icon/app-icon.component';

@Component({
  selector: 'app-workout-page',
  standalone: true,
  imports: [IonContent, RouterLink, AppIconComponent],
  templateUrl: './workout.page.html',
  styleUrl: './workout.page.scss'
})
export class WorkoutPage implements OnInit, OnDestroy {
  private readonly tracking = inject(WorkoutTrackingService);
  private readonly route = inject(ActivatedRoute);
  private readonly zone = inject(NgZone);
  private readonly document = inject(DOCUMENT);

  readonly pageStatus = signal<'loading' | 'ready' | 'unavailable' | 'error'>('loading');
  readonly permissionStatus = signal<WorkoutTrackingPermissionStatus | null>(null);
  readonly session = signal<NativeWorkoutSnapshot | null>(null);
  readonly selectedActivity = signal<ActivityType>('running');
  readonly commandInFlight = signal(false);
  readonly discardConfirmation = signal(false);
  readonly notice = signal<{ readonly tone: 'success' | 'warning' | 'error'; readonly text: string } | null>(null);
  readonly trackingEventsUnavailable = signal(false);
  readonly appResumeListenerUnavailable = signal(false);
  readonly activityTypes = ACTIVITY_TYPES;
  readonly elapsedMilliseconds = signal(0);
  readonly elapsedTimeLabel = computed(() => this.formatDuration(this.elapsedMilliseconds()));

  private readonly listenerHandles: PluginListenerHandle[] = [];
  private readonly alive = { value: true };
  private refreshSequence = 0;
  private appStateListenerReady = false;
  private elapsedBaseMs = 0;
  private elapsedAnchor = 0;
  private timerHandle: ReturnType<typeof setInterval> | undefined;
  private statePollHandle: ReturnType<typeof setInterval> | undefined;

  ngOnInit(): void {
    const requestedActivity = this.route.snapshot.queryParamMap.get('activity');
    if (this.isActivityType(requestedActivity)) {
      this.selectedActivity.set(requestedActivity);
    }

    // The display clock advances from the native snapshot using performance.now(), never wall-clock time.
    // Keep this UI timer outside Angular's zone so it doesn't interfere with async stability or trigger a full-app tick.
    this.zone.runOutsideAngular(() => {
      this.timerHandle = setInterval(() => this.advanceMonotonicTimer(), 250);
    });
    void this.refreshNativeState();
    void this.listenForNativeStateChanges();
    void this.listenForAppResume();
  }

  ngOnDestroy(): void {
    this.alive.value = false;
    if (this.timerHandle !== undefined) {
      clearInterval(this.timerHandle);
    }
    if (this.statePollHandle !== undefined) {
      clearInterval(this.statePollHandle);
    }
    for (const handle of this.listenerHandles) {
      void handle.remove();
    }
  }

  async refreshNativeState(): Promise<void> {
    const request = ++this.refreshSequence;
    const [permissionResult, workoutResult] = await Promise.all([
      this.tracking.getPermissionStatus(),
      this.tracking.getActiveWorkoutState()
    ]);
    if (!this.alive.value || request !== this.refreshSequence) {
      return;
    }

    if (permissionResult.status !== 'available' || workoutResult.status !== 'available') {
      const status = permissionResult.status === 'unavailable' || workoutResult.status === 'unavailable'
        ? 'unavailable'
        : 'error';
      if (this.pageStatus() === 'ready') {
        this.notice.set({
          tone: 'warning',
          text: status === 'unavailable'
            ? 'The native tracking bridge is no longer available. Your last displayed state has been kept.'
            : 'Native state could not be refreshed. Your last displayed state has been kept; try again.'
        });
        return;
      }
      this.pageStatus.set(status);
      return;
    }

    this.permissionStatus.set(permissionResult.value);
    this.applyNativeSnapshot(workoutResult.value.workout);
    this.pageStatus.set('ready');
    this.notice.update((current) => current?.tone === 'warning' && (
      current.text.startsWith('Native state could not be refreshed') ||
      current.text.startsWith('The native tracking bridge is no longer available')
    ) ? null : current);
  }

  selectActivity(activity: ActivityType): void {
    if (this.session() || this.commandInFlight()) {
      return;
    }
    this.selectedActivity.set(activity);
    this.notice.set(null);
  }

  canStart(): boolean {
    const permission = this.permissionStatus();
    return (
      this.pageStatus() === 'ready' &&
      permission !== null &&
      this.session() === null &&
      !this.commandInFlight() &&
      permission.locationAccess !== 'approximate' &&
      permission.locationServicesEnabled
    );
  }

  canResume(): boolean {
    const permission = this.permissionStatus();
    return (
      this.pageStatus() === 'ready' &&
      permission !== null &&
      this.session()?.status === 'paused' &&
      !this.commandInFlight() &&
      permission.locationAccess !== 'approximate' &&
      permission.locationServicesEnabled
    );
  }

  async startWorkout(): Promise<void> {
    if (!this.canStart()) {
      return;
    }
    await this.executeCommand(
      () => this.tracking.startWorkout(this.selectedActivity()),
      ['started'],
      'start'
    );
  }

  async pauseWorkout(): Promise<void> {
    if (this.commandInFlight() || this.session()?.status !== 'in_progress') {
      return;
    }
    await this.executeCommand(() => this.tracking.pauseWorkout(), ['paused'], 'pause');
  }

  async resumeWorkout(): Promise<void> {
    if (!this.canResume()) {
      return;
    }
    await this.executeCommand(
      () => this.tracking.resumeWorkout(),
      ['resumed', 'alreadyTracking'],
      'resume'
    );
  }

  async finishWorkout(): Promise<void> {
    if (this.commandInFlight() || !this.session()) {
      return;
    }
    await this.executeCommand(() => this.tracking.finishWorkout(), ['finished'], 'finish');
  }

  confirmDiscard(): void {
    if (this.session() && !this.commandInFlight()) {
      this.discardConfirmation.set(true);
      this.notice.set(null);
    }
  }

  cancelDiscard(): void {
    if (!this.commandInFlight()) {
      this.discardConfirmation.set(false);
    }
  }

  async discardWorkout(): Promise<void> {
    if (this.commandInFlight() || !this.session() || !this.discardConfirmation()) {
      return;
    }
    await this.executeCommand(() => this.tracking.discardWorkout(), ['discarded'], 'discard');
    this.discardConfirmation.set(false);
  }

  onAppStateChanged(isActive: boolean): void {
    if (isActive) {
      // Room is authoritative after the WebView returns; the app-state event itself is not.
      void this.refreshNativeState();
    }
  }

  @HostListener('window:focus')
  onWindowFocus(): void {
    if (!this.appStateListenerReady) {
      this.onAppStateChanged(true);
    }
  }

  @HostListener('document:visibilitychange')
  onDocumentVisibilityChange(): void {
    if (!this.appStateListenerReady && !this.document.hidden) {
      this.onAppStateChanged(true);
    }
  }

  activityLabel(activity: ActivityType): string {
    switch (activity) {
      case 'running': return 'Running';
      case 'walking': return 'Walking';
      case 'cycling': return 'Cycling';
    }
  }

  activityIcon(activity: ActivityType): AppIconName {
    switch (activity) {
      case 'running': return 'run';
      case 'walking': return 'walk';
      case 'cycling': return 'cycle';
    }
  }

  gpsStatusLabel(): string {
    const permission = this.permissionStatus();
    if (permission?.locationAccess === 'denied') return 'Permission denied';
    if (permission?.locationAccess === 'approximate') return 'Approximate only';
    if (permission && !permission.locationServicesEnabled) return 'Location services off';

    const workout = this.session();
    if (!workout) return 'Ready when you start';
    return this.gpsStatusCopy(workout.gpsStatus).label;
  }

  gpsStatusTone(): 'alert' | 'waiting' | 'ready' {
    const permission = this.permissionStatus();
    if (permission?.locationAccess === 'denied' || permission?.locationAccess === 'approximate' ||
        (permission && !permission.locationServicesEnabled)) {
      return 'alert';
    }
    const status = this.session()?.gpsStatus;
    if (status === 'poorAccuracy' || status === 'lost' || status === 'permissionDenied' ||
        status === 'approximateOnly' || status === 'servicesDisabled') {
      return 'alert';
    }
    return status === 'fix' ? 'ready' : 'waiting';
  }

  gpsStatusDescription(): string {
    const permission = this.permissionStatus();
    if (permission?.locationAccess === 'denied') {
      return 'Precise location is needed for distance tracking. Press Start to request it; if Android no longer prompts, enable it in app settings.';
    }
    if (permission?.locationAccess === 'approximate') {
      return 'Android currently allows approximate location only. Choose precise location in Android settings.';
    }
    if (permission && !permission.locationServicesEnabled) {
      return 'Turn on device location services, then refresh this screen before starting or resuming.';
    }

    const workout = this.session();
    if (!workout) return 'Location is checked only after you explicitly start a workout.';
    return this.gpsStatusCopy(workout.gpsStatus).description;
  }

  permissionLabel(): string {
    const permission = this.permissionStatus();
    if (!permission) return 'Not checked';
    if (permission.locationAccess === 'precise') return 'Precise';
    if (permission.locationAccess === 'approximate') return 'Approximate only';
    return 'Not granted';
  }

  accuracyLabel(): string {
    const accuracy = this.session()?.accuracyMeters;
    return accuracy === null || accuracy === undefined || !Number.isFinite(accuracy) || accuracy < 0
      ? '—'
      : `${this.formatMetricNumber(accuracy, 0)} m`;
  }

  notificationPermissionLabel(): string {
    const status = this.permissionStatus()?.notificationPermission;
    switch (status) {
      case 'granted': return 'Granted';
      case 'denied': return 'Denied';
      case 'notRequired': return 'Not required';
      default: return 'Not checked';
    }
  }

  distanceLabel(): string {
    const distance = this.session()?.distanceMeters;
    return distance === undefined || !Number.isFinite(distance) || distance < 0
      ? '—'
      : `${(Math.round(distance / 10) / 100).toFixed(2)} km`;
  }

  currentSpeedLabel(): string {
    const speed = this.session()?.currentSpeedMetersPerSecond;
    return speed === null || speed === undefined || !Number.isFinite(speed) || speed < 0
      ? '—'
      : `${this.formatMetricNumber(speed * 3.6, 1)} km/h`;
  }

  averageSpeedLabel(): string {
    const speed = this.session()?.averageSpeedMetersPerSecond;
    return speed === null || speed === undefined || !Number.isFinite(speed) || speed < 0
      ? '—'
      : `${this.formatMetricNumber(speed * 3.6, 1)} km/h`;
  }

  averagePaceLabel(): string {
    const pace = this.session()?.averagePaceSecondsPerKm;
    if (pace === null || pace === undefined || !Number.isFinite(pace) || pace < 0) return '—';
    const totalSeconds = Math.floor(pace);
    return `${Math.floor(totalSeconds / 60)}:${String(totalSeconds % 60).padStart(2, '0')} /km`;
  }

  private async executeCommand(
    operation: () => Promise<TrackingBridgeResult<WorkoutTrackingCommandResult>>,
    successStatuses: readonly WorkoutTrackingCommandResult['status'][],
    action: 'start' | 'pause' | 'resume' | 'finish' | 'discard'
  ): Promise<void> {
    if (this.commandInFlight()) {
      return;
    }
    const workout = this.session();
    if (workout?.status === 'in_progress') {
      const frozenElapsed = this.currentElapsedMilliseconds();
      this.elapsedMilliseconds.set(frozenElapsed);
      this.elapsedBaseMs = frozenElapsed;
      this.elapsedAnchor = performance.now();
    }
    this.commandInFlight.set(true);
    this.notice.set(null);

    try {
      const result = await operation();
      if (!this.alive.value) {
        return;
      }
      if (result.status === 'available') {
        this.showCommandResult(result.value, successStatuses, action);
      } else if (result.status === 'busy') {
        this.notice.set({ tone: 'warning', text: 'A native tracking command is already in progress. Wait for it to finish.' });
      } else {
        this.notice.set({
          tone: 'error',
          text: result.status === 'unavailable'
            ? 'Native tracking is unavailable. No JavaScript location source will be used.'
            : 'The native command did not return successfully. The saved state will be checked again.'
        });
      }
      await this.refreshNativeState();
    } finally {
      if (this.alive.value) {
        this.commandInFlight.set(false);
      }
    }
  }

  private showCommandResult(
    result: WorkoutTrackingCommandResult,
    successStatuses: readonly WorkoutTrackingCommandResult['status'][],
    action: 'start' | 'pause' | 'resume' | 'finish' | 'discard'
  ): void {
    if (successStatuses.includes(result.status)) {
      const textByAction = {
        start: 'Workout started. The native tracker is waiting for a real GPS fix; distance comes only from accepted native samples.',
        pause: 'Workout paused. Native elapsed time is saved and paused time is excluded.',
        resume: 'Workout resumed from the native saved state.',
        finish: 'Workout finished and saved on this device.',
        discard: 'Workout discarded. Its Room session and location points were removed.'
      } as const;
      this.notice.set({ tone: 'success', text: textByAction[action] });
      return;
    }

    const textByStatus: Record<WorkoutTrackingCommandResult['status'], string> = {
      started: 'Workout started.',
      paused: 'Workout paused.',
      resumed: 'Workout resumed.',
      finished: 'Workout finished and saved on this device.',
      discarded: 'Workout discarded.',
      alreadyTracking: 'The native service is already tracking. The persisted session will be refreshed.',
      activeWorkoutExists: 'A native workout is already saved. The screen will restore that session.',
      noActiveWorkout: 'Room reports no active workout. The screen will be refreshed.',
      workoutNotPaused: 'The native workout is not paused, so it could not be resumed. The screen will be refreshed.',
      notVisible: 'Android did not start tracking because the app was not visible. Return to the app and try again.',
      locationPermissionDenied: 'Precise location permission was not granted. No new location was recorded.',
      approximateLocationOnly: 'Approximate-only location cannot provide the required precise workout fixes.',
      locationServicesDisabled: 'Device location services are off. Turn them on and refresh before starting or resuming.',
      notificationPermissionDenied: 'Android notification permission is required for the ongoing tracking notification.',
      serviceError: 'The native tracking service reported an error. The screen will re-read the saved state.',
      serviceStartFailed: 'The native tracking service could not start. The screen will re-read the saved state.'
    };
    const isExpectedInformationalStatus = result.status === 'alreadyTracking' ||
      result.status === 'activeWorkoutExists' || result.status === 'noActiveWorkout';
    this.notice.set({
      tone: isExpectedInformationalStatus ? 'warning' : 'error',
      text: textByStatus[result.status]
    });
  }

  private async listenForNativeStateChanges(): Promise<void> {
    const result = await this.tracking.subscribeToStateChanges(() => {
      // Do not render event payloads; re-read the Room snapshot instead.
      void this.refreshNativeState();
    });
    if (result.status === 'available') {
      if (this.alive.value) {
        this.listenerHandles.push(result.value);
        void this.refreshNativeState();
      } else {
        void result.value.remove();
      }
    } else if (result.status === 'error' && this.alive.value) {
      this.trackingEventsUnavailable.set(true);
    }
  }

  private async listenForAppResume(): Promise<void> {
    const result = await this.tracking.subscribeToAppState((isActive) => this.onAppStateChanged(isActive));
    if (result.status === 'available') {
      if (this.alive.value) {
        this.appStateListenerReady = true;
        this.listenerHandles.push(result.value);
      } else {
        void result.value.remove();
      }
    } else if (result.status === 'error' && this.alive.value) {
      this.appResumeListenerUnavailable.set(true);
    }
  }

  private applyNativeSnapshot(workout: NativeWorkoutSnapshot | null): void {
    const previous = this.session();
    if (!workout) {
      this.syncStatePoller(null);
      this.session.set(null);
      this.elapsedBaseMs = 0;
      this.elapsedAnchor = performance.now();
      this.elapsedMilliseconds.set(0);
      this.discardConfirmation.set(false);
      return;
    }

    if (previous?.id !== workout.id) {
      this.selectedActivity.set(workout.activityType);
    }
    let base = workout.elapsedDurationMs;
    if (previous?.id === workout.id) {
      // A newer Room snapshot advances the timer; a delayed event/query never makes it run backwards.
      base = Math.max(base, this.currentElapsedMilliseconds());
    }
    this.session.set(workout);
    this.syncStatePoller(workout);
    this.elapsedBaseMs = base;
    this.elapsedAnchor = performance.now();
    this.elapsedMilliseconds.set(base);
  }

  private syncStatePoller(workout: NativeWorkoutSnapshot | null): void {
    if (workout?.status === 'in_progress') {
      if (this.statePollHandle === undefined) {
        // Poll Room only while tracking so a silent provider can age into the native `lost` state.
        this.zone.runOutsideAngular(() => {
          this.statePollHandle = setInterval(() => void this.refreshNativeState(), 5_000);
        });
      }
      return;
    }

    if (this.statePollHandle !== undefined) {
      clearInterval(this.statePollHandle);
      this.statePollHandle = undefined;
    }
  }

  private advanceMonotonicTimer(): void {
    const workout = this.session();
    if (!workout || workout.status !== 'in_progress' || this.commandInFlight()) {
      return;
    }
    const next = this.elapsedBaseMs + Math.max(0, performance.now() - this.elapsedAnchor);
    this.elapsedMilliseconds.update((current) => Math.max(current, next));
  }

  private currentElapsedMilliseconds(): number {
    const workout = this.session();
    if (!workout || workout.status !== 'in_progress' || this.commandInFlight()) {
      return this.elapsedMilliseconds();
    }
    return Math.max(
      this.elapsedMilliseconds(),
      this.elapsedBaseMs + Math.max(0, performance.now() - this.elapsedAnchor)
    );
  }

  private formatDuration(milliseconds: number): string {
    const totalSeconds = Math.floor(Math.max(0, milliseconds) / 1_000);
    const hours = Math.floor(totalSeconds / 3_600);
    const minutes = Math.floor((totalSeconds % 3_600) / 60);
    const seconds = totalSeconds % 60;
    return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
  }

  private gpsStatusCopy(status: NativeWorkoutGpsStatus): { readonly label: string; readonly description: string } {
    switch (status) {
      case 'permissionDenied':
        return { label: 'Permission denied', description: 'Precise location permission is needed to collect real fixes.' };
      case 'approximateOnly':
        return { label: 'Approximate only', description: 'Precise location is required; change the Android permission to precise.' };
      case 'servicesDisabled':
        return { label: 'Location services off', description: 'Turn on device location services to receive GPS fixes.' };
      case 'searching':
        return { label: 'Searching for GPS', description: 'Waiting for the first native GPS fix. No distance is added while searching.' };
      case 'fix':
        return { label: 'GPS connected', description: 'Showing the latest native GPS accuracy and accepted workout metrics.' };
      case 'poorAccuracy':
        return { label: 'Poor accuracy', description: 'The latest native fix is outside the workout accuracy threshold and does not add distance.' };
      case 'lost':
        return { label: 'GPS signal lost', description: 'No recent native GPS fix is available. Distance is not extrapolated.' };
    }
  }

  private formatMetricNumber(value: number, fractionDigits: number): string {
    return Number.isFinite(value) ? value.toFixed(fractionDigits) : '—';
  }

  private isActivityType(value: string | null): value is ActivityType {
    return value !== null && (ACTIVITY_TYPES as readonly string[]).includes(value);
  }
}
