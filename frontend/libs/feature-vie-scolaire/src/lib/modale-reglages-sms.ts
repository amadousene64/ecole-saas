import {
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  output,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import {
  Api,
  notificationRegler,
  ReglagesNotificationsDto,
} from '@ecole/api-client';
import { Champ, CHAMPS_FORMULAIRE, Modale } from '@ecole/ui';
import { messageErreurVs } from './seances-commun';

const PLAFOND_MAX = 100_000;

/** Activation des SMS de l'école et plafond du mois, par le directeur. */
@Component({
  selector: 'ecole-modale-reglages-sms',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    Champ,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSlideToggleModule,
    Modale,
  ],
  template: `
    <ecole-modale
      #modale
      titre="Réglages des SMS"
      largeur="etroite"
      testId="modale-reglages-sms"
      [ouverte]="true"
      [modifiee]="modifie()"
      (fermee)="fermee.emit()"
    >
      @if (erreur(); as message) {
        <p class="message erreur" role="alert" data-testid="erreur-reglages">
          {{ message }}
        </p>
      }
      <mat-slide-toggle
        [checked]="actif()"
        (change)="actif.set($event.checked)"
        data-testid="activer-sms"
        >Prévenir les familles par SMS</mat-slide-toggle
      >
      <div class="plafond">
        <ecole-champ libelle="Plafond de SMS par mois">
          <mat-form-field appearance="outline">
            <input
              matInput
              type="number"
              inputmode="numeric"
              min="1"
              [max]="max"
              [value]="plafond()"
              (input)="plafond.set($any($event.target).valueAsNumber)"
              data-testid="champ-plafond"
            />
            <mat-hint>{{ aide() }}</mat-hint>
          </mat-form-field>
        </ecole-champ>
      </div>
      <div pied>
        <button
          matButton="outlined"
          type="button"
          (click)="modale.demanderFermeture('fermer')"
        >
          Annuler
        </button>
        <button
          matButton="filled"
          type="button"
          [disabled]="!valide() || occupe()"
          (click)="enregistrer()"
          data-testid="enregistrer-reglages"
        >
          Enregistrer
        </button>
      </div>
    </ecole-modale>
  `,
  styleUrls: [
    '../../../ui/src/lib/styles/ecran.scss',
    './notifications-familles.scss',
  ],
})
export class ModaleReglagesSms {
  private readonly api = inject(Api);
  readonly reglages = input.required<ReglagesNotificationsDto>();
  readonly enregistres = output<ReglagesNotificationsDto>();
  readonly fermee = output<void>();

  protected readonly max = PLAFOND_MAX;
  protected readonly actif = linkedSignal(() => !!this.reglages().actif);
  protected readonly plafond = linkedSignal(
    () => this.reglages().plafondMensuel ?? 0,
  );
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);

  protected readonly modifie = computed(
    () =>
      this.actif() !== !!this.reglages().actif ||
      this.plafond() !== this.reglages().plafondMensuel,
  );
  protected readonly valide = computed(() => {
    const n = this.plafond();
    return Number.isInteger(n) && n >= 1 && n <= PLAFOND_MAX;
  });
  protected readonly aide = computed(() => {
    if (!this.valide()) {
      return 'Un nombre entre 1 et 100 000.';
    }
    const cout = this.plafond() * (this.reglages().prixUnitaire ?? 0);
    return `Environ ${cout.toLocaleString('fr-FR')} F par mois, hors SMS de correction.`;
  });

  protected async enregistrer(): Promise<void> {
    if (!this.valide() || this.occupe()) {
      return;
    }
    this.erreur.set(null);
    this.occupe.set(true);
    try {
      this.enregistres.emit(
        await this.api.invoke(notificationRegler, {
          'If-Match': `"${this.reglages().version}"`,
          body: { actif: this.actif(), plafondMensuel: this.plafond() },
        }),
      );
    } catch (e) {
      this.erreur.set(messageErreurVs(e));
    } finally {
      this.occupe.set(false);
    }
  }
}
