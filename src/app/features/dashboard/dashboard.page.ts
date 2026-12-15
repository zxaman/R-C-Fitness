import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular';

import type { ActivityType } from '../../core/models/activity-type';
import type { WorkoutSummary } from '../../core/models/workout-summary';
import { WorkoutDatabaseService } from '../../core/services/workout-database.service';
import { AppIconComponent, type AppIconName } from '../../shared/components/app-icon/app-icon.component';
import type { RecentWorkoutsResult } from '../../core/services/workout-database.service';

type DashboardState = { readonly status: 'loading' } | RecentWorkoutsResult;

@Component({
  selector: 'app-dashboard-page',
  standalone: true,
  imports: [DatePipe, IonContent, RouterLink, AppIconComponent],
  templateUrl: './dashboard.page.html',
  styleUrl: './dashboard.page.scss'
})
export class DashboardPage implements OnInit {
  private readonly database = inject(WorkoutDatabaseService);
  readonly state = signal<DashboardState>({ status: 'loading' });

  ngOnInit(): void {
    void this.refreshWorkouts();
  }

  async refreshWorkouts(): Promise<void> {
    this.state.set({ status: 'loading' });
    this.state.set(await this.database.getRecentWorkouts());
  }

  activityLabel(type: ActivityType): string {
    switch (type) {
      case 'running':
        return 'Run';
      case 'walking':
        return 'Walk';
      case 'cycling':
        return 'Ride';
    }
  }

  activityIcon(type: ActivityType): AppIconName {
    switch (type) {
      case 'running':
        return 'run';
      case 'walking':
        return 'walk';
      case 'cycling':
        return 'cycle';
    }
  }

  trackWorkout(_: number, workout: WorkoutSummary): string {
    return workout.id;
  }
}
