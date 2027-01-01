import { Component, inject, input, output } from '@angular/core';
import {
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatiereDto, SalleDto } from '@ecole/api-client';
import { Champ, Modale } from '@ecole/ui';

let suivant = 0;

/** Cours ajouté au brouillon d'une semaine type : matière, groupe et salle facultatifs. */
export interface CoursSaisi {
  matiereId: string;
  groupe?: string;
  salleId?: string;
}

/**
 * Ajout d'un cours dans une case (jour × créneau) de la semaine type. Le serveur contrôle à la
 * publication les conflits de classe (groupes), de salle et d'enseignant.
 */
@Component({
  selector: 'ecole-modale-cours',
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
      titre="Ajouter un cours"
      [sousTitre]="case()"
      testId="modale-cours"
      [ouverte]="true"
      [modifiee]="formulaire.dirty"
      (fermee)="fermee.emit()"
    >
      <form
        [id]="idFormulaire"
        [formGroup]="formulaire"
        (ngSubmit)="ajouter()"
        class="formulaire"
      >
        <ecole-champ libelle="Matière">
          <mat-form-field appearance="outline">
            <mat-select
              formControlName="matiereId"
              data-testid="champ-cours-matiere"
            >
              @for (m of matieres(); track m.id) {
                <mat-option [value]="m.id">{{ m.libelle }}</mat-option>
              }
            </mat-select>
            @if (
              formulaire.controls.matiereId.invalid &&
              formulaire.controls.matiereId.touched
            ) {
              <mat-error>Choisissez la matière.</mat-error>
            }
          </mat-form-field>
        </ecole-champ>
        <ecole-champ libelle="Groupe" mention="facultatif">
          <mat-form-field appearance="outline">
            <input
              matInput
              formControlName="groupe"
              maxlength="30"
              data-testid="champ-cours-groupe"
            />
            <mat-hint
              >Demi-groupe (Espagnol, TP 1…) ; vide : toute la classe.</mat-hint
            >
          </mat-form-field>
        </ecole-champ>
        <ecole-champ libelle="Salle" mention="facultatif">
          <mat-form-field appearance="outline">
            <mat-select
              formControlName="salleId"
              data-testid="champ-cours-salle"
            >
              <mat-option value="">Salle de la classe</mat-option>
              @for (s of salles(); track s.id) {
                <mat-option [value]="s.id">{{ s.nom }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </ecole-champ>
      </form>
      <div pied>
        <button matButton="outlined" type="button" (click)="fermee.emit()">
          Annuler
        </button>
        <button
          matButton="filled"
          type="submit"
          [attr.form]="idFormulaire"
          data-testid="ajouter-cours"
        >
          Ajouter
        </button>
      </div>
    </ecole-modale>
  `,
  styleUrl: '../../../../ui/src/lib/styles/ecran.scss',
})
export class ModaleCours {
  /** « Mercredi 08:00 – 10:00 ». */
  readonly case = input.required<string>();
  readonly matieres = input.required<MatiereDto[]>();
  readonly salles = input.required<SalleDto[]>();
  readonly ajoute = output<CoursSaisi>();
  readonly fermee = output<void>();

  protected readonly idFormulaire = `form-cours-${++suivant}`;
  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    matiereId: ['', Validators.required],
    groupe: ['', Validators.maxLength(30)],
    salleId: [''],
  });

  protected ajouter(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const v = this.formulaire.getRawValue();
    this.ajoute.emit({
      matiereId: v.matiereId,
      groupe: v.groupe.trim() || undefined,
      salleId: v.salleId || undefined,
    });
  }
}
