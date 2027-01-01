import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  AnnulationGroupeeRequete,
  ClasseDto,
  JourNonTravailleDto,
  MembreDto,
  SeanceDto,
} from '@ecole/api-client';
import {
  Avatar,
  Champ,
  CHAMPS_FORMULAIRE,
  Classe,
  Confirmation,
  EnTetePage,
  MenuActions,
  Pastille,
} from '@ecole/ui';
import { messageErreur } from '../commun/erreurs';
import { heure } from '../enseignements/modale-creneau';
import {
  libelleCycle,
  ServiceAffectations,
} from '../services/service-affectations';
import { ServiceAnnees } from '../services/service-annees';
import { ServiceClasses } from '../services/service-classes';
import {
  aujourdhui,
  libelleCause,
  libelleSeance,
  ServiceEmploiDuTemps,
} from '../services/service-emploi-du-temps';
import { ModaleAnnulationGroupee } from './modale-annulation-groupee';
import { ModaleRemplacant } from './modale-remplacant';

type Annulation = { seance: SeanceDto; cause: 'ABSENCE_ENSEIGNANT' | 'AUTRE' };

/**
 * Séances d'une journée (direction, censeur) : annuler (absence de l'enseignant ou autre motif),
 * rétablir avant le début, désigner un remplaçant, annuler en masse (grève, sortie) ou déclarer la
 * journée non travaillée (fête décrétée). Les séances naissent de la semaine type, ou de la grille
 * pour les classes à appel par demi-journée.
 */
