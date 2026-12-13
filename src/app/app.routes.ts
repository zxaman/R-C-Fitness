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
  workout: {
    eyebrow: 'WORKOUT TRACKING',
    title: 'Your next session is not far away.',
    description: 'The workout screen will be built around reliable native tracking and workouts saved on this device.',
    icon: 'route',
    note: 'Tracking is not enabled in Phase 1. This screen starts no timer, requests no location and creates no workout.',
    actionLabel: 'Choose another activity',
    actionRoute: '/activities'
  },
  history: {
    eyebrow: 'YOUR JOURNEY',
    title: 'A place for every real workout.',
    description: 'When Room storage is connected, your saved sessions will appear here—without accounts or cloud history.',
    icon: 'history',
    note: 'Workout history is not connected in this preview. No sample workouts or statistics are shown.',
    actionLabel: 'Back to overview',
    actionRoute: '/home'
  },
  detail: {
    eyebrow: 'WORKOUT DETAILS',
    title: 'Workout details are not available yet.',
    description: 'A workout detail view will read the selected record and its route directly from the local database.',
    icon: 'route',
    note: 'This preview does not contain saved workouts or generated route points.',
    actionLabel: 'Back to overview',
    actionRoute: '/home'
  },
  statistics: {
    eyebrow: 'INSIGHTS',
    title: 'Real progress, never made-up numbers.',
    description: 'Summaries and trends will be calculated from workouts you actually record on this device.',
    icon: 'chart',
    note: 'There are no workout statistics in this preview because there are no recorded workouts to summarize.',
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
  settings: {
    eyebrow: 'PREFERENCES',
    title: 'Your settings stay yours.',
    description: 'Units, appearance, audio feedback, preferred activity, map choice and optional body mass are planned as on-device settings.',
    icon: 'settings',
    note: 'Settings controls are not connected yet. No preference is written to browser storage or a second JavaScript database.',
    actionLabel: 'Back to overview',
    actionRoute: '/home'
  },
  permissions: {
    eyebrow: 'PRIVACY & PERMISSIONS',
    title: 'Permission should come with a reason.',
    description: 'Location guidance will appear at the moment it is relevant, with a clear explanation before any Android permission request.',
    icon: 'shield',
    note: 'This Phase 1 build does not request location at startup—or anywhere else.',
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
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.workout }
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
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.settings }
  },
  {
    path: 'permissions',
    loadComponent: () => import('./features/placeholder/placeholder.page').then((module) => module.PlaceholderPage),
    data: { page: pages.permissions }
  },
  { path: '**', redirectTo: 'home' }
];
