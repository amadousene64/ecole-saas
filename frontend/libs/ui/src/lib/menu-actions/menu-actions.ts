import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  input,
  signal,
  viewChild,
  ViewEncapsulation,
} from '@angular/core';
import { Icone } from '../icones/icone';

let compteur = 0;

/**
 * Bouton « ⋯ » d'une ligne de tableau : les actions secondaires, projetées (des `button`), dans un
 * panneau `popover` natif. Le navigateur gère l'ouverture, Échap, le clic ailleurs et le retour du
 * focus ; choisir une action referme le panneau. Styles non encapsulés, préfixés .menu-actions.
 */
@Component({
  selector: 'ecole-menu-actions',
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  imports: [Icone],
  host: { class: 'menu-actions', '(window:scroll)': 'fermer()' },
  template: `
    <button
      #bouton
      type="button"
      class="menu-actions__bouton"
      data-testid="autres-actions"
      [attr.aria-label]="libelle()"
      [attr.popovertarget]="id"
    >
      <ecole-icone nom="plus" />
    </button>
    <div
      #panneau
      class="menu-actions__panneau"
      popover="auto"
      [id]="id"
      [style.top]="haut()"
      [style.bottom]="bas()"
      [style.right]="droite()"
      (beforetoggle)="placer()"
    >
      <!-- Le clic remonte de l'action choisie, au clavier aussi. -->
      <div role="presentation" (click)="fermer()"><ng-content /></div>
    </div>
  `,
  styleUrl: './menu-actions.scss',
})
export class MenuActions {
  /** Nom accessible, avec ce que la ligne désigne : « Autres actions : 4e A ». */
  readonly libelle = input('Autres actions');

  protected readonly id = `menu-actions-${++compteur}`;
  protected readonly haut = signal('auto');
  protected readonly bas = signal('auto');
  protected readonly droite = signal('0');

  private readonly bouton =
    viewChild.required<ElementRef<HTMLButtonElement>>('bouton');
  private readonly panneau =
    viewChild.required<ElementRef<HTMLElement>>('panneau');

  /** Sous le bouton, aligné sur son bord droit ; au-dessus s'il est en bas de la fenêtre. */
  protected placer(): void {
    const r = this.bouton().nativeElement.getBoundingClientRect();
    const versLeHaut = r.bottom > window.innerHeight - 200;
    this.haut.set(versLeHaut ? 'auto' : `${r.bottom + 4}px`);
    this.bas.set(versLeHaut ? `${window.innerHeight - r.top + 4}px` : 'auto');
    this.droite.set(
      `${Math.max(8, document.documentElement.clientWidth - r.right)}px`,
    );
  }

  protected fermer(): void {
    const p = this.panneau().nativeElement;
    // `popover` absent (jsdom, navigateur ancien) : le panneau reste simplement affiché.
    if (typeof p.hidePopover === 'function' && p.matches(':popover-open')) {
      p.hidePopover();
    }
  }
}
