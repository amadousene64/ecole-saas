import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import {
  ClasseDto,
  CoursPublie,
  CoursSemaineType,
  CreneauDto,
  MatiereDto,
  SalleDto,
  SemaineTypeDto,
} from '@ecole/api-client';
import { Acces } from '@ecole/auth';
import {
  CHAMPS_FORMULAIRE,
  Champ,
  Confirmation,
  EnTetePage,
  EtatVide,
} from '@ecole/ui';
import { Droits } from '../commun/droits';
import { nomCycle } from '../commun/etiquettes';
import { messageErreur } from '../commun/erreurs';
import { heure } from '../enseignements/modale-creneau';
import { ServiceAnnees } from '../services/service-annees';
import { ServiceClasses } from '../services/service-classes';
import {
  aujourdhui,
  CodeJour,
  JOURS_SEMAINE,
  plusJours,
  ServiceEmploiDuTemps,
} from '../services/service-emploi-du-temps';
import { ServiceEnseignements } from '../services/service-enseignements';
import { ServiceStructure } from '../services/service-structure';
import { CoursSaisi, ModaleCours } from './modale-cours';

/** Cours du brouillon, avec ses libellés. */
interface CoursBrouillon extends CoursPublie {
  matiere?: string;
  salle?: string;
  enseignant?: string;
}

/**
 * Semaine type d'une classe, en versions datées : la version en vigueur à une date, la suivante
 * déjà publiée. La direction et le censeur la modifient en publiant une nouvelle version, au plus
 * tôt demain : les séances passées et celles du jour ne changent pas. Le secrétariat la consulte.
 */