@Component({
  selector: 'ecole-page-seances',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    Avatar,
    Classe,
    MenuActions,
    Champ,
    Confirmation,
    DatePipe,
    EnTetePage,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    ModaleAnnulationGroupee,
    ModaleRemplacant,
    Pastille,
  ],
  template: `
    <ecole-en-tete-page
      titre="Séances"
      sousTitre="Les séances d'une journée, leurs annulations et leurs remplaçants"
    >
      <button
        actions
        matButton="outlined"
        type="button"
        (click)="groupee.set(true)"
        data-testid="annuler-des-seances"
      >
        Annuler des séances
      </button>
      <button
        actions
        matButton="outlined"
        type="button"
        (click)="jourChome.set(true)"
        data-testid="jour-non-travaille"
      >
        Jour non travaillé
      </button>
    </ecole-en-tete-page>

    <div class="filtres-courts" role="search" aria-label="Filtres des séances">
      <ecole-champ libelle="Journée">
        <mat-form-field appearance="outline">
          <input
            matInput
            type="date"
            [value]="date()"
            (change)="choisirDate($any($event.target).value)"
            data-testid="filtre-date-seances"
          />
        </mat-form-field>
      </ecole-champ>
      <ecole-champ libelle="Cycle">
        <mat-form-field appearance="outline">
          <mat-select
            [value]="cycle()"
            (selectionChange)="choisirCycle($event.value)"
            data-testid="filtre-cycle-seances"
          >
            <mat-option value="">Tous les cycles</mat-option>
            @for (c of cycles; track c) {
              <mat-option [value]="c">{{ libelleCycle(c) }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      </ecole-champ>
      @if (seances().length > 0) {
        <p class="bilan" data-testid="bilan-seances">
          <span
            ><strong>{{ seances().length }}</strong> séance{{
              seances().length > 1 ? 's' : ''
            }}</span
          >
          @if (annulees(); as n) {
            <span class="annulees"
              ><strong>{{ n }}</strong> annulée{{ n > 1 ? 's' : '' }}</span
            >
          }
          @if (remplacees(); as n) {
            <span class="remplacees"
              ><strong>{{ n }}</strong> remplacement{{ n > 1 ? 's' : '' }}</span
            >
          }
        </p>
      }
    </div>

    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-seances">
        {{ message }}
      </p>
    }
    @if (info(); as message) {
      <p class="message ok" role="status" data-testid="info-seances">
        {{ message }}
      </p>
    }
    @if (jourDeclare(); as j) {
      <p class="message avertissement" data-testid="jour-declare">
        Journée déclarée non travaillée : {{ j.motif }}.
      </p>
    }

    <table class="cartes seances" data-testid="table-seances">
      <thead class="sr-only">
        <tr>
          <th scope="col">Classe</th>
          <th scope="col">Séance</th>
          <th scope="col">Enseignant</th>
          <th scope="col">État</th>
          <th scope="col">Actions</th>
        </tr>
      </thead>
      @for (g of parHeure(); track g.heure) {
        <tbody>
          <tr class="heure">
            <th colspan="5" scope="rowgroup">{{ g.heure }}</th>
          </tr>
          @for (s of g.seances; track s.id) {
            <tr
              [attr.data-testid]="'seance-' + s.classe + '-' + heure(s.debut)"
            >
              <td data-label="Classe">
                <ecole-classe [nom]="s.classe ?? ''" [cycle]="s.codeCycle" />
              </td>
              <td data-label="Séance">
                <span>
                  <strong>{{ libelle(s) }}</strong>
                  @if (s.salle) {
                    <span class="detail">{{ s.salle }}</span>
                  }
                </span>
              </td>
              <td data-label="Enseignant">
                @if (s.enseignant; as nom) {
                  <span class="personne">
                    <ecole-avatar [nom]="nom" />
                    <span>
                      {{ nom }}
                      @if (s.remplacantId) {
                        <span class="detail"
                          ><ecole-pastille ton="fleuve" icone="echange"
                            >Remplaçant</ecole-pastille
                          ></span
                        >
                      }
                    </span>
                  </span>
                } @else {
                  —
                }
              </td>
              <td data-label="État">
                @if (s.statut === 'ANNULEE') {
                  <span>
                    <ecole-pastille ton="bissap">Annulée</ecole-pastille>
                    <span class="detail">{{ raison(s) }}</span>
                  </span>
                } @else {
                  <ecole-pastille ton="primaire">Prévue</ecole-pastille>
                }
              </td>
              <td data-label="Actions">
                @if (s.statut === 'ANNULEE') {
                  @if (s.cause !== 'JOUR_NON_TRAVAILLE') {
                    <button matButton type="button" (click)="retablir(s)">
                      Rétablir<span class="sr-only"> la séance</span>
                    </button>
                  }
                } @else {
                  @if (s.remplacantId) {
                    <button
                      matButton
                      type="button"
                      (click)="retirerRemplacant(s)"
                    >
                      Retirer le remplaçant
                    </button>
                  } @else {
                    <button
                      matButton
                      type="button"
                      (click)="
                        annulation.set({
                          seance: s,
                          cause: 'ABSENCE_ENSEIGNANT',
                        })
                      "
                      [attr.data-testid]="
                        'absence-' + s.classe + '-' + heure(s.debut)
                      "
                    >
                      Enseignant absent
                    </button>
                  }
                  <ecole-menu-actions
                    [libelle]="'Autres actions : ' + resume(s)"
                  >
                    @if (!s.remplacantId) {
                      <button
                        matButton
                        type="button"
                        (click)="remplacement.set(s)"
                        [attr.data-testid]="
                          'remplacant-' + s.classe + '-' + heure(s.debut)
                        "
                      >
                        Désigner un remplaçant
                      </button>
                    }
                    <button
                      matButton
                      type="button"
                      (click)="annulation.set({ seance: s, cause: 'AUTRE' })"
                    >
                      Annuler<span class="sr-only"> la séance</span>
                    </button>
                  </ecole-menu-actions>
                }
              </td>
            </tr>
          }
        </tbody>
      } @empty {
        <tbody>
          <tr>
            <td colspan="5" class="aide">
              Aucune séance ce jour-là (jour férié, sans cours, ou emploi du
              temps à saisir).
            </td>
          </tr>
        </tbody>
      }
    </table>

    @if (annulation(); as a) {
      <ecole-confirmation
        [titre]="
          a.cause === 'ABSENCE_ENSEIGNANT'
            ? 'Enseignant absent'
            : 'Annuler la séance'
        "
        [consequence]="
          resume(a.seance) +
          ' : la séance est annulée, aucun appel ni aucune absence ne sont attendus.'
        "
        action="Annuler la séance"
        motif="obligatoire"
        aideMotif="N'indiquez pas de raison médicale."
        [motifInitial]="
          a.cause === 'ABSENCE_ENSEIGNANT' ? 'Absence de l’enseignant' : ''
        "
        testId="confirmer-annulation-seance"
        [ouverte]="true"
        [occupe]="occupe()"
        [erreur]="erreurAction()"
        (confirmee)="annuler(a, $event)"
        (annulee)="annulation.set(null)"
      />
    }
    @if (remplacement(); as s) {
      <ecole-modale-remplacant
        [seance]="resume(s)"
        [enseignants]="enseignants()"
        [occupe]="occupe()"
        [erreur]="erreurAction()"
        (valide)="designer(s, $event)"
        (fermee)="remplacement.set(null)"
      />
    }
    @if (groupee()) {
      <ecole-modale-annulation-groupee
        [date]="date()"
        [classes]="classes()"
        [enseignants]="enseignants()"
        [occupe]="occupe()"
        [erreur]="erreurAction()"
        (valide)="annulerEnMasse($event)"
        (fermee)="groupee.set(false)"
      />
    }
    @if (jourChome()) {
      <ecole-confirmation
        titre="Déclarer la journée non travaillée"
        [consequence]="
          'Toutes les séances du ' +
          (date() | date: 'dd/MM/yyyy') +
          ' sont annulées, même si l’appel a commencé : les absences saisies ne comptent pas et aucune notification d’absence ne part.'
        "
        action="Déclarer non travaillée"
        motif="obligatoire"
        libelleMotif="Motif (fête décrétée…)"
        aideMotif="N'indiquez pas de raison médicale."
        testId="confirmer-jour-non-travaille"
        [ouverte]="true"
        [occupe]="occupe()"
        [erreur]="erreurAction()"
        (confirmee)="declarer($event)"
        (annulee)="jourChome.set(false)"
      />
    }
  `,
  styleUrls: [
    '../../../../ui/src/lib/styles/ecran.scss',
    './page-seances.scss',
  ],
})
export class PageSeances {
  private readonly service = inject(ServiceEmploiDuTemps);
  private readonly affectations = inject(ServiceAffectations);
  private readonly serviceAnnees = inject(ServiceAnnees);
  private readonly serviceClasses = inject(ServiceClasses);
  protected readonly heure = heure;
  protected readonly libelle = libelleSeance;
  protected readonly libelleCycle = libelleCycle;
  protected readonly cycles = ['ELEMENTAIRE', 'MOYEN', 'SECONDAIRE'];

