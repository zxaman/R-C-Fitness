import type { AppIconName } from '../../shared/components/app-icon/app-icon.component';

export interface PhasePage {
  readonly eyebrow: string;
  readonly title: string;
  readonly description: string;
  readonly icon: AppIconName;
  readonly note: string;
  readonly actionLabel?: string;
  readonly actionRoute?: string;
}