@Component({
  selector: 'ecole-page-emploi-du-temps',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    Champ,
    Confirmation,
    DatePipe,
    EnTetePage,
    EtatVide,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    ModaleCours,
    RouterLink,
  ],
  template: `
    <ecole-en-tete-page
      titre="Emploi du temps"
      sousTitre="La semaine type de chaque classe ; les séances du jour en découlent"
    >
      @if (
        peutGerer() &&
        semaine() &&
        !edition() &&
        parSeance() &&
        creneaux().length > 0
      ) {
        <button
          actions
          matButton="filled"
          type="button"
          (click)="modifier()"
          data-testid="modifier-emploi-du-temps"
        >
          Modifier
        </button>
      }
    </ecole-en-tete-page>

    <div class="filtres-courts" role="search" aria-label="Choix de la classe">
      <ecole-champ libelle="Classe">
        <mat-form-field appearance="outline">
          <mat-select
            [value]="classeId()"
            (selectionChange)="choisirClasse($event.value)"
            [disabled]="edition()"
            data-testid="filtre-classe-edt"
          >
            @for (c of classes(); track c.id) {
              <mat-option [value]="c.id">{{ c.nom }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      </ecole-champ>
      @if (!edition()) {
        <ecole-champ libelle="À la date du">
          <mat-form-field appearance="outline">
            <input
              matInput
              type="date"
              [value]="date()"
              (change)="choisirDate($any($event.target).value)"
              data-testid="filtre-date-edt"
            />
          </mat-form-field>
        </ecole-champ>
      }
      @if (parSeance() && groupesAffiches().length > 0) {
        <ul class="legende" aria-label="Groupes de matières">
          @for (g of groupesAffiches(); track g.nom) {
            <li>
              <span
                class="pastille-groupe"
                [class]="g.ton"
                aria-hidden="true"
              ></span
              >{{ g.nom }}
            </li>
          }
        </ul>
      }
    </div>

    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-edt">
        {{ message }}
      </p>
    }

    @if (semaine(); as s) {
      @if (!parSeance()) {
        <p class="aide" data-testid="edt-demi-journee">
          {{ s.classe }} fait l'appel par demi-journée : pas d'emploi du temps
          par matière. Les séances du matin et de l'après-midi suivent la grille
          horaire du cycle.
        </p>
      } @else if (creneaux().length === 0) {
        <ecole-etat-vide
          titre="Grille horaire à créer"
          [detail]="
            'Le cycle ' +
            nomCycle({ code: s.codeCycle }) +
            ' n’a encore aucun créneau de cours. Ajoutez-les d’abord : l’emploi du temps se remplit ensuite.'
          "
        >
          @if (droits.peutOrganiser()) {
            <a
              matButton="filled"
              routerLink="/etablissement/enseignements"
              fragment="grille"
              data-testid="creer-grille"
              >Créer la grille horaire</a
            >
          }
        </ecole-etat-vide>
      } @else {
        @if (!edition()) {
          <p class="aide" data-testid="edt-version">
            @if (s.enVigueur; as v) {
              En vigueur depuis le {{ v.valableDu | date: 'dd/MM/yyyy' }}
              @if (v.valableAu) {
                , jusqu'au {{ veille(v.valableAu) | date: 'dd/MM/yyyy' }}
              }
              .
            } @else {
              Aucun emploi du temps en vigueur à cette date.
            }
          </p>
          @if (s.aVenir; as v) {
            <p class="message info" data-testid="edt-a-venir">
              Une nouvelle version vaut à partir du
              {{ v.valableDu | date: 'dd/MM/yyyy' }}.
              <button
                matButton
                type="button"
                (click)="choisirDate(v.valableDu!)"
              >
                La voir
              </button>
            </p>
          }
          @for (a of s.alertes ?? []; track a) {
            <p class="message avertissement" role="status">{{ a }}</p>
          }
        } @else {
          <div class="filtres-courts">
            <ecole-champ libelle="Valable à partir du">
              <mat-form-field appearance="outline">
                <input
                  matInput
                  type="date"
                  [min]="auPlusTot()"
                  [value]="valableDu()"
                  (change)="valableDu.set($any($event.target).value)"
                  data-testid="champ-valable-du"
                />
                <mat-hint>
                  @if (s.jeton) {
                    Au plus tôt demain : le passé et le jour même ne changent
                    pas.
                  } @else {
                    Dès aujourd'hui pour un premier emploi du temps.
                  }
                </mat-hint>
              </mat-form-field>
            </ecole-champ>
          </div>
        }

        <div
          class="defilement-tableau"
          tabindex="0"
          role="region"
          aria-label="Semaine de la classe"
        >
          <table class="grille-edt" data-testid="grille-edt">
            <thead>
              <tr>
                <th scope="col"><span class="sr-only">Créneau</span></th>
                @for (j of jours(); track j.code) {
                  <th scope="col">{{ j.long }}</th>
                }
              </tr>
            </thead>
            <tbody>
              @for (c of lignes(); track c.id) {
                @if (c.type === 'PAUSE') {
                  <tr class="pause">
                    <th scope="row" class="chiffres">{{ heure(c.debut) }}</th>
                    <td [attr.colspan]="jours().length">
                      {{ c.libelle || 'Pause' }}
                    </td>
                  </tr>
                } @else {
                  <tr>
                    <th scope="row" class="chiffres">
                      <strong>{{ heure(c.debut) }}</strong>
                      <span class="sr-only"> à </span>
                      <span class="detail">{{ heure(c.fin) }}</span>
                    </th>
                    @for (j of jours(); track j.code) {
                      <td
                        [attr.data-testid]="
                          'case-' + j.code + '-' + heure(c.debut)
                        "
                      >
                        @if (c.jours?.includes(j.code)) {
                          @for (k of coursDe(j.code, c.id!); track $index) {
                            <div class="cours" [class]="ton(k.matiereId)">
                              <strong>{{ k.matiere }}</strong>
                              @if (k.groupe) {
                                <span>{{ k.groupe }}</span>
                              }
                              @if (k.enseignant && !edition()) {
                                <span>{{ k.enseignant }}</span>
                              }
                              @if (k.salle) {
                                <span>{{ k.salle }}</span>
                              }
                              @if (edition()) {
                                <button
                                  matButton
                                  type="button"
                                  (click)="retirer(k)"
                                >
                                  Retirer<span class="sr-only">
                                    {{ k.matiere }}</span
                                  >
                                </button>
                              }
                            </div>
                          }
                          @if (edition()) {
                            <button
                              matButton
                              type="button"
                              (click)="
                                ajoutCase.set({ jour: j.code, creneau: c })
                              "
                              [attr.data-testid]="
                                'ajouter-' + j.code + '-' + heure(c.debut)
                              "
                            >
                              Ajouter<span class="sr-only">
                                un cours le {{ j.long }} à
                                {{ heure(c.debut) }}</span
                              >
                            </button>
                          }
                        }
                      </td>
                    }
                  </tr>
                }
              }
            </tbody>
          </table>
        </div>

        @if (edition()) {
          <div class="actions">
            <button
              matButton="outlined"
              type="button"
              (click)="edition.set(false)"
            >
              Abandonner
            </button>
            <button
              matButton="filled"
              type="button"
              [disabled]="!valableDu()"
              (click)="aPublier.set(true)"
              data-testid="publier-emploi-du-temps"
            >
              Publier
            </button>
          </div>
        }
      }
    }

    @if (ajoutCase(); as a) {
      <ecole-modale-cours
        [case]="libelleCase(a.jour, a.creneau)"
        [matieres]="matieresDuCycle()"
        [salles]="sallesActives()"
        (ajoute)="ajouter(a.jour, a.creneau, $event)"
        (fermee)="ajoutCase.set(null)"
      />
    }
    @if (aPublier()) {
      <ecole-confirmation
        titre="Publier l'emploi du temps"
        [consequence]="
          'Cette version vaut à partir du ' +
          (valableDu() | date: 'dd/MM/yyyy') +
          ' (' +
          brouillon().length +
          ' cours). Les séances déjà passées ne changent pas.'
        "
        action="Publier"
        testId="confirmer-publication"
        [ouverte]="true"
        [occupe]="occupe()"
        [erreur]="erreurPublication()"
        (confirmee)="publier()"
        (annulee)="aPublier.set(false)"
      />
    }
  `,
  styleUrls: [
    '../../../../ui/src/lib/styles/ecran.scss',
    './page-emploi-du-temps.scss',
  ],
})
export class PageEmploiDuTemps {
  private readonly service = inject(ServiceEmploiDuTemps);
  private readonly serviceAnnees = inject(ServiceAnnees);
  private readonly serviceClasses = inject(ServiceClasses);
  private readonly enseignements = inject(ServiceEnseignements);
  private readonly structure = inject(ServiceStructure);
  protected readonly peutGerer = inject(Acces).signalPour(
    'emploidutemps.gerer',
  );
  protected readonly droits = inject(Droits);
  protected readonly heure = heure;
  protected readonly nomCycle = nomCycle;
  protected readonly veille = (iso: string) => plusJours(iso, -1);

