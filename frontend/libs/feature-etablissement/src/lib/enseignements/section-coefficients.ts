import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { GrilleCoefficientsDto, LigneCoefficient } from '@ecole/api-client';
import { Champ, Pastille } from '@ecole/ui';
import { Droits } from '../commun/droits';
import { messageErreur } from '../commun/erreurs';
import { nomCycle } from '../commun/etiquettes';
import { ServiceEnseignements } from '../services/service-enseignements';

/** Texte saisi par matière ; une saisie en cours survit au changement de niveau. */
type Brouillon = Record<string, string>;

/**
 * Coefficients (moyen, secondaire) ou barèmes (élémentaire) des matières, niveau par niveau et
 * série par série. Une case vide : la matière n'est pas notée à ce niveau. Direction et censeur
 * les saisissent, le reste du personnel les lit.
 */
@Component({
  selector: 'ecole-section-coefficients',
  imports: [
    Champ,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    Pastille,
  ],
  template: `
    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-coefficients">
        {{ message }}
      </p>
    }
    @if (info(); as message) {
      <p class="message ok" role="status" data-testid="info-coefficients">
        {{ message }}
      </p>
    }
    @if (grille(); as g) {
      <div class="filtres-courts">
        <ecole-champ libelle="Niveau">
          <mat-form-field appearance="outline">
            <mat-select
              [value]="cle(g)"
              (selectionChange)="choisir($event.value)"
              data-testid="choix-niveau"
            >
              @for (c of parCycle(); track c.cycle) {
                <mat-optgroup [label]="c.cycle">
                  @for (x of c.grilles; track cle(x)) {
                    <mat-option [value]="cle(x)"
                      >{{ nom(x)
                      }}{{ x.total ? '' : ' (à saisir)' }}</mat-option
                    >
                  }
                </mat-optgroup>
              }
            </mat-select>
          </mat-form-field>
        </ecole-champ>
        @if (droits.peutNoter() && modeles().length > 0) {
          <ecole-champ libelle="Reprendre les valeurs de">
            <mat-form-field appearance="outline">
              <mat-select
                [value]="null"
                placeholder="Choisir"
                (selectionChange)="
                  reprendre($event.value); $event.source.value = null
                "
                data-testid="reprendre-niveau"
              >
                @for (x of modeles(); track cle(x)) {
                  <mat-option [value]="cle(x)">{{ nom(x) }}</mat-option>
                }
              </mat-select>
            </mat-form-field>
          </ecole-champ>
        }
      </div>
      <p class="aide">
        @if (bareme()) {
          Le barème est la note maximale de la matière, par exemple 60. Laissez
          vide une matière qui n'est pas notée.
        } @else {
          Laissez vide une matière qui n'est pas notée en {{ nom(g) }}.
        }
      </p>
      <table class="coefficients" data-testid="table-coefficients">
        <thead>
          <tr>
            <th scope="col">Matière</th>
            <th scope="col" class="valeur">
              {{ bareme() ? 'Barème' : 'Coefficient' }}
            </th>
          </tr>
        </thead>
        <tbody>
          @for (l of g.lignes; track l.matiereId) {
            <tr>
              <td>
                {{ l.libelle }}
                @if (!l.actif) {
                  <ecole-pastille ton="neutre">Inactive</ecole-pastille>
                }
                @if (l.groupe) {
                  <span class="detail">{{ l.groupe }}</span>
                }
              </td>
              <td class="valeur">
                @if (droits.peutNoter()) {
                  <mat-form-field
                    appearance="outline"
                    [class.fausse]="fausse(l)"
                  >
                    <input
                      matInput
                      inputmode="decimal"
                      autocomplete="off"
                      [attr.aria-label]="
                        (bareme() ? 'Barème, ' : 'Coefficient, ') + l.libelle
                      "
                      [attr.aria-invalid]="fausse(l)"
                      [value]="texte(l)"
                      (input)="saisir(l, $any($event.target).value)"
                      [attr.data-testid]="'coef-' + l.code"
                    />
                  </mat-form-field>
                } @else {
                  <span class="chiffres">{{ texte(l) || '–' }}</span>
                }
              </td>
            </tr>
          }
        </tbody>
        <tfoot>
          <tr>
            <th scope="row">Total</th>
            <td class="valeur chiffres" data-testid="total-coefficients">
              {{ total() }}
            </td>
          </tr>
        </tfoot>
      </table>
      @if (droits.peutNoter()) {
        <div class="actions">
          <button
            matButton="filled"
            type="button"
            [disabled]="!modifiee() || invalide() || occupe()"
            (click)="enregistrer()"
            data-testid="enregistrer-coefficients"
          >
            Enregistrer
          </button>
          @if (modifiee()) {
            <button matButton type="button" (click)="annuler()">
              Annuler les changements
            </button>
          }
          @if (invalide()) {
            <span class="aide" role="status"
              >Un nombre plus grand que 0, au plus {{ maximum() }}, avec deux
              décimales au plus.</span
            >
          }
        </div>
      }
    }
  `,
  styleUrls: [
    '../../../../ui/src/lib/styles/ecran.scss',
    './section-coefficients.scss',
  ],
})
export class SectionCoefficients {
  private readonly service = inject(ServiceEnseignements);
  protected readonly droits = inject(Droits);

  protected readonly grilles = signal<GrilleCoefficientsDto[]>([]);
  private readonly choisie = signal<string | null>(null);
  private readonly brouillons = signal<Record<string, Brouillon>>({});
  protected readonly erreur = signal<string | null>(null);
  protected readonly info = signal<string | null>(null);
  protected readonly occupe = signal(false);

