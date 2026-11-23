import { HttpErrorResponse } from '@angular/common/http';
import { SeanceDto } from '@ecole/api-client';

/** « Matin », « Après-midi », ou la matière, et le groupe éventuel. */
export function libelleSeanceVs(s: SeanceDto): string {
  const quoi =
    s.demiJournee === 'MATIN'
      ? 'Matin'
      : s.demiJournee === 'APRES_MIDI'
        ? 'Après-midi'
        : (s.matiere ?? '');
  return s.groupe ? `${quoi} · ${s.groupe}` : quoi;
}

/** Message lisible d'une erreur d'API (ProblemDetail : `detail`). */
export function messageErreurVs(erreur: unknown): string {
  if (erreur instanceof HttpErrorResponse) {
    const corps = erreur.error as { detail?: string } | null;
    if (corps?.detail) {
      return corps.detail;
    }
  }
  return 'Une erreur est survenue. Réessayez.';
}
