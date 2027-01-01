import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { RouterLink } from '@angular/router';
import {
  AnneeScolaireDto,
  PeriodeDto,
  TableauDeBordDto,
} from '@ecole/api-client';
import { EnTetePage, EtatVide, FriseAnnee, Squelette } from '@ecole/ui';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import { chargerEcharts } from './echarts';
import {
  COULEURS_CYCLES,
  Graphique,
  graphiqueCourbe,
  graphiqueNiveaux,
  graphiqueStatuts,
  LIBELLES_CYCLES,
} from './graphiques';
import {
  Cycle,
  messageErreur,
  Periode,
  ServiceStatistiques,
} from './service-statistiques';

type Etat = 'chargement' | 'pret' | 'erreur';

const PERIODES: readonly { valeur: Periode; libelle: string }[] = [
  { valeur: 'JOURS_30', libelle: '30 jours' },
  { valeur: 'JOURS_90', libelle: '90 jours' },
  { valeur: 'ANNEE', libelle: 'Année' },
];

const CYCLES: readonly { valeur: Cycle | 'TOUS'; libelle: string }[] = [
  { valeur: 'TOUS', libelle: 'Tous les cycles' },
  { valeur: 'ELEMENTAIRE', libelle: LIBELLES_CYCLES.ELEMENTAIRE },
  { valeur: 'MOYEN', libelle: LIBELLES_CYCLES.MOYEN },
  { valeur: 'SECONDAIRE', libelle: LIBELLES_CYCLES.SECONDAIRE },
];

/**
 * Tableau de bord de la direction (accueil du directeur) : effectifs, état des inscriptions,
 * dossiers et familles connectées, courbe des inscriptions. Que des nombres. Chaque graphique a
 * une alternative accessible (résumé lu à la place du dessin, et « Voir les données » : le même
 * contenu en tableau). ECharts n'est chargé qu'avec cette page.
 */
