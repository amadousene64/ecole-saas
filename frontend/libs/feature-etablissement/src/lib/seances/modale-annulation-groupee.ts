import {
  Component,
  computed,
  inject,
  input,
  OnInit,
  output,
} from '@angular/core';
import {
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  AnnulationGroupeeRequete,
  ClasseDto,
  MembreDto,
} from '@ecole/api-client';
import { Champ, Modale } from '@ecole/ui';
import { libelleCycle, nomMembre } from '../services/service-affectations';

let suivant = 0;

type Portee = 'ECOLE' | 'CYCLE' | 'ENSEIGNANT' | 'CLASSE';

/**
 * Annulation des séances prévues d'une journée (grève, sortie) : toute l'école, un cycle, un
 * enseignant ou une classe, avec un motif. Journalisée côté serveur.
 */
@Component({
  selector: 'ecole-modale-annulation-groupee',
  imports: [
    Champ,
    Modale,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  template: `
    <ecole-modale
      titre="Annuler des séances"
      sousTitre="Les séances prévues de la journée choisie ; aucun appel ne sera attendu"
      testId="modale-annulation-groupee"
      [ouverte]="true"
      [modifiee]="formulaire.dirty"
      (fermee)="fermee.emit()"
    >
      @if (erreur(); as message) {
        <p
          class="message erreur"
          role="alert"
          data-testid="erreur-annulation-groupee"
        >
          {{ message }}
        </p>
      }
      <form
        [id]="idFormulaire"
        [formGroup]="formulaire"
        (ngSubmit)="valider()"
        class="formulaire"
      >
        <ecole-champ libelle="Journée" class="champ-court">
          <mat-form-field appearance="outline">
            <input
              matInput
              type="date"
              formControlName="date"
              data-testid="champ-groupee-date"
            />
          </mat-form-field>
        </ecole-champ>
        <ecole-champ libelle="Séances de">
          <mat-form-field appearance="outline">
            <mat-select
              formControlName="portee"
              data-testid="champ-groupee-portee"
            >
              <mat-option value="ECOLE">Toute l'école</mat-option>
              <mat-option value="CYCLE">Un cycle</mat-option>
              <mat-option value="ENSEIGNANT">Un enseignant</mat-option>
              <mat-option value="CLASSE">Une classe</mat-option>
            </mat-select>
          </mat-form-field>
        </ecole-champ>
        @switch (portee()) {
          @case ('CYCLE') {
            <ecole-champ libelle="Cycle">
              <mat-form-field appearance="outline">
                <mat-select
                  formControlName="cible"
                  required
                  data-testid="champ-groupee-cible"
                >
                  @for (c of cycles; track c) {
                    <mat-option [value]="c">{{ libelleCycle(c) }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
            </ecole-champ>
          }
          @case ('ENSEIGNANT') {
            <ecole-champ libelle="Enseignant">
              <mat-form-field appearance="outline">
                <mat-select
                  formControlName="cible"
                  required
                  data-testid="champ-groupee-cible"
                >
                  @for (m of enseignants(); track m.utilisateurId) {
                    <mat-option [value]="m.utilisateurId">{{
                      nom(m)
                    }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
            </ecole-champ>
          }
          @case ('CLASSE') {
            <ecole-champ libelle="Classe">
              <mat-form-field appearance="outline">
                <mat-select
                  formControlName="cible"
                  required
                  data-testid="champ-groupee-cible"
                >
                  @for (c of classes(); track c.id) {
                    <mat-option [value]="c.id">{{ c.nom }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
            </ecole-champ>
          }
        }
        <ecole-champ libelle="Motif" class="champ-plein">
          <mat-form-field appearance="outline">
            <input
              matInput
              formControlName="motif"
              maxlength="200"
              data-testid="champ-groupee-motif"
            />
            <mat-hint>N'indiquez pas de raison médicale.</mat-hint>
            @if (
              formulaire.controls.motif.invalid &&
              formulaire.controls.motif.touched
            ) {
              <mat-error>Le motif est obligatoire.</mat-error>
            }
          </mat-form-field>
        </ecole-champ>
      </form>
      <div pied>
        <button matButton="outlined" type="button" (click)="fermee.emit()">
          Retour
        </button>
        <button
          matButton="filled"
          type="submit"
          [attr.form]="idFormulaire"
          [disabled]="occupe()"
          data-testid="valider-annulation-groupee"
        >
          Annuler les séances
        </button>
      </div>
    </ecole-modale>
  `,
  styleUrl: '../../../../ui/src/lib/styles/ecran.scss',
})
export class ModaleAnnulationGroupee implements OnInit {
  readonly date = input.required<string>();
  readonly classes = input.required<ClasseDto[]>();
  readonly enseignants = input.required<MembreDto[]>();
  readonly occupe = input(false);
  readonly erreur = input<string | null>(null);
  readonly valide = output<AnnulationGroupeeRequete>();
  readonly fermee = output<void>();

  protected readonly idFormulaire = `form-annulation-groupee-${++suivant}`;
  protected readonly cycles = ['ELEMENTAIRE', 'MOYEN', 'SECONDAIRE'];
  protected readonly libelleCycle = libelleCycle;
  protected readonly nom = (m: MembreDto) => nomMembre(m);

  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    date: ['', Validators.required],
    portee: ['ECOLE' as Portee, Validators.required],
    cible: [''],
    motif: ['', [Validators.required, Validators.maxLength(200)]],
  });
  private readonly valeurPortee = toSignal(
    this.formulaire.controls.portee.valueChanges,
  );
  protected readonly portee = computed(
    () => this.valeurPortee() ?? this.formulaire.controls.portee.value,
  );

  ngOnInit(): void {
    this.formulaire.controls.date.setValue(this.date());
  }

  protected valider(): void {
    const v = this.formulaire.getRawValue();
    if (this.formulaire.invalid || (v.portee !== 'ECOLE' && !v.cible)) {
      this.formulaire.markAllAsTouched();
      return;
    }
    this.valide.emit({
      date: v.date,
      portee: v.portee,
      motif: v.motif.trim(),
      cycle:
        v.portee === 'CYCLE'
          ? (v.cible as 'ELEMENTAIRE' | 'MOYEN' | 'SECONDAIRE')
          : undefined,
      enseignantId: v.portee === 'ENSEIGNANT' ? v.cible : undefined,
      classeId: v.portee === 'CLASSE' ? v.cible : undefined,
    });
  }
}
