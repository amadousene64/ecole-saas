import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import {
  affectationAffectables,
  anneeScolaireLister,
  classeLister,
  creneauLister,
  cycleLister,
  emploiDuTempsLire,
  emploiDuTempsPublier,
  matiereLister,
  niveauLister,
  salleLister,
  seanceDuJour,
  seanceJoursNonTravailles,
  seanceRetablir,
  SeanceDto,
  SemaineTypeDto,
} from '@ecole/api-client';
import { fournisseursDeTest, stabiliser } from '../test-utilitaires';
import { PageSeances } from '../seances/page-seances';
import { PageEmploiDuTemps } from './page-emploi-du-temps';

const SEMAINE: SemaineTypeDto = {
  classeId: 'k1',
  classe: '6E A',
  codeCycle: 'MOYEN',
  modeAppel: 'SEANCE',
  jeton: 1,
  alertes: [],
  enVigueur: {
    id: 'v1',
    valableDu: '2026-11-04',
    cours: [
      {
        jour: 'WEDNESDAY',
        creneauId: 'm8',
        debut: '08:00:00',
        fin: '10:00:00',
        matiereId: 'maths',
        matiere: 'Mathématiques',
        groupe: 'Espagnol',
        enseignant: 'Awa FICTIF',
      },
    ],
  },
};

const REFERENTIEL = new Map<unknown, unknown>([
  [
    anneeScolaireLister,
    [{ id: 'a1', libelle: '2026-2027', statut: 'EN_COURS' }],
  ],
  [niveauLister, [{ id: 'n6', cycleId: 'c2' }]],
  [cycleLister, [{ id: 'c2', code: 'MOYEN' }]],
  [
    matiereLister,
    [{ id: 'maths', libelle: 'Mathématiques', actif: true, cycles: ['MOYEN'] }],
  ],
  [salleLister, [{ id: 's1', nom: 'Salle 1', actif: true }]],
  [classeLister, [{ id: 'k1', nom: '6E A', niveauId: 'n6' }]],
  [
    creneauLister,
    [
      {
        id: 'm8',
        debut: '08:00:00',
        fin: '10:00:00',
        jours: ['MONDAY', 'WEDNESDAY'],
        type: 'COURS',
      },
    ],
  ],
  [emploiDuTempsLire, SEMAINE],
  [emploiDuTempsPublier, SEMAINE],
]);

describe('PageEmploiDuTemps', () => {
  it('affiche la grille de la version en vigueur, sans bouton pour le secrétariat', async () => {
    const { providers } = fournisseursDeTest(['SECRETARIAT'], REFERENTIEL);
    TestBed.configureTestingModule({ providers });
    const fixture = TestBed.createComponent(PageEmploiDuTemps);
    await stabiliser(fixture);
    const racine = fixture.nativeElement as HTMLElement;
    const caseMercredi = racine.querySelector(
      '[data-testid="case-WEDNESDAY-08:00"]',
    );
    expect(caseMercredi?.textContent).toContain('Mathématiques');
    expect(caseMercredi?.textContent).toContain('Espagnol');
    expect(caseMercredi?.textContent).toContain('Awa FICTIF');
    expect(
      racine.querySelector('[data-testid="modifier-emploi-du-temps"]'),
    ).toBeNull();
  });

  it('sans créneau de cours, mène à la grille horaire au lieu de proposer « Modifier »', async () => {
    const { providers } = fournisseursDeTest(
      ['DIRECTEUR'],
      new Map<unknown, unknown>([...REFERENTIEL, [creneauLister, []]]),
    );
    TestBed.configureTestingModule({
      providers: [...providers, provideRouter([])],
    });
    const fixture = TestBed.createComponent(PageEmploiDuTemps);
    await stabiliser(fixture);
    const racine = fixture.nativeElement as HTMLElement;
    expect(
      racine.querySelector('[data-testid="etat-vide"]')?.textContent,
    ).toContain('Moyen');
    expect(
      racine
        .querySelector('[data-testid="creer-grille"]')
        ?.getAttribute('href'),
    ).toBe('/etablissement/enseignements#grille');
    expect(
      racine.querySelector('[data-testid="modifier-emploi-du-temps"]'),
    ).toBeNull();
  });

  it('le censeur modifie et publie avec le jeton lu, au plus tôt demain', async () => {
    const { providers, invoke } = fournisseursDeTest(['CENSEUR'], REFERENTIEL);
    TestBed.configureTestingModule({ providers });
    const fixture = TestBed.createComponent(PageEmploiDuTemps);
    await stabiliser(fixture);
    const racine = fixture.nativeElement as HTMLElement;
    (
      racine.querySelector(
        '[data-testid="modifier-emploi-du-temps"]',
      ) as HTMLElement
    ).click();
    await stabiliser(fixture);
    const champ = racine.querySelector(
      '[data-testid="champ-valable-du"]',
    ) as HTMLInputElement;
    expect(champ.min > new Date().toLocaleDateString('sv-SE')).toBe(true);
    (
      racine.querySelector(
        '[data-testid="publier-emploi-du-temps"]',
      ) as HTMLElement
    ).click();
    await stabiliser(fixture);
    (
      document.querySelector('[data-testid="confirmer-action"]') as HTMLElement
    ).click();
    await stabiliser(fixture);
    expect(invoke).toHaveBeenCalledWith(
      emploiDuTempsPublier,
      expect.objectContaining({
        classeId: 'k1',
        'If-Match': '"1"',
        body: expect.objectContaining({
          cours: [
            expect.objectContaining({
              jour: 'WEDNESDAY',
              creneauId: 'm8',
              matiereId: 'maths',
              groupe: 'Espagnol',
            }),
          ],
        }),
      }),
    );
  });
});

const ANNULEE: SeanceDto = {
  id: 's1',
  version: 2,
  classe: '6E A',
  debut: '15:00:00',
  fin: '17:00:00',
  matiere: 'Mathématiques',
  statut: 'ANNULEE',
  cause: 'AUTRE',
  motif: 'Sortie',
};

describe('PageSeances', () => {
  it('liste les séances avec leur motif et rétablit une séance annulée', async () => {
    const { providers, invoke } = fournisseursDeTest(
      ['DIRECTEUR'],
      new Map<unknown, unknown>([
        [anneeScolaireLister, [{ id: 'a1', statut: 'EN_COURS' }]],
        [affectationAffectables, []],
        [seanceJoursNonTravailles, []],
        [classeLister, []],
        [seanceDuJour, [ANNULEE]],
        [seanceRetablir, { ...ANNULEE, statut: 'PREVUE' }],
      ]),
    );
    TestBed.configureTestingModule({ providers });
    const fixture = TestBed.createComponent(PageSeances);
    await stabiliser(fixture);
    const racine = fixture.nativeElement as HTMLElement;
    const ligne = racine.querySelector('[data-testid="seance-6E A-15:00"]');
    expect(ligne?.textContent).toContain('Annulée');
    expect(ligne?.textContent).toContain('Sortie');
    (
      Array.from(ligne?.querySelectorAll('button') ?? []).find((b) =>
        b.textContent?.includes('Rétablir'),
      ) as HTMLElement
    ).click();
    await stabiliser(fixture);
    expect(invoke).toHaveBeenCalledWith(seanceRetablir, {
      id: 's1',
      'If-Match': '"2"',
    });
  });
});
