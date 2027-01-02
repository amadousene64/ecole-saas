import { Route } from '@angular/router';
import { gardePage } from '@ecole/auth';
import type { Retour } from './appel';

/**
 * Routes « Appels du jour » : la liste, puis la feuille d'une séance. Les mêmes écrans servent à
 * l'administration et à l'application vie scolaire ; `page` est la page de la table des droits.
 */
export function routesAppels(page: string, chemin: string): Route[] {
  const retour: Retour = { lien: chemin, libelle: 'Appels du jour' };
  return [
    {
      path: '',
      pathMatch: 'full',
      canActivate: [gardePage(page)],
      loadComponent: () => import('./suivi-appels').then((m) => m.SuiviAppels),
      title: 'Appels du jour',
    },
    {
      path: ':id',
      canActivate: [gardePage(page)],
      loadComponent: () => import('./appel').then((m) => m.Appel),
      data: { retour },
      title: 'Appel',
    },
  ];
}

/** Appel d'une de ses séances par l'enseignant, ouvert depuis « Mes séances ». */
export const ROUTE_MON_APPEL: Route = {
  path: 'mes-seances/:id/appel',
  canActivate: [gardePage('mes-seances')],
  loadComponent: () => import('./appel').then((m) => m.Appel),
  title: 'Appel · Vie scolaire',
};

/** Messages d'absence envoyés aux familles, pour le directeur. */
export const ROUTE_NOTIFICATIONS: Route = {
  path: 'vie-scolaire/notifications',
  canActivate: [gardePage('notifications')],
  loadComponent: () =>
    import('./notifications-familles').then((m) => m.NotificationsFamilles),
  title: 'Notifications',
};
