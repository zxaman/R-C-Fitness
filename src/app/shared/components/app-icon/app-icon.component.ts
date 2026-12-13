import { Component, input } from '@angular/core';

export type AppIconName = 'home' | 'history' | 'chart' | 'settings' | 'arrow' | 'chevron' | 'run' | 'walk' | 'cycle' | 'spark' | 'refresh' | 'database' | 'map' | 'shield' | 'route';

@Component({
  selector: 'app-icon',
  standalone: true,
  templateUrl: './app-icon.component.html',
  styleUrl: './app-icon.component.scss'
})
export class AppIconComponent {
  readonly name = input.required<AppIconName>();
}
