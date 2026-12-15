import type { Routes } from '@angular/router';

import type { PhasePage } from './core/models/phase-page';

const pages = {
  onboarding: {
    eyebrow: 'A GOOD PLACE TO BEGIN',
    title: 'Make space for the miles ahead.',
    description: 'R-C-Fitness is being shaped around thoughtful, local-first movement tracking for running, walking and cycling.',
    icon: 'spark',
    note: 'This foundation preview does not create an account, request location or record activity.',
    actionLabel: 'Go to your overview',
    actionRoute: '/home'
  },
  history: {
    eyebrow: 'YOUR JOURNEY',
    title: 'A place for every real workout.',
    description: 'The dashboard reads recent Room rows. A full history and workout-detail view remain outside this Phase 2 increment.',
    icon: 'history',
    note: 'Completed sessions can be saved on this device, but this placeholder does not display a history list or analytics.',
    actionLabel: 'Back to overview',
    actionRoute: '/home'
  },
  detail: {
    eyebrow: 'WORKOUT DETAILS',
    title: 'Workout details are not available yet.',
    description: 'A workout detail view is not part of this increment. Saved workout records remain on this device in Room.',
    icon: 'route',
    note: 'No sample record or route is generated; a workout is saved only when you explicitly finish it.',
    actionLabel: 'Back to overview',
    actionRoute: '/home'
  },
  statistics: {
    eyebrow: 'INSIGHTS',
    title: 'Real progress, never made-up numbers.',
    description: 'Summaries and trends will be calculated from workouts you actually record on this device.',
    icon: 'chart',
    note: 'Analytics are outside this increment. No sample workout or fabricated statistic is shown here.',
    actionLabel: 'Explore activities',
    actionRoute: '/activities'
  },
  mapSettings: {
    eyebrow: 'MAP PREFERENCES',
    title: 'Your route, with privacy in mind.',
    description: 'Map provider options will remain a local preference, with clear attribution and no offline tile downloads.',
    icon: 'map',
    note: 'No map provider is active in Phase 1. This screen sends no tile requests and stores no MapTiler key.',
    actionLabel: 'Back to preferences',
    actionRoute: '/settings'
  },
  permissions: {
    eyebrow: 'PRIVACY & PERMISSIONS',
    title: 'Permission should come with a reason.',
    description: 'Location is requested only when you start or resume a workout, with Android reporting the precise, approximate or denied state.',
    icon: 'shield',
    note: 'Background-location permission is not requested. Workout tracking uses the native Android service after an explicit action.',
    actionLabel: 'Back to overview',
    actionRoute: '/home'
  }
} satisfies Record<string, PhasePage>;

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'home' },
  {
    path: 'onboarding',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.onboarding }
  },
  {
    path: 'home',
    loadComponent: () => import('./features/dashboard/dashboard.page').then((module) => module.DashboardPage)
  },
  {
    path: 'activities',
    loadComponent: () =>
      import('./features/activity-selection/activity-selection.page').then((module) => module.ActivitySelectionPage)
  },
  {
    path: 'workout',
    loadComponent: () => import('./features/workout/workout.page').then((module) => module.WorkoutPage)
  },
  {
    path: 'history',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.history }
  },
  {
    path: 'workout-detail/:id',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.detail }
  },
  {
    path: 'statistics',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.statistics }
  },
  {
    path: 'map-settings',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.mapSettings }
  },
  {
    path: 'settings',
    loadComponent: () => import('./features/settings/settings.page').then((module) => module.SettingsPage)
  },
  {
    path: 'permissions',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.permissions }
  },
  { path: '**', redirectTo: 'home' }
];
