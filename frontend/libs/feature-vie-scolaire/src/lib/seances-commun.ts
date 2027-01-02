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

/** HH:MM d'une heure d'API (HH:MM:SS). */
export function heureCourte(h: string | undefined): string {
  return (h ?? '').slice(0, 5);
}

/** Date et heure à Dakar, pour afficher et comparer des séances. */
export function jourDakar(quand = new Date()): string {
  return quand.toLocaleDateString('sv', { timeZone: 'Africa/Dakar' });
}

export function heureDakar(quand = new Date()): string {
  return quand.toLocaleTimeString('fr', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'Africa/Dakar',
  });
}

/** « 2 absents », « 1 retard ». */
export function pluriel(n: number, mot: string): string {
  return `${n} ${mot}${n > 1 ? 's' : ''}`;
}

/** JJ/MM/AAAA d'une date d'API. */
export function enClair(iso: string): string {
  return iso.split('-').reverse().join('/');
}

/** +221771234567 → « +221 77 123 45 67 » ; un autre pays reste tel quel. */
export function telephoneLisible(e164: string): string {
  const m = /^(\+221)(\d{2})(\d{3})(\d{2})(\d{2})$/.exec(e164);
  return m ? m.slice(1).join(' ') : e164;
}
