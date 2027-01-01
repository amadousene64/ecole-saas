import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
} from '@angular/core';
import { Icone, NomIcone } from '../icones/icone';

/**
 * Ton d'un état :
 * - primaire : état normal, en cours, réglé ;
 * - safran : en attente, retard, avertissement ;
 * - bissap : absence, erreur, blocage ;
 * - fleuve : information, remplacement, billet ;
 * - neutre : sans signal (en préparation, clôturé…).
 */
export type TonStatut = 'primaire' | 'safran' | 'bissap' | 'fleuve' | 'neutre';

const ICONE_DU_TON: Record<TonStatut, NomIcone> = {
  primaire: 'coche',
  safran: 'retard',
  bissap: 'fermer',
  fleuve: 'info',
  neutre: 'neutre',
};

/**
 * État : une icône ET un mot, jamais la couleur seule. Styles globaux (.pastille, voir
 * theme/_base.scss) : utilisable aussi dans l'app parent, sans Material.
 */
@Component({
  selector: 'ecole-pastille',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icone],
  template: `<span class="pastille" [class]="ton()"
    ><ecole-icone [nom]="trace()" [taille]="18" /><span><ng-content /></span
  ></span>`,
})
export class Pastille {
  readonly ton = input<TonStatut>('neutre');
  /** Icône plus précise que celle du ton (« échange » pour un remplacement). */
  readonly icone = input<NomIcone | null>(null);

  protected readonly trace = computed(
    () => this.icone() ?? ICONE_DU_TON[this.ton()],
  );
}
