import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { initiales } from './avatar/avatar';
import { CarteEvenement } from './carte-evenement/carte-evenement';
import { Classe, cycleDuNom } from './classe/classe';
import { CoquilleLegere } from './coquille/coquille-legere';
import { FriseAnnee } from './frise-annee/frise-annee';
import { MenuActions } from './menu-actions/menu-actions';
import { Pastille } from './pastille/pastille';

@Component({ template: '' })
class Vide {}

describe('Pastille', () => {
  it('affiche une icône et un texte, avec la classe du ton', async () => {
    @Component({
      imports: [Pastille],
      template: '<ecole-pastille ton="bissap">Absent</ecole-pastille>',
    })
    class Hote {}
    const fixture = TestBed.createComponent(Hote);
    await fixture.whenStable();
    const pastille = fixture.nativeElement.querySelector(
      'span.pastille',
    ) as HTMLElement;
    expect(pastille.classList).toContain('bissap');
    expect(pastille.textContent?.trim()).toBe('Absent');
    expect(pastille.querySelector('svg')).not.toBeNull();
  });

  it('est neutre par défaut', async () => {
    @Component({
      imports: [Pastille],
      template: '<ecole-pastille>Clôturée</ecole-pastille>',
    })
    class Hote {}
    const fixture = TestBed.createComponent(Hote);
    await fixture.whenStable();
    expect(
      fixture.nativeElement.querySelector('span.pastille').classList,
    ).toContain('neutre');
  });
});

describe('CarteEvenement', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({ providers: [provideRouter([])] }),
  );

  function creer(entrees: Record<string, unknown>) {
    const fixture = TestBed.createComponent(CarteEvenement);
    for (const [cle, valeur] of Object.entries(entrees)) {
      fixture.componentRef.setInput(cle, valeur);
    }
    return fixture;
  }

  it('affiche icône, titre, détail, moment et une seule action (lien)', async () => {
    const fixture = creer({
      icone: 'retard',
      ton: 'safran',
      titre: 'Retard de 15 min',
      detail: 'Entrée en classe avec billet.',
      moment: "Aujourd'hui, 8 h 15",
      action: 'Voir le billet',
      lien: '/billets/1',
    });
    await fixture.whenStable();
    const racine = fixture.nativeElement as HTMLElement;
    expect(racine.querySelector('.pictogramme')?.classList).toContain('safran');
    expect(racine.querySelector('svg')).not.toBeNull();
    expect(racine.querySelector('h3')?.textContent).toBe('Retard de 15 min');
    expect(racine.querySelectorAll('a, button')).toHaveLength(1);
    expect(racine.querySelector('a')?.getAttribute('href')).toBe('/billets/1');
  });

  it("émet l'action sans lien, et n'en affiche aucune sans libellé", async () => {
    const avecBouton = creer({
      icone: 'info',
      titre: 'Info',
      action: 'Compris',
    });
    let cliques = 0;
    avecBouton.componentInstance.actionDemandee.subscribe(() => cliques++);
    await avecBouton.whenStable();
    (
      avecBouton.nativeElement.querySelector('button') as HTMLButtonElement
    ).click();
    expect(cliques).toBe(1);

    const sansAction = creer({ icone: 'info', titre: 'Info' });
    await sansAction.whenStable();
    expect(sansAction.nativeElement.querySelectorAll('a, button')).toHaveLength(
      0,
    );
  });
});

describe('CoquilleLegere', () => {
  it('affiche la barre basse avec icône et texte, et marque la page active', async () => {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'notes', component: Vide }])],
    });
    const fixture = TestBed.createComponent(CoquilleLegere);
    fixture.componentRef.setInput('liens', [
      { chemin: '/', libelle: 'Accueil', icone: 'accueil' },
      { chemin: '/notes', libelle: 'Notes', icone: 'notes' },
      { chemin: '/paiements', libelle: 'Paiements', icone: 'paiements' },
      { chemin: '/messages', libelle: 'Messages', icone: 'messages' },
    ]);
    await fixture.whenStable();
    const barre = fixture.nativeElement.querySelector(
      'nav.barre-basse',
    ) as HTMLElement;
    const liens = barre.querySelectorAll('a');
    expect(liens).toHaveLength(4);
    expect(Array.from(liens).map((a) => a.textContent?.trim())).toEqual([
      'Accueil',
      'Notes',
      'Paiements',
      'Messages',
    ]);
    expect(barre.querySelectorAll('svg')).toHaveLength(4);
    expect(fixture.nativeElement.querySelector('main')?.classList).toContain(
      'avec-barre',
    );
  });
});