  protected readonly date = signal(aujourdhui());
  protected readonly cycle = signal('');
  protected readonly seances = signal<SeanceDto[]>([]);
  protected readonly classes = signal<ClasseDto[]>([]);
  protected readonly enseignants = signal<MembreDto[]>([]);
  protected readonly jours = signal<JourNonTravailleDto[]>([]);
  protected readonly annulation = signal<Annulation | null>(null);
  protected readonly remplacement = signal<SeanceDto | null>(null);
  protected readonly groupee = signal(false);
  protected readonly jourChome = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly erreurAction = signal<string | null>(null);
  protected readonly info = signal<string | null>(null);
  protected readonly occupe = signal(false);

  protected readonly jourDeclare = computed(
    () => this.jours().find((j) => j.date === this.date()) ?? null,
  );

  /** Séances de la journée regroupées par horaire, dans l'ordre. */
  protected readonly parHeure = computed(() => {
    const groupes = new Map<string, SeanceDto[]>();
    for (const s of this.seances()) {
      const cle = `De ${heure(s.debut)} à ${heure(s.fin)}`;
      groupes.set(cle, [...(groupes.get(cle) ?? []), s]);
    }
    return [...groupes]
      .map(([h, seances]) => ({ heure: h, seances }))
      .sort((a, b) => a.heure.localeCompare(b.heure));
  });
  protected readonly annulees = computed(
    () => this.seances().filter((s) => s.statut === 'ANNULEE').length,
  );
  protected readonly remplacees = computed(
    () =>
      this.seances().filter((s) => s.statut !== 'ANNULEE' && s.remplacantId)
        .length,
  );

