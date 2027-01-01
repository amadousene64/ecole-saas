import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
} from '@angular/core';

/** Initiales du premier et du dernier mot : « Fatou Binetou SY » donne « FS ». */
export function initiales(nom: string): string {
  const mots = nom.split(/[\s.]+/).filter((m) => /^\p{L}/u.test(m));
  const retenus = mots.length > 1 ? [mots[0], mots[mots.length - 1]] : mots;
  return retenus.map((m) => m.charAt(0).toUpperCase()).join('');
}

/** Rond avec les initiales d'une personne. Décoratif : son nom est toujours écrit à côté. */
@Component({
  selector: 'ecole-avatar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    'aria-hidden': 'true',
    '[style.width.px]': 'taille()',
    '[style.height.px]': 'taille()',
    '[style.font-size.px]': 'taille() * 0.36',
    '[class.fonce]': 'fonce()',
    // Dessinées par le CSS : ni lues, ni copiées, ni comptées dans le texte de la page.
    '[attr.data-initiales]': 'texte()',
  },
  template: '',
  styleUrl: './avatar.scss',
})
export class Avatar {
  readonly nom = input.required<string>();
  readonly taille = input(36);
  /** Fond vert foncé (compte connecté), sinon vert pâle. */
  readonly fonce = input(false);

  protected readonly texte = computed(() => initiales(this.nom()));
}