  protected readonly classes = signal<ClasseDto[]>([]);
  protected readonly classeId = signal<string | null>(null);
  protected readonly date = signal(aujourdhui());
  protected readonly semaine = signal<SemaineTypeDto | null>(null);
  protected readonly creneaux = signal<CreneauDto[]>([]);
  private readonly pauses = signal<CreneauDto[]>([]);
  protected readonly matieres = signal<MatiereDto[]>([]);
  protected readonly salles = signal<SalleDto[]>([]);
  protected readonly edition = signal(false);
  protected readonly brouillon = signal<CoursBrouillon[]>([]);
  protected readonly valableDu = signal('');
  protected readonly ajoutCase = signal<{
    jour: CodeJour;
    creneau: CreneauDto;
  } | null>(null);
  protected readonly aPublier = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly erreurPublication = signal<string | null>(null);
  protected readonly occupe = signal(false);

  private cycleNiveau = new Map<string, string>();
  private codeCycle = new Map<string, string>();

  protected readonly parSeance = computed(
    () => this.semaine()?.modeAppel !== 'DEMI_JOURNEE',
  );
  protected readonly auPlusTot = computed(() =>
    this.semaine()?.jeton ? plusJours(aujourdhui(), 1) : aujourdhui(),
  );
  /** Jours qui ont au moins un créneau de cours. */
  protected readonly jours = computed(() =>
    JOURS_SEMAINE.filter((j) =>
      this.creneaux().some((c) => c.jours?.includes(j.code)),
    ),
  );
  protected readonly matieresDuCycle = computed(() => {
    const code = this.semaine()?.codeCycle;
    return this.matieres().filter(
      (m) => m.actif && (!code || m.cycles?.includes(code)),
    );
  });
  protected readonly sallesActives = computed(() =>
    this.salles().filter((s) => s.actif),
  );

  /** Cours affichés : le brouillon en édition, sinon la version en vigueur. */
  private readonly affiches = computed<CoursBrouillon[]>(() =>
    this.edition()
      ? this.brouillon()
      : (this.semaine()?.enVigueur?.cours ?? []).map(versBrouillon),
  );

  /** Lignes de la grille : les créneaux de cours et, en lecture, les pauses à leur heure. */
  protected readonly lignes = computed(() =>
    this.edition()
      ? this.creneaux()
      : [...this.creneaux(), ...this.pauses()].sort((a, b) =>
          (a.debut ?? '').localeCompare(b.debut ?? ''),
        ),
  );

  /** Couleur de chaque groupe de matières de l'école : par ordre alphabétique, donc stable. */
  private readonly tonsGroupes = computed(() => {
    const noms = [
      ...new Set(this.matieres().map((m) => m.groupe?.trim() ?? '')),
    ]
      .filter(Boolean)
      .sort((a, b) => a.localeCompare(b, 'fr'));
    return new Map(noms.map((nom, i) => [nom, TONS[i % TONS.length]]));
  });

  /** Légende : seulement les groupes présents dans la semaine affichée. */
  protected readonly groupesAffiches = computed(() => {
    const presents = new Set(
      this.affiches().map((c) => this.groupeDe(c.matiereId)),
    );
    return [...this.tonsGroupes()]
      .filter(([nom]) => presents.has(nom))
      .map(([nom, ton]) => ({ nom, ton }));
  });

