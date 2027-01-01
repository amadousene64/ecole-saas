import { Component, input, output, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MembreDto } from '@ecole/api-client';
import { Champ, Modale } from '@ecole/ui';
import { nomMembre } from '../services/service-affectations';

/**
 * Choix du remplaçant d'une séance : un enseignant de l'école. Le serveur refuse celui qui a déjà
 * un cours au même moment ; le remplaçant fait l'appel de cette séance seulement.
 */
@Component({
  selector: 'ecole-modale-remplacant',
  imports: [
    Champ,
    Modale,
    MatButtonModule,
    MatFormFieldModule,
    MatSelectModule,
  ],
  template: `
    <ecole-modale
      titre="Désigner un remplaçant"
      [sousTitre]="seance()"
      testId="modale-remplacant"
      [ouverte]="true"
      [modifiee]="!!choisi()"
      (fermee)="fermee.emit()"
    >
      @if (erreur(); as message) {
        <p class="message erreur" role="alert" data-testid="erreur-remplacant">
          {{ message }}
        </p>
      }
      <div class="formulaire">
        <ecole-champ libelle="Enseignant remplaçant">
          <mat-form-field appearance="outline">
            <mat-select
              [value]="choisi()"
              (selectionChange)="choisi.set($event.value)"
              data-testid="champ-remplacant"
            >
              @for (m of enseignants(); track m.utilisateurId) {
                <mat-option [value]="m.utilisateurId">{{ nom(m) }}</mat-option>
              }
            </mat-select>
            <mat-hint>Il fera l'appel de cette séance seulement.</mat-hint>
          </mat-form-field>
        </ecole-champ>
      </div>
      <div pied>
        <button matButton="outlined" type="button" (click)="fermee.emit()">
          Annuler
        </button>
        <button
          matButton="filled"
          type="button"
          [disabled]="!choisi() || occupe()"
          (click)="choisi() && valide.emit(choisi()!)"
          data-testid="valider-remplacant"
        >
          Désigner
        </button>
      </div>
    </ecole-modale>
  `,
  styleUrl: '../../../../ui/src/lib/styles/ecran.scss',
})
export class ModaleRemplacant {
  /** « 6E A · Mathématiques · 08:00 ». */
  readonly seance = input.required<string>();
  readonly enseignants = input.required<MembreDto[]>();
  readonly occupe = input(false);
  readonly erreur = input<string | null>(null);
  readonly valide = output<string>();
  readonly fermee = output<void>();

  protected readonly choisi = signal<string | null>(null);
  protected readonly nom = (m: MembreDto) => nomMembre(m);
}
