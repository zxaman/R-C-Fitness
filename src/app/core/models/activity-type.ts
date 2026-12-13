export const ACTIVITY_TYPES = ['running', 'walking', 'cycling'] as const;

export type ActivityType = (typeof ACTIVITY_TYPES)[number];

export interface ActivityOption {
  readonly type: ActivityType;
  readonly title: string;
  readonly description: string;
}

export const ACTIVITY_OPTIONS: readonly ActivityOption[] = [
  {
    type: 'running',
    title: 'Running',
    description: 'Build endurance, one kilometre at a time.'
  },
  {
    type: 'walking',
    title: 'Walking',
    description: 'Make every step count.'
  },
  {
    type: 'cycling',
    title: 'Cycling',
    description: 'Take the long way around.'
  }
];
