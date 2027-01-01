import {
  Component,
  inject,
  input,
  OnInit,
  output,
  signal,
} from '@angular/core';
import {
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { CycleDto } from '@ecole/api-client';
import { Champ, Modale } from '@ecole/ui';
import { nomCycle } from '../commun/etiquettes';
import { messageErreur } from '../commun/erreurs';
import { ServiceEmploiDuTemps } from '../services/service-emploi-du-temps';
import { heure } from './modale-creneau';

let suivant = 0;

/**
 * Mode d'appel d'un cycle (directeur) : par demi-journée (maître titulaire, matin et après-midi)
 * ou par séance de l'emploi du temps, et heure qui sépare le matin de l'après-midi. Vaut pour les
 * séances pas encore générées.
 */
@Component({
  selector: 'ecole-modale-appel',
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
      titre="Modifier l'appel"
      [sousTitre]="nomCycle(cycle())"
      testId="modale-appel"
      [ouverte]="true"
      [modifiee]="formulaire.dirty"
      (fermee)="fermee.emit()"
    >
      @if (erreur(); as message) {
        <p class="message erreur" role="alert" data-testid="erreur-appel">
          {{ message }}
        </p>
      }
      <form
        [id]="idFormulaire"
        [formGroup]="formulaire"
        (ngSubmit)="enregistrer()"
        class="formulaire"
      >
        <ecole-champ libelle="Appel">
          <mat-form-field appearance="outline">
            <mat-select
              formControlName="modeAppel"
              data-testid="champ-mode-appel"
            >
              <mat-option value="DEMI_JOURNEE">Par demi-journée</mat-option>
              <mat-option value="SEANCE">Par séance</mat-option>
            </mat-select>
          </mat-form-field>
        </ecole-champ>
        <ecole-champ libelle="Le matin se termine à" class="champ-court">
          <mat-form-field appearance="outline">
            <input
              matInput
              type="time"
              step="900"
              min="10:00"
              max="16:00"
              formControlName="separation"
              data-testid="champ-separation"
            />
            <mat-hint>Entre 10 h et 16 h, au quart d'heure.</mat-hint>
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
          [disabled]="occupe()"
          data-testid="enregistrer-appel"
        >
          Enregistrer
        </button>
      </div>
    </ecole-modale>
  `,
  styleUrl: '../../../../ui/src/lib/styles/ecran.scss',
})
export class ModaleAppel implements OnInit {
  private readonly service = inject(ServiceEmploiDuTemps);

  protected readonly nomCycle = nomCycle;
  readonly cycle = input.required<CycleDto>();
  readonly enregistre = output<CycleDto>();
  readonly fermee = output<void>();

  protected readonly idFormulaire = `form-appel-${++suivant}`;
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);
  protected readonly formulaire = inject(NonNullableFormBuilder).group({
    modeAppel: ['SEANCE' as 'DEMI_JOURNEE' | 'SEANCE', Validators.required],
    separation: ['13:00', Validators.required],
  });

  ngOnInit(): void {
    const c = this.cycle();
    this.formulaire.reset({
      modeAppel: c.modeAppel ?? 'SEANCE',
      separation: heure(c.separationDemiJournee) || '13:00',
    });
  }

  protected async enregistrer(): Promise<void> {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const v = this.formulaire.getRawValue();
    this.erreur.set(null);
    this.occupe.set(true);
    try {
      this.enregistre.emit(
        await this.service.reglerAppel(this.cycle(), v.modeAppel, v.separation),
      );
    } catch (e) {
      this.erreur.set(messageErreur(e));
    } finally {
      this.occupe.set(false);
    }
  }
}
