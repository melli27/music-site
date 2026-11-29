import {Routes} from '@angular/router';
import {authGuard} from './services/guard/auth.guard';

// Pages are lazy loaded: each one is its own chunk and only downloaded when the route is opened.
export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./components/home/home.component').then(m => m.HomeComponent)
  },
  {
    path: 'home',
    loadComponent: () => import('./components/main/main.component').then(m => m.MainComponent),
    canActivate: [authGuard]
  },
  {
    path: 'profile',
    loadComponent: () => import('./components/profile/profile.component').then(m => m.ProfileComponent),
    canActivate: [authGuard]
  },
  {
    path: 'stats',
    loadComponent: () => import('./components/stats/stats.component').then(m => m.StatsComponent),
    canActivate: [authGuard]
  },
  {
    path: 'playlist',
    loadComponent: () => import('./components/playlist-prompt/playlist-prompt.component').then(m => m.PlaylistPromptComponent),
    canActivate: [authGuard]
  },
  {
    path: 'musicprofile',
    loadComponent: () => import('./components/music-profile/music-profile.component').then(m => m.MusicProfileComponent),
    canActivate: [authGuard]
  }
];
