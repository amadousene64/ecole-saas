import { NgComponentOutlet } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  signal,
  Type,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, notificationReglages } from '@ecole/api-client';
import { Acces, PageAccueil, PageMoi } from '@ecole/auth';

/**
 * Accueil du back-office. La direction y trouve le tableau de bord ; les autres rôles gardent
 * l'accueil simple avec leurs raccourcis. Le serveur refuse les statistiques à tout autre rôle :
 * ce choix n'est qu'un confort d'affichage.
 *
 * Le tableau de bord (et ECharts avec lui) est chargé par un `import()` dynamique, seulement pour
 * la direction : il reste hors du lot initial (budget de taille de l'application). Un `@defer`
 * ferait entrer son propre moteur dans ce lot, d'où le chargement explicite.
 */
@Component({
  selector: 'ecole-accueil-backoffice',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [NgComponentOutlet, PageAccueil, PageMoi, RouterLink],
  template: `
    @if (alerteSms(); as message) {
      <p class="message avertissement" role="status" data-testid="alerte-sms">
        {{ message }}
        <a routerLink="/vie-scolaire/notifications">Voir les notifications</a>
      </p>
    }
    @if (acces.peut('statistiques.voir')) {
      @if (tableau(); as page) {
        <ng-container [ngComponentOutlet]="page" />
      } @else if (echec()) {
        <p role="alert" data-testid="tableau-indisponible">
          Le tableau de bord n'a pas pu être chargé. Rechargez la page.
        </p>
      } @else {
        <p class="sr-only" role="status">Chargement du tableau de bord…</p>
      }
      <ecole-page-moi [integre]="true" />
    } @else {
      <ecole-page-accueil />
    }
  `,
})
export class AccueilBackoffice {
  private readonly api = inject(Api);
  protected readonly acces = inject(Acces);
  protected readonly tableau = signal<Type<unknown> | null>(null);
  /** Le lot du tableau de bord n'a pas pu être téléchargé (réseau coupé, nouvelle version). */
  protected readonly echec = signal(false);

  /** Plafond de SMS presque ou tout à fait atteint. */
  protected readonly alerteSms = signal<string | null>(null);

  constructor() {
    effect(() => {
      if (this.acces.peut('statistiques.voir') && this.tableau() === null) {
        import('@ecole/feature-statistique')
          .then((m) => this.tableau.set(m.PageTableauDeBord))
          .catch(() => this.echec.set(true));
        void this.verifierPlafond();
      }
    });
  }

  /** Sans réponse, l'accueil reste utilisable : la page « Notifications » dira l'erreur. */
  private async verifierPlafond(): Promise<void> {
    try {
      const r = await this.api.invoke(notificationReglages, {});
      if (r.actif && r.niveau === 'ATTEINT') {
        this.alerteSms.set(
          'Plafond de SMS du mois atteint : les familles ne sont plus prévenues des absences.',
        );
      } else if (r.actif && r.niveau === 'PROCHE') {
        this.alerteSms.set(
          'Au moins 80 % du plafond de SMS du mois est utilisé.',
        );
      }
    } catch {
      // Rien à afficher.
    }
  }
}
