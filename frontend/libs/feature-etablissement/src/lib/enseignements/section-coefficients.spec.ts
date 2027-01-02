import { TestBed } from '@angular/core/testing';
import {
  coefficientDefinir,
  coefficientLister,
  GrilleCoefficientsDto,
} from '@ecole/api-client';
import { CHAMPS_FORMULAIRE } from '@ecole/ui';
import { fournisseursDeTest, stabiliser } from '../test-utilitaires';
import { SectionCoefficients } from './section-coefficients';

const S2: GrilleCoefficientsDto = {
  niveauId: 'n13',
  niveau: 'Tle',
  serieId: 's2',
  serie: 'S2',
  codeCycle: 'SECONDAIRE',
  mode: 'COEFFICIENT',
  version: 3,
  total: 5,
  lignes: [
    {
      matiereId: 'm1',
      code: 'MATHS',
      libelle: 'Mathématiques',
      actif: true,
      valeur: 5,
    },
    {
      matiereId: 'm2',
      code: 'SVT',
      libelle: 'Sciences de la vie et de la Terre',
      actif: true,
    },
  ],
};

async function creer(roles: string[]) {
  const { providers, invoke } = fournisseursDeTest(
    roles,
    new Map<unknown, unknown>([
      [coefficientLister, [S2]],
      [coefficientDefinir, { ...S2, version: 4, total: 7.5 }],
    ]),
  );
  TestBed.configureTestingModule({
    providers: [...providers, CHAMPS_FORMULAIRE],
  });
  const fixture = TestBed.createComponent(SectionCoefficients);
  await stabiliser(fixture);
  const racine = fixture.nativeElement as HTMLElement;
  const el = <T extends HTMLElement>(id: string) =>
    racine.querySelector<T>(`[data-testid="${id}"]`);
  const ecrire = async (code: string, texte: string) => {
    const champ = el<HTMLInputElement>(`coef-${code}`);
    if (champ) {
      champ.value = texte;
      champ.dispatchEvent(new Event('input'));
    }
    await stabiliser(fixture);
  };
  return { invoke, el, ecrire, stable: () => stabiliser(fixture) };
}

describe('SectionCoefficients', () => {
  it('additionne, accepte la virgule et enregistre avec la version lue', async () => {
    const { invoke, el, ecrire, stable } = await creer(['CENSEUR']);
    const bouton = el<HTMLButtonElement>('enregistrer-coefficients');
    expect(el('total-coefficients')?.textContent?.trim()).toBe('5');
    expect(bouton?.disabled).toBe(true);

    await ecrire('SVT', '2,5');
    expect(el('total-coefficients')?.textContent?.trim()).toBe('7,5');
    bouton?.click();
    await stable();
    expect(invoke).toHaveBeenCalledWith(coefficientDefinir, {
      niveauId: 'n13',
      'If-Match': '"3"',
      body: {
        serieId: 's2',
        valeurs: [
          { matiereId: 'm1', valeur: 5 },
          { matiereId: 'm2', valeur: 2.5 },
        ],
      },
    });
  });

  it('refuse une valeur hors limites', async () => {
    const { el, ecrire } = await creer(['DIRECTEUR']);
    for (const fausse of ['0', '21', 'abc', '1,234']) {
      await ecrire('SVT', fausse);
      expect(el<HTMLButtonElement>('enregistrer-coefficients')?.disabled).toBe(
        true,
      );
    }
  });

  it('le secrétariat lit sans pouvoir modifier', async () => {
    const { el } = await creer(['SECRETARIAT']);
    expect(el('coef-MATHS')).toBeNull();
    expect(el('enregistrer-coefficients')).toBeNull();
    expect(el('table-coefficients')?.textContent).toContain('5');
  });
});
