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

/** Code métier de l'erreur (ex. LISTE_MODIFIEE), s'il y en a un. */
export function codeErreurVs(erreur: unknown): string | null {
  return erreur instanceof HttpErrorResponse
    ? ((erreur.error as { code?: string } | null)?.code ?? null)
    : null;
}

/** Message lisible d'une erreur d'API (ProblemDetail : `detail`). */
export function messageErreurVs(erreur: unknown): string {
  if (erreur instanceof HttpErrorResponse) {
    if (erreur.status === 0) {
      return 'Pas de connexion : rien n’est perdu, réessayez dans un instant.';
    }
    const corps = erreur.error as { detail?: string } | null;
    if (corps?.detail) {
      return corps.detail;
    }
  }
  return 'Une erreur est survenue. Réessayez.';
}
