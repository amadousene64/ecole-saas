import { Component, inject, signal } from '@angular/core';
import {
  Api,
  CoursEnseignantDto,
  SeanceDto,
  emploiDuTempsMaSemaine,
  seanceMiennes,
} from '@ecole/api-client';
import { Classe, EnTetePage, Pastille } from '@ecole/ui';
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
  imports: [Classe, EnTetePage, Pastille],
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
    <ul class="journee" data-testid="mes-seances-du-jour">
      @for (s of seances(); track s.id) {
        <li
          class="carte"
          [class.annulee]="s.statut === 'ANNULEE'"
          [attr.data-testid]="'ma-seance-' + s.classe + '-' + heure(s.debut)"
        >
          <span class="heures chiffres">
            <strong>{{ heure(s.debut) }}</strong>
            <span class="sr-only"> à </span>
            <span class="detail">{{ heure(s.fin) }}</span>
          </span>
          <span class="quoi">
            <strong>{{ libelle(s) }}</strong>
            @if (s.salle) {
              <span class="detail">{{ s.salle }}</span>
            }
            @if (s.remplacantId) {
              <ecole-pastille ton="fleuve" icone="echange"
                >Remplacement</ecole-pastille
              >
            }
            @if (s.statut === 'ANNULEE') {
              <ecole-pastille ton="bissap">Annulée</ecole-pastille>
            } @else {
              <ecole-pastille ton="primaire">Prévue</ecole-pastille>
            }
          </span>
          <ecole-classe [nom]="s.classe ?? ''" [cycle]="s.codeCycle" />
        </li>
      } @empty {
        <li class="carte aide" data-testid="aucune-seance">
          Aucune séance aujourd'hui.
        </li>
      }
    </ul>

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
            <td data-label="Horaire" class="chiffres">
              {{ heure(c.debut) }} – {{ heure(c.fin) }}
            </td>
            <td data-label="Classe"><ecole-classe [nom]="c.classe ?? ''" /></td>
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
  styleUrls: [
    '../../../../libs/ui/src/lib/styles/ecran.scss',
    './mes-seances.scss',
  ],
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
