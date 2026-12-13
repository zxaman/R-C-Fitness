import { Component } from '@angular/core';
import { IonApp, IonRouterOutlet } from '@ionic/angular';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { AppIconComponent } from './shared/components/app-icon/app-icon.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [IonApp, IonRouterOutlet, RouterLink, RouterLinkActive, AppIconComponent],
  templateUrl: './app.html',
  styleUrl: './app.scss'
})
export class App {}
