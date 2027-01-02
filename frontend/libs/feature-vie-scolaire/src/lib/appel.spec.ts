import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRoute,
  convertToParamMap,
  provideRouter,
} from '@angular/router';
import {
  Api,
  AppelDto,
  appelCorriger,
  appelFaire,
  appelFeuille,
} from '@ecole/api-client';
import { Appel } from './appel';

const AWA = {
  inscriptionId: 'i1',
  matricule: 'M1',
  prenoms: 'Awa',
  nom: 'FICTIF',
  statut: 'PRESENT' as const,
};
const BINTA = {
  ...AWA,
  inscriptionId: 'i2',
  matricule: 'M2',
  prenoms: 'Binta',
};

const FEUILLE: AppelDto = {
  seanceId: 's1',
  classe: '6E A',
  codeCycle: 'MOYEN',
  matiere: 'Mathématiques',
  debut: '08:00:00',
  fin: '10:00:00',
  etat: 'A_FAIRE',
  modifiable: true,
  eleves: [AWA, BINTA],
};
const FAIT: AppelDto = {
  ...FEUILLE,
  etat: 'FAIT',
  version: 0,
  faitLe: '2026-11-04T08:12:00Z',
};

function erreur(code: string, detail: string) {
  return new HttpErrorResponse({ status: 409, error: { code, detail } });
}

type Reponse = (params: Record<string, unknown>) => unknown;

async function creer(
  reponses: Map<unknown, Reponse>,
  data: Record<string, unknown> = {},
) {
  const invoke = vi.fn(async (fn: unknown, params: Record<string, unknown>) => {
    const reponse = reponses.get(fn);
    if (!reponse) {
      throw new Error('appel inattendu');
    }
    return reponse(params);
  });
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      { provide: Api, useValue: { invoke } },
      {
        provide: ActivatedRoute,
        useValue: {
          snapshot: { paramMap: convertToParamMap({ id: 's1' }), data },
        },
      },
    ],
  });
  const fixture = TestBed.createComponent(Appel);
  const racine = fixture.nativeElement as HTMLElement;
  const stable = async () => {
    await fixture.whenStable();
    fixture.detectChanges();
  };
  await stable();
  const el = (id: string) =>
    racine.querySelector<HTMLElement>(`[data-testid="${id}"]`);
  const bouton = (matricule: string, libelle: string) =>
    [...(el(`eleve-${matricule}`)?.querySelectorAll('button') ?? [])].find(
      (b) => b.textContent?.trim() === libelle,
    ) as HTMLButtonElement;
  return { invoke, stable, el, bouton };
}

