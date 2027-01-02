import { TestBed } from '@angular/core/testing';
import {
  Api,
  notificationRegler,
  notificationReglages,
  NotificationsDto,
  ReglagesNotificationsDto,
} from '@ecole/api-client';
import { NotificationsFamilles } from './notifications-familles';

const REGLAGES: ReglagesNotificationsDto = {
  version: 0,
  actif: true,
  plafondMensuel: 1000,
  consommes: 120,
  niveau: 'NORMAL',
  simulation: true,
  prixUnitaire: 12,
};

async function monter(
  journee: NotificationsDto,
  reglages: ReglagesNotificationsDto = REGLAGES,
) {
  const invoke = vi.fn(async (fn: unknown, params: unknown) => {
    void params;
    if (fn === notificationRegler) {
      return { ...reglages, version: 1, actif: true };
    }
    return fn === notificationReglages ? reglages : journee;
  });
  TestBed.configureTestingModule({
    providers: [{ provide: Api, useValue: { invoke } }],
  });
  const fixture = TestBed.createComponent(NotificationsFamilles);
  const stable = async () => {
    await fixture.whenStable();
    fixture.detectChanges();
    await fixture.whenStable();
  };
  await stable();
  return { racine: fixture.nativeElement as HTMLElement, invoke, stable };
}

async function creer(journee: NotificationsDto): Promise<HTMLElement> {
  return (await monter(journee)).racine;
}

describe('NotificationsFamilles', () => {
  it('dit que rien ne part en simulation, et montre chaque message', async () => {
    const racine = await creer({
      date: '2026-11-04',
      simulation: true,
      delaiMinutes: 30,
      messages: [
        {
          id: 'n1',
          matricule: 'M1',
          eleve: 'Awa FICTIF',
          responsable: 'Seynabou FICTIVE',
          finTelephone: '01',
          texte: 'École : Awa est notée absente ce matin, à 8h.',
          statut: 'ENVOYEE',
          envoyeeLe: '2026-11-04T08:40:00Z',
          simulee: true,
        },
      ],
    });
    expect(
      racine.querySelector('[data-testid="mode-simulation"]'),
    ).not.toBeNull();
    const ligne = racine.querySelector('[data-testid="notification-M1"]');
    expect(ligne?.textContent).toContain('Simulé');
    expect(ligne?.textContent).toContain('à 08:40');
    expect(ligne?.textContent).toContain('Awa est notée absente');
  });

  it('sans message, explique quand il y en aura', async () => {
    const racine = await creer({
      simulation: false,
      delaiMinutes: 30,
      messages: [],
    });
    expect(racine.querySelector('[data-testid="mode-simulation"]')).toBeNull();
    expect(racine.textContent).toContain("30 minutes après l'appel");
  });

  it('active les SMS avec la version lue', async () => {
    const { racine, invoke, stable } = await monter(
      { messages: [], delaiMinutes: 30 },
      { ...REGLAGES, version: -1, actif: false, consommes: 0 },
    );
    expect(racine.textContent).toContain('SMS désactivés');
    expect(racine.textContent).toContain('aucun message ne se prépare');
    racine
      .querySelector<HTMLElement>('[data-testid="modifier-reglages"]')
      ?.click();
    await stable();
    const modale = document.querySelector(
      '[data-testid="modale-reglages-sms"]',
    );
    modale
      ?.querySelector<HTMLElement>('[data-testid="activer-sms"] button')
      ?.click();
    await stable();
    modale
      ?.querySelector<HTMLElement>('[data-testid="enregistrer-reglages"]')
      ?.click();
    await stable();
    expect(invoke).toHaveBeenCalledWith(notificationRegler, {
      'If-Match': '"-1"',
      body: { actif: true, plafondMensuel: 1000 },
    });
    expect(racine.textContent).toContain('SMS activés');
  });

  it('alerte quand le plafond est atteint', async () => {
    const { racine } = await monter(
      { messages: [] },
      { ...REGLAGES, consommes: 1000, niveau: 'ATTEINT' },
    );
    expect(
      racine.querySelector('[data-testid="alerte-plafond"]')?.textContent,
    ).toContain('ne sont plus annoncées');
  });
});
