import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Api, notificationDuJour, NotificationsDto } from '@ecole/api-client';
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
                <td data-label="Message" class="texte-sms">{{ m.texte }}</td>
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
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);
  /** Une réponse plus ancienne que la dernière demande est ignorée. */
  private demande = 0;

  protected readonly explication = computed(() => {
    const n = this.journee()?.delaiMinutes ?? 0;
    return `Un message est préparé ${n} minute${n > 1 ? 's' : ''} après l'appel, si l'élève est toujours absent et si un responsable reçoit les notifications. Aucun message ne part entre 21 h et 7 h.`;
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
      const journee = await this.api.invoke(notificationDuJour, {
        date: this.date(),
      });
      if (moi === this.demande) {
        this.journee.set(journee);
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

  protected heure(quand: string | undefined): string {
    return quand ? heureDakar(new Date(quand)) : '';
  }
}
