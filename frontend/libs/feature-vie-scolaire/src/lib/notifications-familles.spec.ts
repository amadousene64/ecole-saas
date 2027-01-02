import { TestBed } from '@angular/core/testing';
import { Api, NotificationsDto } from '@ecole/api-client';
import { NotificationsFamilles } from './notifications-familles';

async function creer(journee: NotificationsDto): Promise<HTMLElement> {
  TestBed.configureTestingModule({
    providers: [
      { provide: Api, useValue: { invoke: vi.fn(async () => journee) } },
    ],
  });
  const fixture = TestBed.createComponent(NotificationsFamilles);
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  return fixture.nativeElement;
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
});