  protected readonly cle = (g: GrilleCoefficientsDto) =>
    `${g.niveauId} ${g.serieId ?? ''}`;
  protected readonly nom = (g: GrilleCoefficientsDto) =>
    [g.niveau, g.serie].filter(Boolean).join(' ');

  protected readonly grille = computed(
    () =>
      this.grilles().find((g) => this.cle(g) === this.choisie()) ??
      this.grilles()[0] ??
      null,
  );
  protected readonly bareme = computed(() => this.grille()?.mode === 'BAREME');
  protected readonly maximum = computed(() => (this.bareme() ? 500 : 20));

  protected readonly parCycle = computed(() => {
    const cycles = new Map<string, GrilleCoefficientsDto[]>();
    for (const g of this.grilles()) {
      const cycle = nomCycle({ code: g.codeCycle });
      cycles.set(cycle, [...(cycles.get(cycle) ?? []), g]);
    }
    return [...cycles].map(([cycle, grilles]) => ({ cycle, grilles }));
  });

  /** Grilles déjà saisies, du même mode : de quoi partir d'une série voisine. */
  protected readonly modeles = computed(() => {
    const g = this.grille();
    return this.grilles().filter(
      (x) => g && x !== g && x.mode === g.mode && (x.total ?? 0) > 0,
    );
  });

  private readonly brouillon = computed<Brouillon>(() => {
    const g = this.grille();
    return (g && this.brouillons()[this.cle(g)]) ?? {};
  });
  protected readonly modifiee = computed(() =>
    (this.grille()?.lignes ?? []).some(
      (l) => this.nombre(this.texte(l)) !== (l.valeur ?? null),
    ),
  );
  protected readonly invalide = computed(() =>
    (this.grille()?.lignes ?? []).some((l) => this.fausse(l)),
  );
  /** En centièmes, pour additionner sans erreur d'arrondi. */
  protected readonly total = computed(() => {
    const centiemes = (this.grille()?.lignes ?? []).reduce((somme, l) => {
      const n = this.fausse(l) ? null : this.nombre(this.texte(l));
      return somme + Math.round((n ?? 0) * 100);
    }, 0);
    return ecrire(centiemes / 100);
  });

  constructor() {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      this.grilles.set(await this.service.coefficients());
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  protected choisir(cle: string): void {
    this.choisie.set(cle);
    this.erreur.set(null);
    this.info.set(null);
  }

  protected texte(l: LigneCoefficient): string {
    return this.brouillon()[l.matiereId ?? ''] ?? ecrire(l.valeur);
  }

  protected saisir(l: LigneCoefficient, texte: string): void {
    this.changer({ ...this.brouillon(), [l.matiereId ?? '']: texte });
  }

  protected reprendre(cle: string | null): void {
    const modele = this.grilles().find((g) => this.cle(g) === cle);
    if (!modele) {
      return;
    }
    const valeurs = new Map(
      modele.lignes?.map((l) => [l.matiereId, ecrire(l.valeur)]),
    );
    this.changer(
      Object.fromEntries(
        (this.grille()?.lignes ?? []).map((l) => [
          l.matiereId ?? '',
          valeurs.get(l.matiereId) ?? '',
        ]),
      ),
    );
    this.info.set(
      `Valeurs de ${this.nom(modele)} reprises : vérifiez-les, puis enregistrez.`,
    );
  }

  protected annuler(): void {
    this.changer(null);
    this.erreur.set(null);
  }

  private changer(brouillon: Brouillon | null): void {
    const g = this.grille();
    if (g) {
      this.info.set(null);
      this.brouillons.update((tous) => ({
        ...tous,
        [this.cle(g)]: brouillon ?? {},
      }));
    }
  }

  /** Nombre saisi, virgule ou point ; null si la case est vide, NaN si c'est illisible. */
  private nombre(texte: string): number | null {
    const propre = texte.trim().replace(',', '.');
    if (propre === '') {
      return null;
    }
    return /^\d+(\.\d{1,2})?$/.test(propre) ? Number(propre) : NaN;
  }

  protected fausse(l: LigneCoefficient): boolean {
    const n = this.nombre(this.texte(l));
    return n !== null && !(n > 0 && n <= this.maximum());
  }

  protected async enregistrer(): Promise<void> {
    const g = this.grille();
    if (!g || this.invalide() || this.occupe()) {
      return;
    }
    this.erreur.set(null);
    this.info.set(null);
    this.occupe.set(true);
    try {
      const valeurs = (g.lignes ?? []).flatMap((l) => {
        const valeur = this.nombre(this.texte(l));
        return valeur === null || !l.matiereId
          ? []
          : [{ matiereId: l.matiereId, valeur }];
      });
      const enregistree = await this.service.definirCoefficients(g, valeurs);
      this.choisie.set(this.cle(g));
      this.grilles.update((toutes) =>
        toutes.map((x) => (this.cle(x) === this.cle(g) ? enregistree : x)),
      );
      this.changer(null);
      this.info.set(
        `${this.bareme() ? 'Barèmes' : 'Coefficients'} de ${this.nom(g)} enregistrés.`,
      );
    } catch (e) {
      this.erreur.set(messageErreur(e));
    } finally {
      this.occupe.set(false);
    }
  }
}

/** 2.5 → « 2,5 ». */
function ecrire(n: number | undefined): string {
  return n === undefined || n === null ? '' : String(n).replace('.', ',');
}
