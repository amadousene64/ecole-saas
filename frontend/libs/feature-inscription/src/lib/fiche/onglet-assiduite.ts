import { Component, computed, inject, input, signal } from '@angular/core';
import { AssiduiteDto, SeanceManquee } from '@ecole/api-client';
import { EtatVide, Pastille } from '@ecole/ui';
import { messageErreur } from '../commun/erreurs';
import { ServiceEleves } from '../services/service-eleves';

/**
 * Assiduité : totaux de l'année en cours, puis chaque absence et chaque retard, du plus récent au
 * plus ancien. Une séance annulée ou un jour non travaillé n'y figure plus (calcul du serveur).
 */
@Component({
  selector: 'ecole-onglet-assiduite',
  imports: [EtatVide, Pastille],
  template: `
    <h2>Assiduité{{ annee() }}</h2>
    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-assiduite">
        {{ message }}
      </p>
    }
    @if (assiduite(); as a) {
      @if (a.seances?.length) {
        <dl class="totaux" data-testid="totaux-assiduite">
          <div>
            <dt>Absences</dt>
            <dd class="chiffres">{{ duree(a.minutesAbsence) }}</dd>
            <dd class="detail">{{ compte(a.absences, 'séance') }}</dd>
          </div>
          <div>
            <dt>Demi-journées d'absence</dt>
            <dd class="chiffres">{{ a.demiJourneesAbsence }}</dd>
            <dd class="detail">Vu à aucun appel de la demi-journée</dd>
          </div>
          <div>
            <dt>Retards</dt>
            <dd class="chiffres">{{ a.retards }}</dd>
            <dd class="detail">{{ duree(a.minutesRetard) }} de cours manqué</dd>
          </div>
        </dl>
        <table class="cartes" data-testid="table-assiduite">
          <caption class="sr-only">
            Absences et retards de l'élève
          </caption>
          <thead>
            <tr>
              <th scope="col">Date</th>
              <th scope="col">Horaire</th>
              <th scope="col">Séance</th>
              <th scope="col">Appel</th>
            </tr>
          </thead>
          <tbody>
            @for (s of a.seances; track s.seanceId) {
              <tr>
                <td data-label="Date">{{ jour(s.date) }}</td>
                <td data-label="Horaire" class="horaire">
                  {{ heure(s.debut) }} – {{ heure(s.fin) }}
                </td>
                <td data-label="Séance">{{ cours(s) }}</td>
                <td data-label="Appel">
                  @if (s.statut === 'ABSENT') {
                    <ecole-pastille ton="bissap">Absent</ecole-pastille>
                  } @else {
                    <ecole-pastille ton="safran"
                      >Arrivé à {{ heure(s.heureArrivee) }}</ecole-pastille
                    >
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      } @else {
        <ecole-etat-vide
          titre="Aucune absence ni aucun retard"
          detail="Les absences et les retards notés pendant les appels s'affichent ici."
          data-testid="assiduite-vide"
        />
      }
    }
  `,
  styleUrls: [
    '../../../../ui/src/lib/styles/ecran.scss',
    './onglet-assiduite.scss',
  ],
})
export class OngletAssiduite {
  readonly eleveId = input.required<string>();
  private readonly service = inject(ServiceEleves);

  protected readonly assiduite = signal<AssiduiteDto | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly annee = computed(() => {
    const annee = this.assiduite()?.annee;
    return annee ? ` ${annee}` : '';
  });

  constructor() {
    queueMicrotask(() => void this.charger());
  }

  private async charger(): Promise<void> {
    try {
      this.assiduite.set(await this.service.assiduite(this.eleveId()));
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  /** « 45 min », « 2 h », « 3 h 30 ». */
  protected duree(minutes = 0): string {
    const h = Math.floor(minutes / 60);
    const m = minutes % 60;
    if (h === 0) {
      return `${m} min`;
    }
    return m === 0 ? `${h} h` : `${h} h ${String(m).padStart(2, '0')}`;
  }

  protected compte(n = 0, mot: string): string {
    return `${n} ${mot}${n > 1 ? 's' : ''}`;
  }

  /** « mer. 04/11/2026 ». */
  protected jour(date = ''): string {
    return new Date(`${date}T00:00:00`).toLocaleDateString('fr-FR', {
      weekday: 'short',
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
    });
  }

  protected heure(h = ''): string {
    return h.slice(0, 5);
  }

  /** La matière et le groupe ; sans matière, l'appel vaut pour la demi-journée. */
  protected cours(s: SeanceManquee): string {
    const quoi = s.matiere ?? 'Demi-journée';
    return s.groupe ? `${quoi} (${s.groupe})` : quoi;
  }
}
