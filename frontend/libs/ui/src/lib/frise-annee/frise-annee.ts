import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
} from '@angular/core';

/** Période de la frise (semestre, trimestre) ; dates au format AAAA-MM-JJ. */
export interface PeriodeFrise {
  libelle: string;
  debut: string;
  fin: string;
}

const JOUR = 86_400_000;
const MOIS = new Intl.DateTimeFormat('fr-FR', {
  month: 'short',
  timeZone: 'UTC',
});
const COURT = new Intl.DateTimeFormat('fr-FR', {
  day: 'numeric',
  month: 'long',
  timeZone: 'UTC',
});

const jourDe = (date: string) => Date.parse(`${date.slice(0, 10)}T00:00:00Z`);

/**
 * L'année scolaire sur une ligne : ses périodes, ses mois et aujourd'hui. Lue par un lecteur d'écran
 * comme une seule phrase.
 */
@Component({
  selector: 'ecole-frise-annee',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div role="img" [attr.aria-label]="resume()" data-testid="frise-annee">
      <div class="barre">
        @for (p of segments(); track p.debut) {
          <div
            class="periode"
            [class.en-cours]="p.enCours"
            [class.passee]="p.passee"
            [style.flex-grow]="p.jours"
          >
            {{ p.libelle }}
          </div>
        }
        @if (position(); as x) {
          <div class="aujourdhui" [class.a-gauche]="x > 80" [style.left.%]="x">
            <span>Aujourd'hui</span>
          </div>
        }
      </div>
      <div class="mois">
        @for (m of mois(); track m.debut) {
          <span [style.left.%]="m.position">{{ m.libelle }}</span>
        }
      </div>
    </div>
  `,
  styleUrl: './frise-annee.scss',
})
export class FriseAnnee {
  readonly debut = input.required<string>();
  readonly fin = input.required<string>();
  readonly periodes = input<readonly PeriodeFrise[]>([]);
  readonly aujourdhui = input.required<string>();

  private readonly duree = computed(
    () => jourDe(this.fin()) - jourDe(this.debut()) + JOUR,
  );

  private part(date: number): number {
    return ((date - jourDe(this.debut())) / this.duree()) * 100;
  }

  protected readonly segments = computed(() => {
    const auj = jourDe(this.aujourdhui());
    return this.periodes().map((p) => ({
      ...p,
      jours: Math.max(1, (jourDe(p.fin) - jourDe(p.debut)) / JOUR + 1),
      enCours: jourDe(p.debut) <= auj && auj <= jourDe(p.fin),
      passee: jourDe(p.fin) < auj,
    }));
  });

  /** Position d'aujourd'hui (0 à 100), nulle hors de l'année. */
  protected readonly position = computed(() => {
    const x = this.part(jourDe(this.aujourdhui()));
    return x >= 0 && x <= 100 ? Math.max(x, 0.01) : null;
  });

  /** Mois de l'année, chacun à sa place ; le dernier, trop court pour son nom, est omis. */
  protected readonly mois = computed(() => {
    const debut = new Date(jourDe(this.debut()));
    const fin = jourDe(this.fin());
    const liste: { debut: number; libelle: string; position: number }[] = [];
    for (let i = 0; i < 24; i++) {
      const premier = Date.UTC(debut.getUTCFullYear(), debut.getUTCMonth() + i);
      const depart = Math.max(premier, debut.getTime());
      if (fin - depart < 12 * JOUR) {
        break;
      }
      liste.push({
        debut: depart,
        libelle: MOIS.format(depart),
        position: this.part(depart),
      });
    }
    return liste;
  });

  protected readonly resume = computed(() => {
    const courante = this.segments().find((s) => s.enCours);
    const jour = COURT.format(jourDe(this.aujourdhui()));
    const annee = `Année du ${COURT.format(jourDe(this.debut()))} au ${COURT.format(jourDe(this.fin()))}.`;
    return courante
      ? `${annee} Aujourd'hui, ${jour} : ${courante.libelle}, jusqu'au ${COURT.format(jourDe(courante.fin))}.`
      : `${annee} Aujourd'hui, ${jour}.`;
  });
}
