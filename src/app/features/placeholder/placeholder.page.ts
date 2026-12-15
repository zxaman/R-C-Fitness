import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular';

import type { PhasePage } from '../../core/models/phase-page';
import { AppIconComponent } from '../../shared/components/app-icon/app-icon.component';

@Component({
  selector: 'app-placeholder-page',
  standalone: true,
  imports: [IonContent, RouterLink, AppIconComponent],
  templateUrl: './placeholder.page.html',
  styleUrl: './placeholder.page.scss'
})
export class PlaceholderPage {
  readonly page = inject(ActivatedRoute).snapshot.data['page'] as PhasePage;
}
