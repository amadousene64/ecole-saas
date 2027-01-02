import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CONFIG_APPS, Session, URLS_DEV } from '@ecole/auth';
import { App } from './app';

describe('App (back-office)', () => {
  async function creer(roles: string[]) {
    const session = {
      ecoleActive: signal({ id: 'a', code: 'LYCEE-A', nom: 'Lycée Exemple A' }),
      utilisateur: signal('utilisateur.test'),
      plusieursEcoles: signal(false),
      roles: signal(roles),
    };
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        { provide: Session, useValue: session },
        {
          provide: CONFIG_APPS,
          useValue: { courante: 'backoffice', urls: URLS_DEV },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const liens = (racine: HTMLElement) =>
    Array.from(racine.querySelectorAll('nav a')).map((a) =>
      a.textContent?.trim(),
    );

  it("affiche le titre, l'école, le rôle et le menu du directeur", async () => {
    const racine = await creer(['DIRECTEUR']);
    expect(racine.querySelector('.titre')?.textContent).toContain(
      'Administration',
    );
    expect(racine.querySelector('.ecole')?.textContent).toContain(
      'Lycée Exemple A',
    );
    expect(racine.querySelector('.compte .role')?.textContent).toContain(
      'Directeur',
    );
    expect(liens(racine)).toEqual([
      'Accueil',
      'Élèves',
      'Emploi du temps',
      'Séances',
      'Appels du jour',
      'Notifications',
      'Classes et salles',
      'Matières et horaires',
      'Affectations',
      'Années et périodes',
      'Structure pédagogique',
      'Établissement',
    ]);
    // Sections du menu
    expect(
      Array.from(racine.querySelectorAll('.titre-section')).map((e) =>
        e.textContent?.trim(),
      ),
    ).toEqual(['Vie scolaire', 'Organisation', 'École']);
  });

  it('chaque rôle voit son propre menu', async () => {
    expect(liens(await creer(['SECRETARIAT']))).toEqual([
      'Accueil',
      'Élèves et inscriptions',
      'Import',
      'Emploi du temps',
      'Classes et salles',
      'Matières et horaires',
      'Années, périodes et calendrier',
      'Niveaux et séries',
      'Profil et logo',
    ]);
  });

  it('propose la recherche globale', async () => {
    const racine = await creer(['CENSEUR']);
    expect(
      racine.querySelector('[data-testid="ouvrir-recherche"]'),
    ).not.toBeNull();
  });
});
