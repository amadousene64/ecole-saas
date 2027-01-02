import { Route } from '@angular/router';
import { gardePage, PageAccueil, ROUTES_SESSION } from '@ecole/auth';

export const appRoutes: Route[] = [
  ...ROUTES_SESSION,
  {
    path: '',
    pathMatch: 'full',
    canActivate: [gardePage('accueil-vie-scolaire')],
    component: PageAccueil,
    title: 'Accueil · Vie scolaire',
  },
  {
    path: 'mes-classes',
    canActivate: [gardePage('mes-classes')],
    loadComponent: () => import('./mes-classes').then((m) => m.MesClasses),
    title: 'Mes classes · Vie scolaire',
  },
  {
    path: 'seances',
    canActivate: [gardePage('seances-surveillance')],
    loadComponent: () =>
      import('./seances-surveillance').then((m) => m.SeancesSurveillance),
    title: 'Séances du jour · Vie scolaire',
  },
  {
    path: 'mes-seances',
    canActivate: [gardePage('mes-seances')],
    loadComponent: () => import('./mes-seances').then((m) => m.MesSeances),
    title: 'Mes séances · Vie scolaire',
  },
  {
    path: 'mes-seances/:id/appel',
    canActivate: [gardePage('mes-seances')],
    loadComponent: () => import('./appel').then((m) => m.Appel),
    title: 'Appel · Vie scolaire',
  },
  { path: '**', redirectTo: '' },
];