describe('Classe', () => {
  it.each([
    ['CI A', 'ELEMENTAIRE'],
    ['CE1A', 'ELEMENTAIRE'],
    ['CM2 B', 'ELEMENTAIRE'],
    ['6E', 'MOYEN'],
    ['4C', 'MOYEN'],
    ['3e B', 'MOYEN'],
    ['2nde A', 'SECONDAIRE'],
    ['2NDE', 'SECONDAIRE'],
    ['1re L', 'SECONDAIRE'],
    ['TS2B', 'SECONDAIRE'],
    ['Tle A', 'SECONDAIRE'],
    ['TLE', 'SECONDAIRE'],
    ['Les Baobabs', null],
    ['Petite section', null],
  ])('%s : %s', (nom, cycle) => {
    expect(cycleDuNom(nom)).toBe(cycle);
  });

  it('prend le cycle donné avant celui du nom', async () => {
    const fixture = TestBed.createComponent(Classe);
    fixture.componentRef.setInput('nom', 'Les Baobabs');
    fixture.componentRef.setInput('cycle', 'MOYEN');
    await fixture.whenStable();
    const etiquette = fixture.nativeElement.querySelector('.etiquette-classe');
    expect(etiquette.classList).toContain('moyen');
    expect(etiquette.textContent.trim()).toBe('Les Baobabs');
  });
});

describe('initiales', () => {
  it.each([
    ['Aïssatou DIALLO', 'AD'],
    ['Fatou Binetou SY', 'FS'],
    ['directeur.a', 'DA'],
    ['SENE Rokhaya · …0001', 'SR'],
    ['Élodie', 'É'],
    ['', ''],
  ])('%s : %s', (nom, attendu) => {
    expect(initiales(nom)).toBe(attendu);
  });
});

describe('MenuActions', () => {
  it('relie le bouton nommé à son panneau, qui contient les actions projetées', async () => {
    let choix = 0;
    @Component({
      imports: [MenuActions],
      template: `<ecole-menu-actions libelle="Autres actions : 4e A"
        ><button type="button" (click)="choisir()">
          Supprimer
        </button></ecole-menu-actions
      >`,
    })
    class Hote {
      choisir() {
        choix++;
      }
    }
    const fixture = TestBed.createComponent(Hote);
    await fixture.whenStable();
    const racine = fixture.nativeElement as HTMLElement;
    const bouton = racine.querySelector('[data-testid="autres-actions"]')!;
    const panneau = racine.querySelector('[popover]')!;
    expect(bouton.getAttribute('aria-label')).toBe('Autres actions : 4e A');
    expect(bouton.getAttribute('popovertarget')).toBe(panneau.id);
    panneau.querySelector('button')!.click();
    expect(choix).toBe(1);
  });
});

describe('FriseAnnee', () => {
  async function frise(aujourdhui: string) {
    const fixture = TestBed.createComponent(FriseAnnee);
    fixture.componentRef.setInput('debut', '2026-10-05');
    fixture.componentRef.setInput('fin', '2027-07-02');
    fixture.componentRef.setInput('aujourdhui', aujourdhui);
    fixture.componentRef.setInput('periodes', [
      { libelle: 'Semestre 1', debut: '2026-10-05', fin: '2027-02-14' },
      { libelle: 'Semestre 2', debut: '2027-02-15', fin: '2027-07-02' },
    ]);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('situe aujourd’hui et le dit en une phrase', async () => {
    const racine = await frise('2027-01-01');
    const repere = racine.querySelector<HTMLElement>('.aujourdhui')!;
    expect(parseFloat(repere.style.left)).toBeCloseTo(32.5, 0);
    expect(racine.querySelector('.en-cours')?.textContent).toContain(
      'Semestre 1',
    );
    expect(
      racine.querySelector('[role="img"]')?.getAttribute('aria-label'),
    ).toContain('Semestre 1, jusqu');
    // D'octobre à juin : juillet, deux jours, n'a pas la place de son nom.
    expect(racine.querySelectorAll('.mois span')).toHaveLength(9);
  });

  it('hors de l’année, n’affiche pas de repère', async () => {
    const racine = await frise('2027-08-15');
    expect(racine.querySelector('.aujourdhui')).toBeNull();
  });
});
