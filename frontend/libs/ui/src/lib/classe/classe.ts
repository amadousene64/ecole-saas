import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
} from '@angular/core';

export type CodeCycle = 'ELEMENTAIRE' | 'MOYEN' | 'SECONDAIRE';

/**
 * Cycle d'après le nom usuel d'une classe (« CM2 B », « 4C », « TS2B », « 1re L »), quand l'API ne
 * donne que ce nom. Ne sert qu'à la couleur : un nom inhabituel donne une étiquette neutre.
 */
export function cycleDuNom(nom: string): CodeCycle | null {
  const n = nom.trim().toUpperCase();
  if (/^(CI|CP|CE ?[12]|CM ?[12])(?![A-Z]{2})/.test(n)) {
    return 'ELEMENTAIRE';
  }
  if (/^[3-6]/.test(n)) {
    return 'MOYEN';
  }
  return /^(2(N?DE?)?|1(E?RE?)?|T(LE|ERM\w*)?)([ -]?[A-Z]?[0-9]?|$)/.test(n)
    ? 'SECONDAIRE'
    : null;
}

/**
 * Étiquette d'une classe, à la couleur de son cycle : la même dans les listes, les séances et sur
 * téléphone. Le nom est toujours écrit : la couleur n'est qu'un repère. Styles globaux
 * (.etiquette-classe, theme/_base.scss).
 */
@Component({
  selector: 'ecole-classe',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="etiquette-classe" [class]="ton()">{{ nom() }}</span>`,
})
export class Classe {
  readonly nom = input.required<string>();
  /** Cycle connu ; sinon déduit du nom. */
  readonly cycle = input<CodeCycle | null | undefined>(null);

  protected readonly ton = computed(() =>
    (this.cycle() ?? cycleDuNom(this.nom()) ?? '').toLowerCase(),
  );
}
