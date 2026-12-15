import { Component, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular';

import { ACTIVITY_OPTIONS, type ActivityType } from '../../core/models/activity-type';
import { AppIconComponent, type AppIconName } from '../../shared/components/app-icon/app-icon.component';

@Component({
  selector: 'app-activity-selection-page',
  standalone: true,
  imports: [IonContent, RouterLink, AppIconComponent],
  templateUrl: './activity-selection.page.html',
  styleUrl: './activity-selection.page.scss'
})
export class ActivitySelectionPage {
  readonly options = ACTIVITY_OPTIONS;
  readonly selectedActivity = signal<ActivityType>('running');

  iconFor(type: ActivityType): AppIconName {
    switch (type) {
      case 'running':
        return 'run';
      case 'walking':
        return 'walk';
      case 'cycling':
        return 'cycle';
    }
  }
}