  constructor() {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      const [annees, niveaux, cycles, matieres, salles] = await Promise.all([
        this.serviceAnnees.annees(),
        this.structure.niveaux(),
        this.structure.cycles(),
        this.enseignements.matieres(),
        this.serviceClasses.salles(),
      ]);
      this.matieres.set(matieres);
      this.salles.set(salles);
      cycles.forEach((c) => this.codeCycle.set(c.id ?? '', c.code ?? ''));
      niveaux.forEach((n) => this.cycleNiveau.set(n.id ?? '', n.cycleId ?? ''));
      const annee = annees.find((a) => a.statut === 'EN_COURS');
      if (annee?.id) {
        const classes = await this.serviceClasses.classes(annee.id);
        this.classes.set(classes);
        if (classes[0]?.id) {
          await this.choisirClasse(classes[0].id);
        }
      }
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  protected async choisirClasse(id: string): Promise<void> {
    this.classeId.set(id);
    const classe = this.classes().find((c) => c.id === id);
    const cycleId = this.cycleNiveau.get(classe?.niveauId ?? '');
    try {
      const grille = cycleId ? await this.enseignements.creneaux(cycleId) : [];
      this.creneaux.set(grille.filter((c) => c.type !== 'PAUSE'));
      this.pauses.set(
        grille.filter((c) => c.type === 'PAUSE' && c.actif !== false),
      );
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
    await this.recharger();
  }

  protected async choisirDate(date: string): Promise<void> {
    this.date.set(date || aujourdhui());
    await this.recharger();
  }

  private async recharger(): Promise<void> {
    const id = this.classeId();
    if (!id) {
      return;
    }
    this.erreur.set(null);
    try {
      this.semaine.set(await this.service.semaine(id, this.date()));
    } catch (e) {
      this.semaine.set(null);
      this.erreur.set(messageErreur(e));
    }
  }

  private groupeDe(matiereId: string): string {
    return (
      this.matieres()
        .find((m) => m.id === matiereId)
        ?.groupe?.trim() ?? ''
    );
  }

  protected ton(matiereId: string): string {
    return this.tonsGroupes().get(this.groupeDe(matiereId)) ?? 'groupe-e';
  }

  protected coursDe(jour: string, creneauId: string): CoursBrouillon[] {
    return this.affiches().filter(
      (c) => c.jour === jour && c.creneauId === creneauId,
    );
  }

  /** Le brouillon part de la dernière version publiée (à venir, sinon en vigueur). */
  protected modifier(): void {
    const s = this.semaine();
    const base = s?.aVenir ?? s?.enVigueur;
    this.brouillon.set((base?.cours ?? []).map(versBrouillon));
    this.valableDu.set(this.auPlusTot());
    this.edition.set(true);
  }

  protected ajouter(
    jour: CodeJour,
    creneau: CreneauDto,
    saisi: CoursSaisi,
  ): void {
    const matiere = this.matieres().find((m) => m.id === saisi.matiereId);
    const salle = this.salles().find((s) => s.id === saisi.salleId);
    this.brouillon.update((liste) => [
      ...liste,
      {
        jour,
        creneauId: creneau.id!,
        matiereId: saisi.matiereId,
        groupe: saisi.groupe,
        salleId: saisi.salleId,
        matiere: matiere?.libelle,
        salle: salle?.nom,
      },
    ]);
    this.ajoutCase.set(null);
  }

  protected retirer(cours: CoursBrouillon): void {
    this.brouillon.update((liste) => liste.filter((c) => c !== cours));
  }

  protected libelleCase(jour: CodeJour, c: CreneauDto): string {
    const j = JOURS_SEMAINE.find((x) => x.code === jour);
    return `${j?.long ?? ''} ${heure(c.debut)} – ${heure(c.fin)}`;
  }

  protected async publier(): Promise<void> {
    const s = this.semaine();
    if (!s) {
      return;
    }
    this.erreurPublication.set(null);
    this.occupe.set(true);
    try {
      const cours: CoursPublie[] = this.brouillon().map((c) => ({
        jour: c.jour,
        creneauId: c.creneauId,
        matiereId: c.matiereId,
        salleId: c.salleId,
        groupe: c.groupe,
      }));
      const valableDu = this.valableDu();
      await this.service.publier(s, valableDu, cours);
      this.aPublier.set(false);
      this.edition.set(false);
      this.date.set(valableDu);
      await this.recharger();
    } catch (e) {
      this.erreurPublication.set(messageErreur(e));
    } finally {
      this.occupe.set(false);
    }
  }
}

/** Tons des groupes de matières (jetons --ecole-groupe-*). */
const TONS = ['groupe-a', 'groupe-b', 'groupe-c', 'groupe-d', 'groupe-e'];

function versBrouillon(c: CoursSemaineType): CoursBrouillon {
  return {
    jour: c.jour!,
    creneauId: c.creneauId!,
    matiereId: c.matiereId!,
    salleId: c.salleId,
    groupe: c.groupe,
    matiere: c.matiere,
    salle: c.salle,
    enseignant: c.enseignant,
  };
}
