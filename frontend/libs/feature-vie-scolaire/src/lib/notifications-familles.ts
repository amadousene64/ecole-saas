import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import {
  Api,
  notificationDuJour,
  notificationReglages,
  NotificationsDto,
  ReglagesNotificationsDto,
} from '@ecole/api-client';
import { ModaleReglagesSms } from './modale-reglages-sms';
import {
  Champ,
  CHAMPS_FORMULAIRE,
  EnTetePage,
  EtatVide,
  Pastille,
} from '@ecole/ui';
import { heureDakar, jourDakar, messageErreurVs } from './seances-commun';

/**
 * Messages d'absence d'une journée : à qui, quel texte, et s'il est parti. En simulation, rien ne
 * part réellement : l'écran le dit d'abord.
 */
@Component({
  selector: 'ecole-notifications-familles',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    Champ,
    EnTetePage,
    EtatVide,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    ModaleReglagesSms,
    Pastille,
  ],
  template: `
    <ecole-en-tete-page
      titre="Notifications"
      sousTitre="Les SMS d'absence aux responsables"
    >
      <button
        actions
        matButton="outlined"
        type="button"
        [disabled]="occupe()"
        (click)="charger()"
        data-testid="actualiser-notifications"
      >
        Actualiser
      </button>
    </ecole-en-tete-page>

    @if (reglages(); as r) {
      <section
        class="carte reglages"
        aria-label="Réglages des SMS"
        data-testid="reglages-sms"
      >
        <div>
          <p>
            <strong>{{ r.actif ? 'SMS activés' : 'SMS désactivés' }}</strong>
          </p>
          <p class="texte-secondaire">{{ consommation() }}</p>
        </div>
        <button
          matButton="outlined"
          type="button"
          (click)="reglage.set(true)"
          data-testid="modifier-reglages"
        >
          Modifier les réglages
        </button>
      </section>
      @if (alerte(); as message) {
        <p
          class="message"
          [class.erreur]="r.niveau === 'ATTEINT'"
          [class.avertissement]="r.niveau === 'PROCHE'"
          role="status"
          data-testid="alerte-plafond"
        >
          {{ message }}
        </p>
      }
    }

    <div
      class="filtres-courts"
      role="search"
      aria-label="Filtre des notifications"
    >
      <ecole-champ libelle="Journée">
        <mat-form-field appearance="outline">
          <input
            matInput
            type="date"
            [value]="date()"
            [max]="aujourdhui"
            (change)="choisirDate($any($event.target).value)"
            data-testid="filtre-date-notifications"
          />
        </mat-form-field>
      </ecole-champ>
    </div>

    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-notifications">
        {{ message }}
      </p>
    }
    @if (journee(); as j) {
      @if (j.simulation) {
        <p class="message avertissement" data-testid="mode-simulation">
          Mode simulation : aucun SMS ne part réellement. Les familles ne
          reçoivent rien.
        </p>
      }
      @if (j.messages?.length) {
        <table class="cartes" data-testid="table-notifications">
          <caption class="sr-only">
            SMS d'absence de la journée
          </caption>
          <thead>
            <tr>
              <th scope="col">Élève</th>
              <th scope="col">Responsable</th>
              <th scope="col">Message</th>
              <th scope="col">Envoi</th>
            </tr>
          </thead>
          <tbody>
            @for (m of j.messages; track m.id) {
              <tr [attr.data-testid]="'notification-' + m.matricule">
                <td data-label="Élève">
                  <span>
                    <strong>{{ m.eleve }}</strong>
                    <span class="detail">{{ m.matricule }}</span>
                  </span>
                </td>
                <td data-label="Responsable">
                  <span>
                    {{ m.responsable }}
                    @if (m.finTelephone) {
                      <span class="detail"
                        >Tél. finissant par {{ m.finTelephone }}</span
                      >
                    }
                  </span>
                </td>
                <td data-label="Message" class="texte-sms">
                  <span>
                    {{ m.texte }}
                    @if (m.type === 'CORRECTION') {
                      <span class="detail">Correction d'une absence</span>
                    }
                  </span>
                </td>
                <td data-label="Envoi">
                  @switch (m.statut) {
                    @case ('ENVOYEE') {
                      <span>
                        @if (m.simulee) {
                          <ecole-pastille ton="neutre">Simulé</ecole-pastille>
                        } @else {
                          <ecole-pastille ton="primaire">Envoyé</ecole-pastille>
                        }
                        <span class="detail">à {{ heure(m.envoyeeLe) }}</span>
                      </span>
                    }
                    @case ('ANNULEE') {
                      <ecole-pastille ton="neutre">Annulé</ecole-pastille>
                    }
                    @case ('PLAFOND') {
                      <ecole-pastille ton="safran"
                        >Plafond atteint</ecole-pastille
                      >
                    }
                    @case ('ECHEC') {
                      <ecole-pastille ton="bissap">Échec</ecole-pastille>
                    }
                    @default {
                      <ecole-pastille ton="fleuve">En attente</ecole-pastille>
                    }
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      } @else {
        <ecole-etat-vide
          titre="Aucun message ce jour-là"
          [detail]="explication()"
          data-testid="notifications-vide"
        />
      }
    }
    @if (reglage() && reglages(); as r) {
      <ecole-modale-reglages-sms
        [reglages]="r"
        (enregistres)="regler($event)"
        (fermee)="reglage.set(false)"
      />
    }
  `,
  styleUrls: [
    '../../../ui/src/lib/styles/ecran.scss',
    './notifications-familles.scss',
  ],
})
export class NotificationsFamilles {
  private readonly api = inject(Api);
  protected readonly aujourdhui = jourDakar();
  protected readonly date = signal(this.aujourdhui);
  protected readonly journee = signal<NotificationsDto | null>(null);
  protected readonly reglages = signal<ReglagesNotificationsDto | null>(null);
  /** La modale des réglages est ouverte. */
  protected readonly reglage = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);
  /** Une réponse plus ancienne que la dernière demande est ignorée. */
  private demande = 0;

  protected readonly explication = computed(() => {
    if (this.reglages()?.actif === false) {
      return 'Les SMS sont désactivés pour votre école : aucun message ne se prépare.';
    }
    const n = this.journee()?.delaiMinutes ?? 0;
    return `Un message est préparé ${n} minute${n > 1 ? 's' : ''} après l'appel, si l'élève est toujours absent et si un responsable reçoit les notifications. Aucun message ne part entre 21 h et 7 h.`;
  });

  protected readonly consommation = computed(() => {
    const r = this.reglages();
    const consommes = r?.consommes ?? 0;
    const cout = consommes * (r?.prixUnitaire ?? 0);
    return `${nombre(consommes)} SMS ce mois-ci sur ${nombre(r?.plafondMensuel)}, environ ${nombre(cout)} F${r?.simulation ? ' (simulés, rien à payer)' : ''}`;
  });

  protected readonly alerte = computed(() => {
    const r = this.reglages();
    if (!r?.actif) {
      return null;
    }
    switch (r.niveau) {
      case 'ATTEINT':
        return 'Plafond du mois atteint : les absences ne sont plus annoncées. Augmentez le plafond pour reprendre.';
      case 'PROCHE':
        return 'Au moins 80 % du plafond du mois est utilisé.';
      default:
        return null;
    }
  });

  constructor() {
    void this.charger();
  }

  protected async choisirDate(date: string): Promise<void> {
    this.date.set(date || this.aujourdhui);
    this.journee.set(null);
    await this.charger();
  }

  protected async charger(): Promise<void> {
    const moi = ++this.demande;
    this.erreur.set(null);
    this.occupe.set(true);
    try {
      const [journee, reglages] = await Promise.all([
        this.api.invoke(notificationDuJour, { date: this.date() }),
        this.api.invoke(notificationReglages, {}),
      ]);
      if (moi === this.demande) {
        this.journee.set(journee);
        this.reglages.set(reglages);
      }
    } catch (e) {
      if (moi === this.demande) {
        this.erreur.set(messageErreurVs(e));
      }
    } finally {
      if (moi === this.demande) {
        this.occupe.set(false);
      }
    }
  }

  protected regler(reglages: ReglagesNotificationsDto): void {
    this.reglages.set(reglages);
    this.reglage.set(false);
  }

  protected heure(quand: string | undefined): string {
    return quand ? heureDakar(new Date(quand)) : '';
  }
}

function nombre(n = 0): string {
  return n.toLocaleString('fr-FR');
}
