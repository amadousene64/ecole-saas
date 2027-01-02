import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import {
  Api,
  SeanceDto,
  seanceDeMesCycles,
  seanceSignalerAbsenceEnseignant,
} from '@ecole/api-client';
import { Avatar, Classe, Confirmation, EnTetePage, Pastille } from '@ecole/ui';
import { libelleSeanceVs, messageErreurVs } from '@ecole/feature-vie-scolaire';

/**
 * Séances du jour des classes de mes cycles (surveillant) : qui a cours, où, avec qui. Une séance
 * dont l'enseignant est absent s'annule ici (aucun appel attendu) ; toute autre annulation reste à
 * la direction et au censeur.
 */
@Component({
  selector: 'ecole-seances-surveillance',
  imports: [
    Avatar,
    Classe,
    Confirmation,
    EnTetePage,
    MatButtonModule,
    Pastille,
  ],
  template: `
    <ecole-en-tete-page
      titre="Séances du jour"
      sousTitre="Les classes de vos cycles"
    />
    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-seances">
        {{ message }}
      </p>
    }
    <table class="cartes" data-testid="table-seances-surveillance">
      <thead>
        <tr>
          <th>Horaire</th>
          <th>Classe</th>
          <th>Séance</th>
          <th>Enseignant</th>
          <th>État</th>
          <th><span class="sr-only">Actions</span></th>
        </tr>
      </thead>
      <tbody>
        @for (s of seances(); track s.id) {
          <tr [attr.data-testid]="'seance-' + s.classe + '-' + heure(s.debut)">
            <td data-label="Horaire" class="chiffres">
              {{ heure(s.debut) }} – {{ heure(s.fin) }}
            </td>
            <td data-label="Classe">
              <ecole-classe [nom]="s.classe ?? ''" [cycle]="s.codeCycle" />
            </td>
            <td data-label="Séance">{{ libelle(s) }}</td>
            <td data-label="Enseignant">
              @if (s.enseignant; as nom) {
                <span class="personne"
                  ><ecole-avatar [nom]="nom" /><span>{{ nom }}</span></span
                >
              } @else {
                —
              }
            </td>
            <td data-label="État">
              @if (s.statut === 'ANNULEE') {
                <span
                  ><ecole-pastille ton="bissap">Annulée</ecole-pastille
                  ><span class="detail">{{ s.motif }}</span></span
                >
              } @else {
                <ecole-pastille ton="primaire">Prévue</ecole-pastille>
              }
            </td>
            <td data-label="Actions">
              @if (s.statut === 'PREVUE') {
                <button
                  matButton
                  type="button"
                  (click)="aAnnuler.set(s)"
                  [attr.data-testid]="
                    'absence-' + s.classe + '-' + heure(s.debut)
                  "
                >
                  Enseignant absent
                </button>
              }
            </td>
          </tr>
        } @empty {
          <tr>
            <td colspan="6" class="aide">
              Aucune séance aujourd'hui dans vos cycles.
            </td>
          </tr>
        }
      </tbody>
    </table>
    @if (aAnnuler(); as s) {
      <ecole-confirmation
        titre="Enseignant absent"
        [consequence]="
          s.classe +
          ' · ' +
          libelle(s) +
          ' à ' +
          heure(s.debut) +
          ' : la séance est annulée, aucun appel ni aucune absence ne sont attendus.'
        "
        action="Annuler la séance"
        testId="confirmer-absence"
        [ouverte]="true"
        [occupe]="occupe()"
        [erreur]="erreurAction()"
        (confirmee)="annuler(s)"
        (annulee)="aAnnuler.set(null)"
      />
    }
  `,
  styleUrl: '../../../../libs/ui/src/lib/styles/ecran.scss',
})
export class SeancesSurveillance {
  private readonly api = inject(Api);
  protected readonly libelle = libelleSeanceVs;
  protected readonly heure = (h: string | undefined) => (h ?? '').slice(0, 5);

  protected readonly seances = signal<SeanceDto[]>([]);
  protected readonly aAnnuler = signal<SeanceDto | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly erreurAction = signal<string | null>(null);
  protected readonly occupe = signal(false);

  constructor() {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      this.seances.set(await this.api.invoke(seanceDeMesCycles, {}));
    } catch {
      this.erreur.set(
        'Les séances du jour n’ont pas pu être chargées. Réessayez.',
      );
    }
  }

  protected async annuler(s: SeanceDto): Promise<void> {
    this.erreurAction.set(null);
    this.occupe.set(true);
    try {
      await this.api.invoke(seanceSignalerAbsenceEnseignant, {
        id: s.id ?? '',
        'If-Match': `"${s.version ?? 0}"`,
      });
      this.aAnnuler.set(null);
      await this.charger();
    } catch (e) {
      this.erreurAction.set(messageErreurVs(e));
    } finally {
      this.occupe.set(false);
    }
  }
}