@Component({
  selector: 'ecole-tableau-de-bord',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FriseAnnee,
    EnTetePage,
    EtatVide,
    MatButtonModule,
    MatButtonToggleModule,
    NgxEchartsDirective,
    RouterLink,
    Squelette,
  ],
  providers: [provideEchartsCore({ echarts: chargerEcharts })],
  template: `
    <ecole-en-tete-page titre="Tableau de bord" [sousTitre]="sousTitre()">
      <button
        actions
        mat-stroked-button
        type="button"
        data-testid="actualiser"
        [disabled]="etat() === 'chargement'"
        (click)="charger()"
      >
        Actualiser
      </button>
    </ecole-en-tete-page>

    @if (frise(); as f) {
      <ecole-frise-annee
        [debut]="f.debut"
        [fin]="f.fin"
        [periodes]="f.periodes"
        [aujourdhui]="f.aujourdhui"
      />
    }

    <div class="filtres" data-testid="filtres">
      <mat-button-toggle-group
        aria-label="Période de la courbe des inscriptions"
        data-testid="filtre-periode"
        hideSingleSelectionIndicator
        [value]="periode()"
        (change)="periode.set($event.value)"
      >
        @for (p of periodes; track p.valeur) {
          <mat-button-toggle
            [value]="p.valeur"
            [attr.data-testid]="'periode-' + p.valeur"
            >{{ p.libelle }}</mat-button-toggle
          >
        }
      </mat-button-toggle-group>
      <mat-button-toggle-group
        aria-label="Cycle"
        data-testid="filtre-cycle"
        hideSingleSelectionIndicator
        [value]="cycle()"
        (change)="cycle.set($event.value)"
      >
        @for (c of cycles; track c.valeur) {
          <mat-button-toggle
            [value]="c.valeur"
            [attr.data-testid]="'cycle-' + c.valeur"
            >{{ c.libelle }}</mat-button-toggle
          >
        }
      </mat-button-toggle-group>
    </div>

    @if (etat() === 'erreur') {
      <section class="carte erreur" role="alert" data-testid="erreur">
        <p>{{ erreur() }}</p>
        <button mat-stroked-button type="button" (click)="charger()">
          Réessayer
        </button>
      </section>
    } @else if (!tableau()) {
      <ecole-squelette variante="cartes" [lignes]="3" />
    } @else if (!tableau()!.anneeId) {
      <ecole-etat-vide
        titre="Aucune année scolaire en cours"
        detail="Les statistiques apparaissent dès qu'une année est ouverte."
      >
        <a mat-flat-button routerLink="/etablissement/annees"
          >Années et périodes</a
        >
      </ecole-etat-vide>
    } @else {
      <section
        class="carte kpis"
        aria-label="Chiffres clés"
        [attr.aria-busy]="etat() === 'chargement'"
      >
        <article class="kpi" data-testid="kpi-inscrits">
          <h2>Inscrits</h2>
          <p class="valeur">
            {{ entier(tableau()!.inscrits ?? 0) }}
          </p>
          <ul class="cycles" aria-label="Inscrits par cycle">
            @for (c of tableau()!.parCycle ?? []; track c.cycle) {
              <li>
                <span
                  class="point-cycle"
                  aria-hidden="true"
                  [style.background]="couleurCycle(c.cycle)"
                ></span>
                {{ nomCycle(c.cycle) ?? c.libelle }}
                <strong>{{ c.nombre ?? 0 }}</strong>
              </li>
            }
          </ul>
        </article>

        <article class="kpi" data-testid="kpi-dossiers">
          <h2>Dossiers complets</h2>
          <p class="valeur">{{ tableau()!.dossiers?.pourcentage ?? 0 }} %</p>
          <progress
            max="100"
            aria-label="Part des dossiers complets"
            [value]="tableau()!.dossiers?.pourcentage ?? 0"
          ></progress>
          <p class="detail texte-secondaire">
            {{ tableau()!.dossiers?.dont ?? 0 }} sur
            {{ tableau()!.dossiers?.total ?? 0 }} élèves (acte de naissance et
            photo déposés)
          </p>
        </article>

        <article class="kpi" data-testid="kpi-familles">
          <h2>Familles connectées</h2>
          <p class="valeur">{{ tableau()!.familles?.pourcentage ?? 0 }} %</p>
          <progress
            max="100"
            aria-label="Part des familles connectées"
            [value]="tableau()!.familles?.pourcentage ?? 0"
          ></progress>
          <p class="detail texte-secondaire">
            {{ tableau()!.familles?.dont ?? 0 }} sur
            {{ tableau()!.familles?.total ?? 0 }} familles ont activé leur
            compte
          </p>
        </article>
      </section>

      @if (vide()) {
        <ecole-etat-vide
          titre="Aucune inscription pour l'instant"
          detail="Les graphiques se remplissent dès les premières inscriptions."
        >
          <a mat-flat-button routerLink="/eleves/nouveau">Inscrire un élève</a>
        </ecole-etat-vide>
      } @else {
        <div class="graphiques">
          @for (g of graphiques(); track g.titre; let i = $index) {
            <section
              class="carte graphique"
              [class.large]="i === 0"
              [attr.aria-labelledby]="'titre-graphique-' + i"
              [attr.data-testid]="'graphique-' + i"
            >
              <header>
                <h2 [id]="'titre-graphique-' + i">{{ g.titre }}</h2>
                <button
                  type="button"
                  class="voir-donnees"
                  [attr.aria-expanded]="donneesOuvertes().has(i)"
                  [attr.aria-controls]="'donnees-graphique-' + i"
                  [attr.data-testid]="'voir-donnees-' + i"
                  (click)="basculerDonnees(i)"
                >
                  {{
                    donneesOuvertes().has(i)
                      ? 'Masquer les données'
                      : 'Voir les données'
                  }}
                </button>
              </header>
              <div
                class="zone"
                role="img"
                echarts
                [options]="g.options"
                [autoResize]="true"
                [attr.aria-label]="g.resume"
              ></div>
              <div [id]="'donnees-graphique-' + i">
                @if (donneesOuvertes().has(i)) {
                  <div class="defilement">
                    <table [attr.data-testid]="'donnees-' + i">
                      <caption class="sr-only">
                        {{
                          g.titre
                        }}
                      </caption>
                      <thead>
                        <tr>
                          <th scope="col">
                            {{
                              i === 2
                                ? 'Semaine'
                                : i === 0
                                  ? 'Niveau'
                                  : 'Statut'
                            }}
                          </th>
                          <th scope="col" class="num">{{ g.colonne }}</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (l of g.lignes; track $index) {
                          <tr>
                            <th scope="row">
                              {{ l.libelle }}
                              @if (l.detail) {
                                <span class="texte-secondaire">
                                  ({{ l.detail }})</span
                                >
                              }
                            </th>
                            <td class="num">{{ l.valeur }}</td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  </div>
                }
              </div>
            </section>
            @if (i === 0) {
              <section
                class="carte a-traiter"
                aria-labelledby="titre-a-traiter"
                data-testid="a-traiter"
              >
                <h2 id="titre-a-traiter">À traiter</h2>
                @for (a of aTraiter(); track a.libelle) {
                  <a routerLink="/eleves">
                    <strong class="nombre" [class]="a.ton">{{
                      entier(a.nombre)
                    }}</strong>
                    <span
                      ><strong>{{ a.libelle }}</strong
                      ><span class="texte-secondaire">{{
                        a.detail
                      }}</span></span
                    >
                  </a>
                } @empty {
                  <p class="texte-secondaire">
                    Rien en attente : dossiers complets, pré-inscriptions
                    validées, familles connectées.
                  </p>
                }
              </section>
            }
          }
        </div>
      }
    }
  `,
  styleUrl: './page-tableau-de-bord.scss',
})
export class PageTableauDeBord {
  private readonly service = inject(ServiceStatistiques);

