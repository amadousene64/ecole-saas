import { Component, inject, signal } from '@angular/core';
import {
  Api,
  CoursEnseignantDto,
  SeanceDto,
  emploiDuTempsMaSemaine,
  seanceMiennes,
} from '@ecole/api-client';
import { EnTetePage, Pastille } from '@ecole/ui';
import { libelleSeanceVs } from './seances-commun';

const JOURS: Record<string, string> = {
  MONDAY: 'Lundi',
  TUESDAY: 'Mardi',
  WEDNESDAY: 'Mercredi',
  THURSDAY: 'Jeudi',
  FRIDAY: 'Vendredi',
  SATURDAY: 'Samedi',
  SUNDAY: 'Dimanche',
};

/**
 * « Mes séances » de l'enseignant : celles du jour (remplacements compris, annulées signalées
 * sans motif) et sa semaine d'après ses affectations.
 */
@Component({
  selector: 'ecole-mes-seances',
  imports: [EnTetePage, Pastille],
  template: `
    <ecole-en-tete-page
      titre="Mes séances"
      sousTitre="Aujourd'hui, puis votre semaine"
    />
    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-mes-seances">
        {{ message }}
      </p>
    }
    <h2>Aujourd'hui</h2>
    <table class="cartes" data-testid="mes-seances-du-jour">
      <thead>
        <tr>
          <th>Horaire</th>
          <th>Classe</th>
          <th>Séance</th>
          <th>État</th>
        </tr>
      </thead>
      <tbody>
        @for (s of seances(); track s.id) {
          <tr
            [attr.data-testid]="'ma-seance-' + s.classe + '-' + heure(s.debut)"
          >
            <td data-label="Horaire" class="mono">
              {{ heure(s.debut) }} – {{ heure(s.fin) }}
            </td>
            <td data-label="Classe">{{ s.classe }}</td>
            <td data-label="Séance">
              {{ libelle(s) }}
              @if (s.salle) {
                <span class="aide"> · {{ s.salle }}</span>
              }
              @if (s.remplacantId) {
                <ecole-pastille ton="fleuve">Remplacement</ecole-pastille>
              }
            </td>
            <td data-label="État">
              @if (s.statut === 'ANNULEE') {
                <ecole-pastille ton="bissap">Annulée</ecole-pastille>
              } @else {
                <ecole-pastille ton="primaire">Prévue</ecole-pastille>
              }
            </td>
          </tr>
        } @empty {
          <tr>
            <td colspan="4" class="aide" data-testid="aucune-seance">
              Aucune séance aujourd'hui.
            </td>
          </tr>
        }
      </tbody>
    </table>

    <h2>Ma semaine</h2>
    <table class="cartes" data-testid="ma-semaine">
      <thead>
        <tr>
          <th>Jour</th>
          <th>Horaire</th>
          <th>Classe</th>
          <th>Cours</th>
        </tr>
      </thead>
      <tbody>
        @for (c of semaine(); track $index) {
          <tr>
            <td data-label="Jour">{{ jour(c.jour) }}</td>
            <td data-label="Horaire" class="mono">
              {{ heure(c.debut) }} – {{ heure(c.fin) }}
            </td>
            <td data-label="Classe">{{ c.classe }}</td>
            <td data-label="Cours">
              {{ coursLibelle(c) }}
              @if (c.salle) {
                <span class="aide"> · {{ c.salle }}</span>
              }
            </td>
          </tr>
        } @empty {
          <tr>
            <td colspan="4" class="aide">
              Pas encore d'emploi du temps pour vos affectations en cours.
            </td>
          </tr>
        }
      </tbody>
    </table>
  `,
  styleUrl: '../../../../libs/ui/src/lib/styles/ecran.scss',
})
export class MesSeances {
  private readonly api = inject(Api);
  protected readonly libelle = libelleSeanceVs;
  protected readonly heure = (h: string | undefined) => (h ?? '').slice(0, 5);
  protected readonly jour = (j: string | undefined) => JOURS[j ?? ''] ?? '';

  protected readonly seances = signal<SeanceDto[]>([]);
  protected readonly semaine = signal<CoursEnseignantDto[]>([]);
  protected readonly erreur = signal<string | null>(null);

  constructor() {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      const [seances, semaine] = await Promise.all([
        this.api.invoke(seanceMiennes, {}),
        this.api.invoke(emploiDuTempsMaSemaine, {}),
      ]);
      this.seances.set(seances);
      this.semaine.set(semaine);
    } catch {
      this.erreur.set('Vos séances n’ont pas pu être chargées. Réessayez.');
    }
  }

  protected coursLibelle(c: CoursEnseignantDto): string {
    const quoi =
      c.demiJournee === 'MATIN'
        ? 'Matin (titulaire)'
        : c.demiJournee === 'APRES_MIDI'
          ? 'Après-midi (titulaire)'
          : (c.matiere ?? '');
    return c.groupe ? `${quoi} · ${c.groupe}` : quoi;
  }
}
