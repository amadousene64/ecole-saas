import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTabsModule } from '@angular/material/tabs';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  Api,
  EleveSignale,
  LigneAppel,
  SeanceSignalee,
  SuiviAppelsDto,
  suiviAppelsDuJour,
} from '@ecole/api-client';
import {
  Avatar,
  Champ,
  CHAMPS_FORMULAIRE,
  Classe,
  EnTetePage,
  Pastille,
} from '@ecole/ui';
import { ModaleContacts } from './modale-contacts';
import {
  enClair,
  heureCourte,
  jourDakar,
  messageErreurVs,
  pluriel,
} from './seances-commun';

type Etat = NonNullable<LigneAppel['etat']>;

/** Ce qui demande une action d'abord ; les séances annulées n'attendent rien, en dernier. */
const GROUPES: { titre: string; etats: Etat[] }[] = [
  { titre: 'À relancer', etats: ['EN_RETARD', 'NON_FAIT'] },
  { titre: 'À faire maintenant', etats: ['A_FAIRE'] },
  { titre: 'Faits', etats: ['FAIT'] },
  { titre: 'Plus tard', etats: ['PAS_OUVERT'] },
  { titre: 'Annulées', etats: ['ANNULE'] },
];

const CYCLES: Record<string, string> = {
  ELEMENTAIRE: 'Élémentaire',
  MOYEN: 'Moyen',
  SECONDAIRE: 'Secondaire',
};

/**
 * Appels d'une journée, pour la vie scolaire : ceux qui manquent d'abord, puis les élèves absents
 * ou en retard et le téléphone de leurs responsables. La direction et le censeur voient toute
 * l'école, le surveillant ses cycles (le serveur filtre).
 */