  protected readonly periodes = PERIODES;
  protected readonly cycles = CYCLES;

  protected readonly periode = signal<Periode>('ANNEE');
  protected readonly cycle = signal<Cycle | 'TOUS'>('TOUS');

  protected readonly tableau = signal<TableauDeBordDto | null>(null);
  protected readonly etat = signal<Etat>('chargement');
  protected readonly erreur = signal('');
  protected readonly donneesOuvertes = signal<ReadonlySet<number>>(new Set());

  /** Réponses plus anciennes que la dernière demande : ignorées. */
  private demande = 0;

  protected readonly vide = computed(() => {
    const t = this.tableau();
    const inscriptions = (t?.parStatut ?? []).reduce(
      (somme, s) => somme + (s.nombre ?? 0),
      0,
    );
    return inscriptions === 0;
  });

  protected readonly sousTitre = computed(() => {
    const t = this.tableau();
    if (!t?.anneeLibelle) {
      return null;
    }
    return `Année ${t.anneeLibelle}`;
  });

  /** Ce qui attend la direction, d'après les mêmes chiffres ; une ligne à zéro n'apparaît pas. */
  protected readonly aTraiter = computed(() => {
    const t = this.tableau();
    const reste = (p?: { total?: number; dont?: number }) =>
      (p?.total ?? 0) - (p?.dont ?? 0);
    return [
      {
        nombre: reste(t?.dossiers),
        libelle: 'Dossiers incomplets',
        detail: 'Il manque au moins une pièce',
        ton: 'bissap',
      },
      {
        nombre:
          t?.parStatut?.find((s) => s.statut === 'PRE_INSCRIT')?.nombre ?? 0,
        libelle: 'Pré-inscriptions',
        detail: 'À valider ou à refuser',
        ton: 'safran',
      },
      {
        nombre: reste(t?.familles),
        libelle: 'Familles sans compte',
        detail: "Code d'activation à remettre",
        ton: 'fleuve',
      },
    ].filter((a) => a.nombre > 0);
  });

  private readonly annee = signal<{
    annee: AnneeScolaireDto;
    periodes: PeriodeDto[];
  } | null>(null);

