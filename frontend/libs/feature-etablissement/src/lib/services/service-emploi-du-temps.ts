import { inject, Service } from '@angular/core';
import {
  AnnulationGroupeeRequete,
  Api,
  CoursPublie,
  CycleDto,
  JourNonTravailleDto,
  SeanceDto,
  SemaineTypeDto,
  cycleReglerAppel,
  emploiDuTempsLire,
  emploiDuTempsPublier,
  seanceAnnuler,
  seanceAnnulerEnMasse,
  seanceDeclarerJourNonTravaille,
  seanceDesignerRemplacant,
  seanceDuJour,
  seanceJoursNonTravailles,
  seanceRetablir,
  seanceRetirerRemplacant,
} from '@ecole/api-client';
import { ifMatch } from '../commun/erreurs';
import { requis } from '../commun/requis';

/** Semaine type des classes, séances du jour, annulations et remplaçants (direction, censeur). */
@Service()
export class ServiceEmploiDuTemps {
  private readonly api = inject(Api);

  /** Version en vigueur à la date (aujourd'hui par défaut) et suivante ; `jeton` pour publier. */
  semaine(classeId: string, date?: string): Promise<SemaineTypeDto> {
    return this.api.invoke(emploiDuTempsLire, { classeId, date });
  }

  /** Nouvelle version à partir de `valableDu` (au plus tôt demain, sauf la première). */
  publier(
    semaine: SemaineTypeDto,
    valableDu: string,
    cours: CoursPublie[],
  ): Promise<SemaineTypeDto> {
    return this.api.invoke(emploiDuTempsPublier, {
      classeId: requis(semaine.classeId),
      'If-Match': ifMatch(semaine.jeton),
      body: { valableDu, cours },
    });
  }

  seances(date: string, cycle?: string): Promise<SeanceDto[]> {
    return this.api.invoke(seanceDuJour, {
      date,
      cycle: cycle as 'ELEMENTAIRE' | 'MOYEN' | 'SECONDAIRE' | undefined,
    });
  }

  annuler(
    seance: SeanceDto,
    cause: 'ABSENCE_ENSEIGNANT' | 'AUTRE',
    motif: string,
  ): Promise<SeanceDto> {
    return this.api.invoke(seanceAnnuler, {
      id: requis(seance.id),
      'If-Match': ifMatch(seance.version),
      body: { cause, motif },
    });
  }

  retablir(seance: SeanceDto): Promise<SeanceDto> {
    return this.api.invoke(seanceRetablir, {
      id: requis(seance.id),
      'If-Match': ifMatch(seance.version),
    });
  }

  designerRemplacant(
    seance: SeanceDto,
    remplacantId: string,
  ): Promise<SeanceDto> {
    return this.api.invoke(seanceDesignerRemplacant, {
      id: requis(seance.id),
      'If-Match': ifMatch(seance.version),
      body: { remplacantId },
    });
  }

  retirerRemplacant(seance: SeanceDto): Promise<SeanceDto> {
    return this.api.invoke(seanceRetirerRemplacant, {
      id: requis(seance.id),
      'If-Match': ifMatch(seance.version),
    });
  }

  /** Nombre de séances annulées. */
  async annulerEnMasse(corps: AnnulationGroupeeRequete): Promise<number> {
    return (
      (await this.api.invoke(seanceAnnulerEnMasse, { body: corps })).seances ??
      0
    );
  }

  /** Nombre de séances annulées. */
  async declarerJourNonTravaille(date: string, motif: string): Promise<number> {
    return (
      (
        await this.api.invoke(seanceDeclarerJourNonTravaille, {
          body: { date, motif },
        })
      ).seances ?? 0
    );
  }

  joursNonTravailles(): Promise<JourNonTravailleDto[]> {
    return this.api.invoke(seanceJoursNonTravailles, {});
  }

  /** Mode d'appel du cycle et heure de séparation du matin et de l'après-midi (directeur). */
  reglerAppel(
    cycle: CycleDto,
    modeAppel: 'DEMI_JOURNEE' | 'SEANCE',
    separationDemiJournee: string,
  ): Promise<CycleDto> {
    return this.api.invoke(cycleReglerAppel, {
      id: requis(cycle.id),
      'If-Match': ifMatch(cycle.version),
      body: { modeAppel, separationDemiJournee },
    });
  }
}

export const JOURS_SEMAINE = [
  { code: 'MONDAY', long: 'lundi', court: 'Lun' },
  { code: 'TUESDAY', long: 'mardi', court: 'Mar' },
  { code: 'WEDNESDAY', long: 'mercredi', court: 'Mer' },
  { code: 'THURSDAY', long: 'jeudi', court: 'Jeu' },
  { code: 'FRIDAY', long: 'vendredi', court: 'Ven' },
  { code: 'SATURDAY', long: 'samedi', court: 'Sam' },
  { code: 'SUNDAY', long: 'dimanche', court: 'Dim' },
] as const;

export type CodeJour = (typeof JOURS_SEMAINE)[number]['code'];

/** Date du jour (fuseau du navigateur) au format des dates de l'API. */
export function aujourdhui(): string {
  return new Date().toLocaleDateString('sv-SE');
}

/** `jours` après la date `iso` (AAAA-MM-JJ). */
export function plusJours(iso: string, jours: number): string {
  const d = new Date(`${iso}T12:00:00`);
  d.setDate(d.getDate() + jours);
  return d.toLocaleDateString('sv-SE');
}

/** « Matin », « Après-midi », ou la matière, et le groupe éventuel. */
export function libelleSeance(s: SeanceDto): string {
  const quoi =
    s.demiJournee === 'MATIN'
      ? 'Matin'
      : s.demiJournee === 'APRES_MIDI'
        ? 'Après-midi'
        : (s.matiere ?? '');
  return s.groupe ? `${quoi} · ${s.groupe}` : quoi;
}

const CAUSES: Record<string, string> = {
  ABSENCE_ENSEIGNANT: "Absence de l'enseignant",
  AUTRE: 'Autre',
  ANNULATION_GROUPEE: 'Annulation groupée',
  JOUR_NON_TRAVAILLE: 'Jour non travaillé',
};

export function libelleCause(cause: string | undefined): string {
  return cause ? (CAUSES[cause] ?? cause) : '';
}
