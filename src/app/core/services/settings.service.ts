import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

import type { AppSettings, ThemePreference } from '../models/app-settings';
import { WorkoutDatabaseService, type SaveSettingsResult, type SettingsResult } from './workout-database.service';

@Injectable({ providedIn: 'root' })
export class SettingsService {
  private readonly database = inject(WorkoutDatabaseService);
  private readonly document = inject(DOCUMENT);

  async initialize(): Promise<SettingsResult> {
    return this.getSettings();
  }

  async getSettings(): Promise<SettingsResult> {
    const result = await this.database.getSettings();
    if (result.status === 'available') {
      this.applyTheme(result.settings.theme);
    }
    return result;
  }

  async saveSettings(settings: AppSettings): Promise<SaveSettingsResult> {
    const result = await this.database.saveSettings(settings);
    if (result.status === 'available') {
      this.applyTheme(result.settings.theme);
    }
    return result;
  }

  private applyTheme(theme: ThemePreference): void {
    const root = this.document.documentElement;
    if (theme === 'system') {
      root.removeAttribute('data-theme');
      return;
    }
    root.setAttribute('data-theme', theme);
  }
}