  /**
   * Frise de l'année. Chaque cycle a ses périodes (trimestres, semestres) : on montre le découpage
   * partagé par le plus de cycles.
   */
  protected readonly frise = computed(() => {
    const a = this.annee();
    if (!a?.annee.dateDebut || !a.annee.dateFin) {
      return null;
    }
    const cycleId = decoupageCourant(a.periodes);
    return {
      debut: a.annee.dateDebut,
      fin: a.annee.dateFin,
      aujourdhui: new Intl.DateTimeFormat('sv-SE', {
        timeZone: 'Africa/Dakar',
      }).format(new Date()),
      periodes: a.periodes
        .filter((p) => p.cycleId === cycleId)
        .sort((x, y) => (x.numero ?? 0) - (y.numero ?? 0))
        .map((p) => ({
          libelle: p.libelle ?? '',
          debut: p.dateDebut ?? '',
          fin: p.dateFin ?? '',
        })),
    };
  });

  protected readonly graphiques = computed<Graphique[]>(() => {
    const t = this.tableau();
    if (!t) {
      return [];
    }
    const police = this.police();
    const reduit = this.mouvementReduit();
    return [
      graphiqueNiveaux(t, police),
      graphiqueStatuts(t, police),
      graphiqueCourbe(t, police),
    ].map((g) => ({
      ...g,
      options: { ...g.options, animation: !reduit },
    }));
  });

  constructor() {
    void this.chargerAnnee();
    effect(() => {
      this.periode();
      this.cycle();
      untracked(() => void this.charger());
    });
  }

  /** La frise est un repère : si elle ne se charge pas, le tableau de bord s'affiche sans elle. */
  private async chargerAnnee(): Promise<void> {
    try {
      this.annee.set(await this.service.anneeEnCours());
    } catch {
      this.annee.set(null);
    }
  }

  protected async charger(): Promise<void> {
    const numero = ++this.demande;
    this.etat.set('chargement');
    try {
      const t = await this.service.direction(
        this.periode(),
        this.cycle() === 'TOUS' ? undefined : (this.cycle() as Cycle),
      );
      if (numero === this.demande) {
        this.tableau.set(t);
        this.etat.set('pret');
      }
    } catch (e) {
      if (numero === this.demande) {
        this.erreur.set(messageErreur(e));
        this.etat.set('erreur');
      }
    }
  }

  protected basculerDonnees(index: number): void {
    this.donneesOuvertes.update((ouvertes) => {
      const suivantes = new Set(ouvertes);
      if (!suivantes.delete(index)) {
        suivantes.add(index);
      }
      return suivantes;
    });
  }

  /** 1 234 (séparateur de milliers français) ; évite d'importer le tuyau de nombre d'Angular. */
  protected entier(valeur: number): string {
    return new Intl.NumberFormat('fr-FR').format(valeur);
  }

  /** Nom de la charte ; le serveur dit encore « Primaire », « Collège », « Lycée ». */
  protected nomCycle(
    cycle: keyof typeof LIBELLES_CYCLES | undefined,
  ): string | undefined {
    return cycle && LIBELLES_CYCLES[cycle];
  }

  protected couleurCycle(
    cycle: keyof typeof COULEURS_CYCLES | undefined,
  ): string {
    return cycle ? COULEURS_CYCLES[cycle] : 'transparent';
  }

  private police(): string {
    return typeof document === 'undefined'
      ? 'sans-serif'
      : getComputedStyle(document.body).fontFamily || 'sans-serif';
  }

  private mouvementReduit(): boolean {
    return (
      typeof matchMedia === 'function' &&
      matchMedia('(prefers-reduced-motion: reduce)').matches
    );
  }
}

/** Cycle dont le découpage (dates) est partagé par le plus de cycles ; à égalité, le dernier. */
function decoupageCourant(periodes: PeriodeDto[]): string | undefined {
  const dates = new Map<string, string>();
  for (const p of periodes) {
    const id = p.cycleId ?? '';
    dates.set(id, `${dates.get(id) ?? ''}|${p.libelle} ${p.dateDebut}`);
  }
  const nombre = (signature: string) =>
    [...dates.values()].filter((d) => d === signature).length;
  return [...dates].reduce<[string, string] | null>(
    (m, d) => (m === null || nombre(d[1]) >= nombre(m[1]) ? d : m),
    null,
  )?.[0];
}