@Component({
  selector: 'ecole-suivi-appels',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    Avatar,
    Champ,
    Classe,
    EnTetePage,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatTabsModule,
    ModaleContacts,
    Pastille,
    RouterLink,
  ],
  template: `
    <ecole-en-tete-page titre="Appels du jour" [sousTitre]="sousTitre()">
      <button
        actions
        matButton="outlined"
        type="button"
        [disabled]="occupe()"
        (click)="charger()"
        data-testid="actualiser-appels"
      >
        Actualiser
      </button>
    </ecole-en-tete-page>

    <div class="filtres-courts" role="search" aria-label="Filtres des appels">
      <ecole-champ libelle="Journée">
        <mat-form-field appearance="outline">
          <input
            matInput
            type="date"
            [value]="date()"
            [max]="aujourdhui"
            (change)="choisirDate($any($event.target).value)"
            data-testid="filtre-date-appels"
          />
        </mat-form-field>
      </ecole-champ>
      @if (cycles().length > 1) {
        <ecole-champ libelle="Cycle">
          <mat-form-field appearance="outline">
            <mat-select
              [value]="cycle()"
              (selectionChange)="cycle.set($event.value)"
              data-testid="filtre-cycle-appels"
            >
              <mat-option value="">Tous les cycles</mat-option>
              @for (c of cycles(); track c) {
                <mat-option [value]="c">{{ nomCycle(c) }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </ecole-champ>
      }
    </div>

    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-appels">
        {{ message }}
      </p>
    }

    @if (suivi()) {
      <mat-tab-group
        mat-stretch-tabs="false"
        mat-align-tabs="start"
        animationDuration="0ms"
      >
        <mat-tab label="Appels">
          <table class="cartes appels" data-testid="table-appels">
            <colgroup>
              <col class="col-horaire" />
              <col class="col-classe" />
              <col />
              <col class="col-appel" />
              <col class="col-actions" />
            </colgroup>
            <thead class="sr-only">
              <tr>
                <th scope="col">Horaire</th>
                <th scope="col">Classe</th>
                <th scope="col">Séance</th>
                <th scope="col">Appel</th>
                <th scope="col">Actions</th>
              </tr>
            </thead>
            @for (g of groupes(); track g.titre) {
              <tbody>
                <tr class="groupe">
                  <th colspan="5" scope="rowgroup">
                    {{ g.titre }} ({{ g.lignes.length }})
                  </th>
                </tr>
                @for (a of g.lignes; track a.seanceId) {
                  <tr
                    [attr.data-testid]="
                      'appel-' + a.classe + '-' + heure(a.debut)
                    "
                  >
                    <td data-label="Horaire" class="chiffres">
                      {{ heure(a.debut) }} – {{ heure(a.fin) }}
                    </td>
                    <td data-label="Classe">
                      <ecole-classe
                        [nom]="a.classe ?? ''"
                        [cycle]="a.codeCycle"
                      />
                    </td>
                    <td data-label="Séance">
                      <span>
                        <strong>{{ cours(a) }}</strong>
                        <span class="detail">{{
                          a.enseignant ?? 'Aucun enseignant affecté'
                        }}</span>
                      </span>
                    </td>
                    <td data-label="Appel">
                      @switch (a.etat) {
                        @case ('FAIT') {
                          <span>
                            <ecole-pastille ton="primaire">Fait</ecole-pastille>
                            <span class="detail">{{ bilan(a) }}</span>
                          </span>
                        }
                        @case ('EN_RETARD') {
                          <ecole-pastille ton="safran"
                            >En retard</ecole-pastille
                          >
                        }
                        @case ('NON_FAIT') {
                          <ecole-pastille ton="bissap">Non fait</ecole-pastille>
                        }
                        @case ('A_FAIRE') {
                          <ecole-pastille ton="fleuve">À faire</ecole-pastille>
                        }
                        @case ('ANNULE') {
                          <ecole-pastille ton="neutre"
                            >Séance annulée</ecole-pastille
                          >
                        }
                        @default {
                          <ecole-pastille ton="neutre"
                            >Pas encore ouvert</ecole-pastille
                          >
                        }
                      }
                    </td>
                    <td data-label="Actions">
                      @if (action(a); as libelle) {
                        <a
                          matButton
                          [routerLink]="[a.seanceId]"
                          [attr.data-testid]="
                            'ouvrir-appel-' + a.classe + '-' + heure(a.debut)
                          "
                          >{{ libelle
                          }}<span class="sr-only">
                            de {{ a.classe }} à {{ heure(a.debut) }}</span
                          ></a
                        >
                      }
                    </td>
                  </tr>
                }
              </tbody>
            } @empty {
              <tbody>
                <tr>
                  <td colspan="5" class="aide" data-testid="aucun-appel">
                    Aucune séance ce jour-là (jour férié, sans cours, ou emploi
                    du temps à saisir).
                  </td>
                </tr>
              </tbody>
            }
          </table>
        </mat-tab>
        <mat-tab [label]="ongletEleves()">
          <table class="cartes" data-testid="table-absents">
            <thead>
              <tr>
                <th scope="col">Élève</th>
                <th scope="col">Classe</th>
                <th scope="col">Séances</th>
                <th scope="col"><span class="sr-only">Actions</span></th>
              </tr>
            </thead>
            <tbody>
              @for (e of eleves(); track e.inscriptionId) {
                <tr [attr.data-testid]="'absent-' + e.matricule">
                  <td data-label="Élève">
                    <span class="personne">
                      <ecole-avatar [nom]="nom(e)" />
                      <span>
                        <strong>{{ nom(e) }}</strong>
                        <span class="detail chiffres">{{ e.matricule }}</span>
                      </span>
                    </span>
                  </td>
                  <td data-label="Classe">
                    <ecole-classe
                      [nom]="e.classe ?? ''"
                      [cycle]="e.codeCycle"
                    />
                  </td>
                  <td data-label="Séances">
                    <ul class="signalees">
                      @for (s of e.seances; track s.seanceId) {
                        <li>
                          <ecole-pastille
                            [ton]="s.statut === 'ABSENT' ? 'bissap' : 'safran'"
                            >{{ signalement(s) }}</ecole-pastille
                          >
                          <span class="matiere">{{ cours(s) }}</span>
                        </li>
                      }
                    </ul>
                  </td>
                  <td data-label="Actions">
                    @if (contactsOuverts()) {
                      <button
                        matButton
                        type="button"
                        (click)="contactsDe.set(e)"
                        [attr.data-testid]="'contacts-' + e.matricule"
                      >
                        Contacts<span class="sr-only"> de {{ nom(e) }}</span>
                      </button>
                    }
                  </td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="4" class="aide" data-testid="aucun-absent">
                    Aucun élève absent ou en retard dans les appels déjà faits.
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </mat-tab>
      </mat-tab-group>
    }
    @if (contactsDe(); as e) {
      <ecole-modale-contacts
        [eleve]="nom(e)"
        [inscriptionId]="e.inscriptionId ?? ''"
        [date]="date()"
        (fermee)="contactsDe.set(null)"
      />
    }
  `,
  styleUrls: ['../../../ui/src/lib/styles/ecran.scss', './suivi-appels.scss'],
})
export class SuiviAppels {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  protected readonly heure = heureCourte;
  protected readonly aujourdhui = jourDakar();
  protected readonly nom = (e: EleveSignale) => `${e.prenoms} ${e.nom}`;
  protected readonly nomCycle = (c: string) => CYCLES[c] ?? c;

