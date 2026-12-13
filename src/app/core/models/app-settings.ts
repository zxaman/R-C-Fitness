import type { ActivityType } from './activity-type';
import type { MapProvider } from './map-provider';

export type DistanceUnit = 'kilometers' | 'miles';
export type SpeedUnit = 'kilometers-per-hour' | 'miles-per-hour';
export type ThemePreference = 'system' | 'light' | 'dark';

export interface AppSettings {
  readonly distanceUnit: DistanceUnit;
  readonly speedUnit: SpeedUnit;
  readonly theme: ThemePreference;
  readonly audioFeedbackEnabled: boolean;
  readonly defaultActivity: ActivityType;
  readonly mapProvider: MapProvider;
  readonly mapStyleId: string | null;
  readonly bodyMassKg: number | null;
  readonly updatedAt: number;
}
