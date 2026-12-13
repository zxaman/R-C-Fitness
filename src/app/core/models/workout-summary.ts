import type { ActivityType } from './activity-type';

export type WorkoutStatus = 'in_progress' | 'paused' | 'interrupted' | 'completed' | 'discarded';

/** Read-only summary returned by the native Room-backed database bridge. */
export interface WorkoutSummary {
  readonly id: string;
  readonly activityType: ActivityType;
  /** UTC epoch milliseconds, as stored in Room. */
  readonly startTime: number;
  readonly endTime: number | null;
  readonly durationSeconds: number;
  readonly distanceMeters: number;
  readonly status: WorkoutStatus;
}
