import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import {
  Api,
  suiviAppelsContacts,
  SuiviAppelsDto,
  suiviAppelsDuJour,
} from '@ecole/api-client';
import { SuiviAppels } from './suivi-appels';

const SEANCE = {
  seanceId: 's1',
  debut: '08:00:00',
  fin: '10:00:00',
  matiere: 'Mathématiques',
};
const SUIVI: SuiviAppelsDto = {
  date: '2026-11-04',
  appels: [
    {
      ...SEANCE,
      classe: '6E A',
      codeCycle: 'MOYEN',
      enseignant: 'Omar FICTIF',
      etat: 'FAIT',
      absents: 1,
      retards: 0,
    },
    {
      ...SEANCE,
      seanceId: 's2',
      classe: '6E B',
      codeCycle: 'MOYEN',
      etat: 'NON_FAIT',
    },
    {
      ...SEANCE,
      seanceId: 's3',
      classe: 'CI A',
      codeCycle: 'ELEMENTAIRE',
      matiere: undefined,
      etat: 'ANNULE',
    },
  ],
  eleves: [
    {
      inscriptionId: 'i1',
      matricule: 'M1',
      prenoms: 'Awa',
      nom: 'FICTIF',
      classe: '6E A',
      codeCycle: 'MOYEN',
      seances: [{ ...SEANCE, statut: 'ABSENT' }],
    },
  ],
};

async function creer(suivi: SuiviAppelsDto = SUIVI) {
  const invoke = vi.fn(async (fn: unknown, params: unknown) => {
    void params;
    if (fn === suiviAppelsDuJour) {
      return suivi;
    }
    if (fn === suiviAppelsContacts) {
      return [
        {
          lien: 'MERE',
          prenoms: 'Fatou',
          nom: 'FICTIVE',
          telephone: '+221771234501',
          urgence: true,
        },
      ];
    }
    throw new Error('appel inattendu');
  });
  TestBed.configureTestingModule({
    providers: [provideRouter([]), { provide: Api, useValue: { invoke } }],
  });
  const fixture = TestBed.createComponent(SuiviAppels);
  const racine = fixture.nativeElement as HTMLElement;
  const stable = async () => {
    await fixture.whenStable();
    fixture.detectChanges();
  };
  await stable();
  await stable();
  const el = (id: string) =>
    document.querySelector<HTMLElement>(`[data-testid="${id}"]`);
  const onglet = async (n: number) => {
    racine.querySelectorAll<HTMLElement>('[role="tab"]')[n].click();
    await stable();
  };
  return { invoke, stable, el, racine, onglet };
}

describe('SuiviAppels', () => {
  it('montre d’abord les appels à relancer, puis les faits et les annulés', async () => {
    const { racine, el } = await creer();
    const bandes = [...racine.querySelectorAll('tr.groupe')].map((b) =>
      b.textContent?.trim(),
    );
    expect(bandes).toEqual(['À relancer (1)', 'Faits (1)', 'Annulées (1)']);
    expect(racine.querySelector('[role="tab"]')?.textContent).toContain(
      '1 à relancer',
    );
    expect(el('appel-6E A-08:00')?.textContent).toContain('1 absent');
    expect(el('ouvrir-appel-6E A-08:00')?.textContent).toContain(
      "Voir l'appel",
    );
    expect(el('ouvrir-appel-6E B-08:00')?.textContent).toContain(
      "Faire l'appel",
    );
    expect(el('ouvrir-appel-CI A-08:00')).toBeNull();
    expect(el('filtre-cycle-appels')).not.toBeNull();
  });

  it('les contacts ne sont lus qu’à la demande', async () => {
    const { invoke, stable, el, onglet } = await creer();
    await onglet(1);
    expect(el('absent-M1')?.textContent).toContain(
      'Absent à 08:00, Mathématiques',
    );
    expect(invoke).not.toHaveBeenCalledWith(
      suiviAppelsContacts,
      expect.anything(),
    );
    el('contacts-M1')?.click();
    await stable();
    await stable();
    const lien = el('modale-contacts')?.querySelector('a');
    expect(lien?.getAttribute('href')).toBe('tel:+221771234501');
    expect(lien?.textContent).toContain('+221 77 123 45 01');
  });

  it('sans séance, le dit ; un seul cycle, pas de filtre', async () => {
    const { el } = await creer({ date: '2026-11-08', appels: [], eleves: [] });
    expect(el('aucun-appel')).not.toBeNull();
    expect(el('filtre-cycle-appels')).toBeNull();
  });
});
