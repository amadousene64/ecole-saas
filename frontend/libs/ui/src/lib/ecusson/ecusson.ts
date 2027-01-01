import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Écusson de l'école (livre ouvert), à côté de son nom : en-tête du menu et des téléphones. */
@Component({
  selector: 'ecole-ecusson',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true' },
  template: `
    <svg
      viewBox="0 0 40 46"
      [attr.height]="hauteur()"
      focusable="false"
      style="display: block"
    >
      <path
        d="M2 2h36v24c0 10-8 15-18 18C10 41 2 36 2 26z"
        fill="var(--ecole-craie)"
      />
      <path
        d="M9 15c4-2 8-2 11 1 3-3 7-3 11-1v13c-4-2-8-2-11 1-3-3-7-3-11-1z"
        fill="var(--ecole-tableau)"
      />
    </svg>
  `,
})
export class Ecusson {
  readonly hauteur = input(42);
}