describe('Appel', () => {
  it('coche les absents et les retards, puis envoie toute la classe', async () => {
    const { invoke, stable, el, bouton } = await creer(
      new Map<unknown, Reponse>([
        [appelFeuille, () => FEUILLE],
        [appelFaire, () => FAIT],
      ]),
    );
    expect(el('bilan-appel')?.textContent).toMatch(/2\s*présents/);
    bouton('M1', 'Absent').click();
    bouton('M2', 'Retard').click();
    await stable();
    expect(bouton('M1', 'Absent').getAttribute('aria-pressed')).toBe('true');
    const heure = el('eleve-M2')?.querySelector('input') as HTMLInputElement;
    // L'heure proposée reste dans la séance.
    expect(heure.value >= '08:00' && heure.value <= '10:00').toBe(true);
    heure.value = '08:25';
    heure.dispatchEvent(new Event('change'));

    el('valider-appel')?.click();
    await stable();
    expect(invoke).toHaveBeenCalledWith(
      appelFaire,
      expect.objectContaining({
        id: 's1',
        'Idempotency-Key': expect.stringMatching(/^[0-9a-f-]{36}$/),
        body: {
          presences: [
            { inscriptionId: 'i1', statut: 'ABSENT' },
            { inscriptionId: 'i2', statut: 'RETARD', heureArrivee: '08:25' },
          ],
        },
      }),
    );
    expect(el('etat-appel')?.textContent).toContain('08:12');
  });

  it('touché deux fois, l’élève redevient présent', async () => {
    const { stable, el, bouton } = await creer(
      new Map<unknown, Reponse>([[appelFeuille, () => FEUILLE]]),
    );
    bouton('M1', 'Absent').click();
    await stable();
    bouton('M1', 'Absent').click();
    await stable();
    expect(el('bilan-appel')?.textContent).toMatch(/2\s*présents/);
  });

  it('réessaie avec la même clé quand le réseau coupe', async () => {
    let essais = 0;
    const { invoke, stable, el } = await creer(
      new Map<unknown, Reponse>([
        [appelFeuille, () => FEUILLE],
        [
          appelFaire,
          () => {
            if (essais++ === 0) {
              throw new HttpErrorResponse({ status: 0 });
            }
            return FAIT;
          },
        ],
      ]),
    );
    el('valider-appel')?.click();
    await stable();
    expect(el('erreur-appel')?.textContent).toContain('Pas de connexion');
    el('valider-appel')?.click();
    await stable();
    const cles = invoke.mock.calls
      .filter(([fn]) => fn === appelFaire)
      .map(([, p]) => p['Idempotency-Key']);
    expect(cles).toHaveLength(2);
    expect(cles[0]).toBe(cles[1]);
  });

  it('un retard sans heure n’est pas envoyé', async () => {
    const { invoke, stable, el, bouton } = await creer(
      new Map<unknown, Reponse>([[appelFeuille, () => FEUILLE]]),
    );
    bouton('M1', 'Retard').click();
    await stable();
    const heure = el('eleve-M1')?.querySelector('input') as HTMLInputElement;
    heure.value = '';
    heure.dispatchEvent(new Event('change'));
    el('valider-appel')?.click();
    await stable();
    expect(el('erreur-appel')?.textContent).toContain('Awa FICTIF');
    expect(invoke.mock.calls.some(([fn]) => fn === appelFaire)).toBe(false);
  });

  it('corrige avec la version lue ; si l’appel a changé, garde seulement ce qui a été touché', async () => {
    let lectures = 0;
    const { invoke, stable, el, bouton } = await creer(
      new Map<unknown, Reponse>([
        [
          appelFeuille,
          () =>
            lectures++ === 0
              ? FAIT
              : {
                  ...FAIT,
                  version: 1,
                  eleves: [AWA, { ...BINTA, statut: 'ABSENT' }],
                },
        ],
        [
          appelCorriger,
          () => {
            throw erreur('CONFLIT_VERSION', 'Modifié entre-temps');
          },
        ],
      ]),
    );
    bouton('M1', 'Absent').click();
    await stable();
    el('valider-appel')?.click();
    await stable();
    expect(invoke).toHaveBeenCalledWith(
      appelCorriger,
      expect.objectContaining({ 'If-Match': '"0"' }),
    );
    expect(el('info-appel')?.textContent).toContain('Vos choix sont gardés');
    // Awa : mon choix ; Binta : ce que l'autre appareil a enregistré.
    expect(bouton('M1', 'Absent').getAttribute('aria-pressed')).toBe('true');
    expect(bouton('M2', 'Absent').getAttribute('aria-pressed')).toBe('true');
  });

  it('le lendemain, montre l’appel sans le modifier', async () => {
    const { el, bouton } = await creer(
      new Map<unknown, Reponse>([
        [
          appelFeuille,
          () => ({
            ...FAIT,
            modifiable: false,
            eleves: [
              { ...AWA, statut: 'RETARD', heureArrivee: '08:20:00' },
              BINTA,
            ],
          }),
        ],
      ]),
    );
    expect(el('valider-appel')).toBeNull();
    expect(bouton('M1', 'Absent')).toBeUndefined();
    expect(el('eleve-M1')?.textContent).toContain('En retard, 08:20');
  });

  it('en demi-groupe seulement, un élève peut être hors du groupe', async () => {
    const { stable, el, bouton } = await creer(
      new Map<unknown, Reponse>([
        [appelFeuille, () => ({ ...FEUILLE, groupe: 'Espagnol' })],
      ]),
    );
    bouton('M1', 'Pas dans ce groupe').click();
    await stable();
    expect(el('bilan-appel')?.textContent).toMatch(/1\s*présents?/);
  });

  const VIE_SCOLAIRE = {
    retour: { lien: '/appels', libelle: 'Appels du jour' },
  };

  it('la vie scolaire corrige un jour passé en donnant un motif', async () => {
    const PASSE: AppelDto = {
      ...FAIT,
      date: '2026-11-04',
      motifRequis: true,
      enseignant: 'Omar FICTIF',
      faitPar: 'Omar FICTIF',
    };
    const { invoke, stable, el, bouton } = await creer(
      new Map<unknown, Reponse>([
        [appelFeuille, () => PASSE],
        [
          appelCorriger,
          () => ({
            ...PASSE,
            version: 1,
            corrections: [
              {
                le: '2026-11-05T09:00:00Z',
                par: 'Sokhna FICTIVE',
                motif: 'Arrivée notée trop tard',
              },
            ],
          }),
        ],
      ]),
      VIE_SCOLAIRE,
    );
    expect(el('auteurs-appel')?.textContent).toContain('Omar FICTIF');
    bouton('M1', 'Absent').click();
    await stable();
    el('valider-appel')?.click();
    await stable();
    // Rien ne part sans motif.
    expect(invoke.mock.calls.some(([fn]) => fn === appelCorriger)).toBe(false);
    const modale = document.querySelector('[data-testid="motif-appel"]');
    const champ = modale?.querySelector('textarea, input') as HTMLInputElement;
    champ.value = 'Arrivée notée trop tard';
    champ.dispatchEvent(new Event('input'));
    await stable();
    (
      modale?.querySelector('[data-testid="confirmer-action"]') as HTMLElement
    ).click();
    await stable();
    expect(invoke).toHaveBeenCalledWith(
      appelCorriger,
      expect.objectContaining({
        body: expect.objectContaining({ motif: 'Arrivée notée trop tard' }),
      }),
    );
    expect(el('corrections-appel')?.textContent).toContain('Sokhna FICTIVE');
  });

  it('dit qui a fait l’appel à la place de l’enseignant', async () => {
    const { el } = await creer(
      new Map<unknown, Reponse>([
        [
          appelFeuille,
          () => ({
            ...FAIT,
            enseignant: 'Omar FICTIF',
            faitPar: 'Sokhna FICTIVE',
          }),
        ],
      ]),
    );
    expect(el('auteurs-appel')?.textContent).toContain(
      'Fait par Sokhna FICTIVE. Enseignant prévu : Omar FICTIF',
    );
  });
});
