import { TestBed } from '@angular/core/testing';
import {
  Api,
  emploiDuTempsMaSemaine,
  seanceDeMesCycles,
  seanceMiennes,
  seanceSignalerAbsenceEnseignant,
} from '@ecole/api-client';
import { MesSeances } from './mes-seances';
import { SeancesSurveillance } from './seances-surveillance';

function api(reponses: Map<unknown, unknown>) {
  const invoke = vi.fn(async (fn: unknown) => {
    if (!reponses.has(fn)) {
      throw new Error('appel inattendu');
    }
    return reponses.get(fn);
  });
  TestBed.configureTestingModule({
    providers: [{ provide: Api, useValue: { invoke } }],
  });
  return invoke;
}

const MATHS = {
  id: 's1',
  version: 0,
  classe: '6E A',
  debut: '08:00:00',
  fin: '10:00:00',
  matiere: 'Mathématiques',
  statut: 'PREVUE',
  enseignant: 'Awa FICTIF',
};

describe('SeancesSurveillance', () => {
  it('liste les séances de ses cycles et annule pour absence de l’enseignant', async () => {
    const invoke = api(
      new Map<unknown, unknown>([
        [seanceDeMesCycles, [MATHS]],
        [seanceSignalerAbsenceEnseignant, { ...MATHS, statut: 'ANNULEE' }],
      ]),
    );
    const fixture = TestBed.createComponent(SeancesSurveillance);
    await fixture.whenStable();
    fixture.detectChanges();
    const racine = fixture.nativeElement as HTMLElement;
    expect(racine.textContent).toContain('Mathématiques');
    expect(racine.textContent).toContain('Awa FICTIF');

    (
      racine.querySelector('[data-testid="absence-6E A-08:00"]') as HTMLElement
    ).click();
    fixture.detectChanges();
    (
      document.querySelector('[data-testid="confirmer-action"]') as HTMLElement
    ).click();
    await fixture.whenStable();
    expect(invoke).toHaveBeenCalledWith(seanceSignalerAbsenceEnseignant, {
      id: 's1',
      'If-Match': '"0"',
    });
  });
});

describe('MesSeances', () => {
  it('montre mes séances du jour (annulée sans motif) et ma semaine', async () => {
    api(
      new Map<unknown, unknown>([
        [seanceMiennes, [{ ...MATHS, statut: 'ANNULEE' }]],
        [
          emploiDuTempsMaSemaine,
          [
            {
              jour: 'WEDNESDAY',
              debut: '08:00:00',
              fin: '10:00:00',
              classe: '6E A',
              matiere: 'Mathématiques',
            },
          ],
        ],
      ]),
    );
    const fixture = TestBed.createComponent(MesSeances);
    await fixture.whenStable();
    fixture.detectChanges();
    const racine = fixture.nativeElement as HTMLElement;
    expect(
      racine.querySelector('[data-testid="mes-seances-du-jour"]')?.textContent,
    ).toContain('Annulée');
    expect(
      racine.querySelector('[data-testid="ma-semaine"]')?.textContent,
    ).toContain('Mercredi');
  });
});
