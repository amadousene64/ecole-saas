import {
  Component,
  inject,
  input,
  OnInit,
  output,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Api, ContactAbsentDto, suiviAppelsContacts } from '@ecole/api-client';
import { Modale } from '@ecole/ui';
import { messageErreurVs, telephoneLisible } from './seances-commun';

const LIENS: Record<string, string> = {
  PERE: 'Père',
  MERE: 'Mère',
  TUTEUR: 'Tuteur',
  AUTRE: 'Responsable',
};

/**
 * Responsables à joindre pour un élève absent ou en retard, celui à prévenir en urgence d'abord.
 * Lus à l'ouverture seulement : chaque consultation est journalisée par le serveur.
 */
@Component({
  selector: 'ecole-modale-contacts',
  imports: [MatButtonModule, Modale],
  template: `
    <ecole-modale
      titre="Joindre la famille"
      [sousTitre]="eleve()"
      largeur="etroite"
      testId="modale-contacts"
      [ouverte]="true"
      (fermee)="fermee.emit()"
    >
      @if (erreur(); as message) {
        <p class="message erreur" role="alert">{{ message }}</p>
      }
      @if (contacts(); as liste) {
        <ul class="contacts">
          @for (c of liste; track $index) {
            <li>
              <span>
                <strong>{{ c.prenoms }} {{ c.nom }}</strong>
                <span class="detail"
                  >{{ lien(c)
                  }}{{ c.urgence ? ', à prévenir en urgence' : '' }}</span
                >
              </span>
              <a
                matButton="outlined"
                class="chiffres"
                [href]="'tel:' + c.telephone"
                >{{ telephone(c) }}</a
              >
            </li>
          } @empty {
            <li class="aide" data-testid="aucun-contact">
              Aucun responsable à joindre. Le secrétariat peut en ajouter un sur
              la fiche de l'élève.
            </li>
          }
        </ul>
      }
      <div pied>
        <button matButton="outlined" type="button" (click)="fermee.emit()">
          Fermer
        </button>
      </div>
    </ecole-modale>
  `,
  styleUrls: [
    '../../../ui/src/lib/styles/ecran.scss',
    './modale-contacts.scss',
  ],
})
export class ModaleContacts implements OnInit {
  private readonly api = inject(Api);
  readonly eleve = input.required<string>();
  readonly inscriptionId = input.required<string>();
  readonly date = input.required<string>();
  readonly fermee = output<void>();

  protected readonly contacts = signal<ContactAbsentDto[] | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly lien = (c: ContactAbsentDto) =>
    LIENS[c.lien ?? ''] ?? LIENS['AUTRE'];
  protected readonly telephone = (c: ContactAbsentDto) =>
    telephoneLisible(c.telephone ?? '');

  async ngOnInit(): Promise<void> {
    try {
      this.contacts.set(
        await this.api.invoke(suiviAppelsContacts, {
          inscriptionId: this.inscriptionId(),
          date: this.date(),
        }),
      );
    } catch (e) {
      this.erreur.set(messageErreurVs(e));
    }
  }
}