  protected readonly date = signal(
    this.route.snapshot.queryParamMap.get('date') ?? this.aujourdhui,
  );
  protected readonly cycle = signal('');
  protected readonly suivi = signal<SuiviAppelsDto | null>(null);
  protected readonly contactsDe = signal<EleveSignale | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);
  /** Une réponse plus ancienne que la dernière demande est ignorée. */
  private demande = 0;

  protected readonly sousTitre = computed(() =>
    this.date() === this.aujourdhui
      ? "Les appels d'aujourd'hui et les élèves absents"
      : `Les appels du ${enClair(this.date())} et les élèves absents`,
  );

  /** Cycles présents dans la réponse, dans l'ordre de l'école. */
  protected readonly cycles = computed(() => {
    const presents = new Set(this.suivi()?.appels?.map((a) => a.codeCycle));
    return Object.keys(CYCLES).filter((c) => presents.has(c as never));
  });
  private readonly retenu = (x: { codeCycle?: string }) =>
    !this.cycle() || x.codeCycle === this.cycle();

  protected readonly groupes = computed(() => {
    const appels = (this.suivi()?.appels ?? []).filter(this.retenu);
    return GROUPES.map(({ titre, etats }) => ({
      titre,
      lignes: appels.filter((a) => a.etat && etats.includes(a.etat)),
    })).filter((g) => g.lignes.length > 0);
  });
  /** Le serveur ne donne plus les téléphones au-delà de 7 jours. */
  protected readonly contactsOuverts = computed(
    () =>
      Date.parse(this.aujourdhui) - Date.parse(this.date()) <= 7 * 86_400_000,
  );
  protected readonly eleves = computed(() =>
    (this.suivi()?.eleves ?? []).filter(this.retenu),
  );

  protected readonly ongletEleves = computed(
    () => `Absents et retards (${this.eleves().length})`,
  );

  constructor() {
    void this.charger();
  }

  protected async choisirDate(date: string): Promise<void> {
    this.date.set(date || this.aujourdhui);
    this.suivi.set(null);
    this.cycle.set('');
    // Revenir d'une feuille, ou recharger la page, garde la journée.
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        date: this.date() === this.aujourdhui ? null : this.date(),
      },
      replaceUrl: true,
    });
    await this.charger();
  }

  protected async charger(): Promise<void> {
    const moi = ++this.demande;
    this.erreur.set(null);
    this.occupe.set(true);
    try {
      const suivi = await this.api.invoke(suiviAppelsDuJour, {
        date: this.date(),
      });
      if (moi === this.demande) {
        this.suivi.set(suivi);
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

  /** La matière et le groupe ; sans matière, l'appel vaut pour la demi-journée. */
  protected cours(a: { matiere?: string; groupe?: string }): string {
    const quoi = a.matiere ?? 'Demi-journée';
    return a.groupe ? `${quoi} (${a.groupe})` : quoi;
  }

  protected bilan(a: LigneAppel): string {
    const parts = [
      a.absents ? pluriel(a.absents, 'absent') : '',
      a.retards ? pluriel(a.retards, 'retard') : '',
    ].filter(Boolean);
    return parts.join(', ') || 'Tous présents';
  }

  protected action(a: LigneAppel): string | null {
    switch (a.etat) {
      case 'FAIT':
        return "Voir l'appel";
      case 'A_FAIRE':
      case 'EN_RETARD':
      case 'NON_FAIT':
        return "Faire l'appel";
      default:
        return null;
    }
  }

  /** « Absent à 08:00 » ou « Arrivé à 08:20 ». */
  protected signalement(s: SeanceSignalee): string {
    return s.statut === 'ABSENT'
      ? `Absent à ${heureCourte(s.debut)}`
      : `Arrivé à ${heureCourte(s.heureArrivee)}`;
  }
}