  constructor() {
    void this.chargerReferentiel();
    void this.charger();
  }

  private async chargerReferentiel(): Promise<void> {
    try {
      const [annees, membres, jours] = await Promise.all([
        this.serviceAnnees.annees(),
        this.affectations.affectables(),
        this.service.joursNonTravailles(),
      ]);
      this.enseignants.set(
        membres.filter((m) => m.roles?.includes('ENSEIGNANT')),
      );
      this.jours.set(jours);
      const annee = annees.find((a) => a.statut === 'EN_COURS');
      if (annee?.id) {
        this.classes.set(await this.serviceClasses.classes(annee.id));
      }
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  private async charger(): Promise<void> {
    this.erreur.set(null);
    try {
      this.seances.set(
        await this.service.seances(this.date(), this.cycle() || undefined),
      );
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  protected async choisirDate(date: string): Promise<void> {
    this.date.set(date || aujourdhui());
    this.info.set(null);
    await this.charger();
  }

  protected async choisirCycle(cycle: string): Promise<void> {
    this.cycle.set(cycle);
    await this.charger();
  }

  /** Cause et motif d'une annulation, sans répéter le motif quand il dit la même chose. */
  protected raison(s: SeanceDto): string {
    const cause = libelleCause(s.cause);
    const simple = (t: string) => t.toLowerCase().replace(/[’']/g, "'").trim();
    return !s.motif || simple(s.motif) === simple(cause)
      ? cause
      : `${cause} : ${s.motif}`;
  }

  protected resume(s: SeanceDto): string {
    return `${s.classe} · ${libelleSeance(s)} · ${heure(s.debut)}`;
  }

  /** Exécute une action, affiche son erreur dans la modale ouverte, puis recharge la journée. */
  private async agir(
    action: () => Promise<unknown>,
    fermer: () => void,
  ): Promise<void> {
    this.erreurAction.set(null);
    this.occupe.set(true);
    try {
      await action();
      fermer();
      await this.charger();
    } catch (e) {
      this.erreurAction.set(messageErreur(e));
    } finally {
      this.occupe.set(false);
    }
  }

  protected annuler(a: Annulation, motif: string | undefined): Promise<void> {
    return this.agir(
      () => this.service.annuler(a.seance, a.cause, motif ?? ''),
      () => this.annulation.set(null),
    );
  }

  protected async retablir(s: SeanceDto): Promise<void> {
    this.erreur.set(null);
    try {
      await this.service.retablir(s);
      await this.charger();
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  protected designer(s: SeanceDto, remplacantId: string): Promise<void> {
    return this.agir(
      () => this.service.designerRemplacant(s, remplacantId),
      () => this.remplacement.set(null),
    );
  }

  protected async retirerRemplacant(s: SeanceDto): Promise<void> {
    this.erreur.set(null);
    try {
      await this.service.retirerRemplacant(s);
      await this.charger();
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  protected annulerEnMasse(corps: AnnulationGroupeeRequete): Promise<void> {
    return this.agir(
      async () => {
        const n = await this.service.annulerEnMasse(corps);
        this.info.set(n === 1 ? '1 séance annulée.' : `${n} séances annulées.`);
        if (corps.date !== this.date()) {
          this.date.set(corps.date ?? this.date());
        }
      },
      () => this.groupee.set(false),
    );
  }

  protected declarer(motif: string | undefined): Promise<void> {
    return this.agir(
      async () => {
        const n = await this.service.declarerJourNonTravaille(
          this.date(),
          motif ?? '',
        );
        this.info.set(
          `Journée déclarée non travaillée : ${n} séance(s) annulée(s).`,
        );
        this.jours.set(await this.service.joursNonTravailles());
      },
      () => this.jourChome.set(false),
    );
  }
}
