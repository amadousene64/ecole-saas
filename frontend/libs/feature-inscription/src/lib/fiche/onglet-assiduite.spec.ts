import { TestBed } from '@angular/core/testing';
import { AssiduiteDto, assiduiteDeLEleve } from '@ecole/api-client';
import { fournisseursDeTest, stabiliser } from '../test-utilitaires';
import { OngletAssiduite } from './onglet-assiduite';

async function creer(assiduite: AssiduiteDto): Promise<HTMLElement> {
  const { providers } = fournisseursDeTest(
    ['CENSEUR'],
    new Map<unknown, unknown>([[assiduiteDeLEleve, assiduite]]),
  );
  TestBed.configureTestingModule({ providers });
  const fixture = TestBed.createComponent(OngletAssiduite);
  fixture.componentRef.setInput('eleveId', 'e1');
  await stabiliser(fixture);
  await stabiliser(fixture);
  return fixture.nativeElement;
}

describe('OngletAssiduite', () => {
  it('montre les totaux en heures et demi-journées, puis chaque séance', async () => {
    const racine = await creer({
      annee: '2026-2027',
      absences: 2,
      minutesAbsence: 210,
      demiJourneesAbsence: 1,
      retards: 1,
      minutesRetard: 20,
      seances: [
        {
          seanceId: 's2',
          date: '2026-11-05',
          debut: '08:00:00',
          fin: '10:00:00',
          matiere: 'Mathématiques',
          statut: 'RETARD',
          heureArrivee: '08:20:00',
        },
        {
          seanceId: 's1',
          date: '2026-11-04',
          debut: '08:00:00',
          fin: '11:30:00',
          statut: 'ABSENT',
        },
      ],
    });
    const totaux = racine.querySelector('[data-testid="totaux-assiduite"]');
    expect(totaux?.textContent).toContain('3 h 30');
    expect(totaux?.textContent).toContain('2 séances');
    expect(totaux?.textContent).toContain('20 min');
    const lignes = racine.querySelectorAll('tbody tr');
    expect(lignes[0].textContent).toContain('Arrivé à 08:20');
    expect(lignes[1].textContent).toContain('Demi-journée');
    expect(lignes[1].textContent).toContain('04/11/2026');
  });

  it('sans absence, le dit', async () => {
    const racine = await creer({ annee: '2026-2027', seances: [] });
    expect(racine.querySelector('table')).toBeNull();
    expect(racine.textContent).toContain('Aucune absence ni aucun retard');
  });
});
