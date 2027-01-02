import { Component, inject } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { ActivatedRoute } from '@angular/router';
import { CHAMPS_FORMULAIRE, EnTetePage } from '@ecole/ui';
import { SectionCoefficients } from './section-coefficients';
import { SectionGrille } from './section-grille';
import { SectionMatieres } from './section-matieres';

/**
 * Matières et horaires : matières de l'école et grille horaire de chaque cycle, socle de
 * l'emploi du temps et de l'appel, et coefficients, socle des moyennes. Direction, censeur et secrétariat les modifient ; le reste du
 * personnel les lit (le serveur contrôle chaque appel).
 */
@Component({
  selector: 'ecole-page-enseignements',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    EnTetePage,
    MatTabsModule,
    SectionCoefficients,
    SectionGrille,
    SectionMatieres,
  ],
  template: `
    <ecole-en-tete-page
      titre="Matières et horaires"
      sousTitre="Matières enseignées, grille horaire de chaque cycle et coefficients"
    />
    <mat-tab-group
      mat-stretch-tabs="false"
      mat-align-tabs="start"
      animationDuration="0ms"
      [selectedIndex]="ongletInitial"
    >
      <mat-tab label="Matières">
        <ng-template matTabContent><ecole-section-matieres /></ng-template>
      </mat-tab>
      <mat-tab label="Grille horaire">
        <ng-template matTabContent><ecole-section-grille /></ng-template>
      </mat-tab>
      <mat-tab label="Coefficients">
        <ng-template matTabContent><ecole-section-coefficients /></ng-template>
      </mat-tab>
    </mat-tab-group>
  `,
  styleUrl: '../../../../ui/src/lib/styles/ecran.scss',
})
export class PageEnseignements {
  /** `#grille` : lien de l'emploi du temps quand la grille horaire est vide. */
  protected readonly ongletInitial =
    inject(ActivatedRoute).snapshot.fragment === 'grille' ? 1 : 0;
}
