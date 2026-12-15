import { Component, OnInit, inject } from '@angular/core';
import { IonApp, IonRouterOutlet } from '@ionic/angular';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { AppIconComponent } from './shared/components/app-icon/app-icon.component';
import { SettingsService } from './core/services/settings.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [IonApp, IonRouterOutlet, RouterLink, RouterLinkActive, AppIconComponent],
  templateUrl: './app.html',
  styleUrl: './app.scss'
})
export class App implements OnInit {
  private readonly settings = inject(SettingsService);

  ngOnInit(): void {
    void this.settings.initialize();
  }
}
