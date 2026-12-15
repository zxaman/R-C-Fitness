import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular';

import type { ActivityType } from '../../core/models/activity-type';
import type { AppSettings, DistanceUnit, SpeedUnit, ThemePreference } from '../../core/models/app-settings';
import type { MapProvider } from '../../core/models/map-provider';
import { SettingsService } from '../../core/services/settings.service';
import type { SettingsResult } from '../../core/services/workout-database.service';
import { AppIconComponent } from '../../shared/components/app-icon/app-icon.component';

type SaveState = 'idle' | 'saving' | 'saved' | 'error';
type SettingsPageState = SettingsResult | { readonly status: 'loading' };

@Component({
  selector: 'app-settings-page',
  standalone: true,
  imports: [IonContent, RouterLink, AppIconComponent],
  templateUrl: './settings.page.html',
  styleUrl: './settings.page.scss'
})
export class SettingsPage implements OnInit {
  private readonly settingsService = inject(SettingsService);

  readonly state = signal<SettingsPageState>({ status: 'loading' });
  readonly draft = signal<AppSettings | null>(null);
  readonly bodyMassValue = signal('');
  readonly bodyMassError = signal<string | null>(null);
  readonly saveState = signal<SaveState>('idle');

  ngOnInit(): void {
    void this.loadSettings();
  }

  async loadSettings(): Promise<void> {
    this.state.set({ status: 'loading' });
    this.saveState.set('idle');
    const result = await this.settingsService.getSettings();
    this.state.set(result);
    if (result.status === 'available') {
      this.draft.set(result.settings);
      this.bodyMassValue.set(result.settings.bodyMassKg === null ? '' : String(result.settings.bodyMassKg));
      this.bodyMassError.set(null);
    } else {
      this.draft.set(null);
    }
  }

  setDistanceUnit(value: string): void {
    if (value === 'kilometers' || value === 'miles') {
      this.updateDraft({ distanceUnit: value satisfies DistanceUnit });
    }
  }

  setSpeedUnit(value: string): void {
    if (value === 'kilometers-per-hour' || value === 'miles-per-hour') {
      this.updateDraft({ speedUnit: value satisfies SpeedUnit });
    }
  }

  setTheme(value: string): void {
    if (value === 'system' || value === 'light' || value === 'dark') {
      this.updateDraft({ theme: value satisfies ThemePreference });
    }
  }

  setDefaultActivity(value: string): void {
    if (value === 'running' || value === 'walking' || value === 'cycling') {
      this.updateDraft({ defaultActivity: value satisfies ActivityType });
    }
  }

  setMapProvider(value: string): void {
    if (value === 'osm' || value === 'maptiler') {
      this.updateDraft({ mapProvider: value satisfies MapProvider });
    }
  }

  setAudioFeedback(event: Event): void {
    this.updateDraft({ audioFeedbackEnabled: (event.target as HTMLInputElement).checked });
  }

  setBodyMass(value: string): void {
    this.bodyMassValue.set(value);
    if (value.trim() === '') {
      this.bodyMassError.set(null);
      this.updateDraft({ bodyMassKg: null });
      return;
    }

    const mass = Number(value);
    if (!Number.isFinite(mass) || mass < 1 || mass > 500) {
      this.bodyMassError.set('Enter a body mass from 1 to 500 kg, or leave the field blank.');
      return;
    }

    this.bodyMassError.set(null);
    this.updateDraft({ bodyMassKg: mass });
  }

  async saveSettings(): Promise<void> {
    const current = this.draft();
    if (!current || this.bodyMassError() || this.saveState() === 'saving') {
      return;
    }

    this.saveState.set('saving');
    const result = await this.settingsService.saveSettings(current);
    if (result.status === 'available') {
      this.state.set(result);
      this.draft.set(result.settings);
      this.bodyMassValue.set(result.settings.bodyMassKg === null ? '' : String(result.settings.bodyMassKg));
      this.saveState.set('saved');
    } else if (result.status === 'unavailable') {
      this.state.set(result);
      this.draft.set(null);
      this.saveState.set('error');
    } else {
      // Keep the unsaved form values visible so the user can retry safely.
      this.saveState.set('error');
    }
  }

  private updateDraft(patch: Partial<AppSettings>): void {
    this.draft.update((current) => (current ? { ...current, ...patch } : current));
    this.saveState.set('idle');
  }
}
