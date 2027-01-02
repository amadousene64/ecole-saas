import {
  APIRequestContext,
  expect as expectBase,
  test,
} from '@playwright/test';
import { verifierAccessibilite } from './accessibilite';
import {
  autreAction,
  COMPTES_E2E,
  ENSEIGNANT_E2E_ID,
  entetesDirecteurE2E,
  exigerInfra,
  garantirClasseE2E,
  garantirMatieresE2E,
  lienMenu,
  seConnecter,
  URL_API,
} from './support';

// Scénarios de enseignant.e2e (école E2E), dans l'ordre et sur un seul worker : chacun l'affecte
// puis termine son affectation, et « Mes classes » commence par un enseignant sans classe. En
// parallèle, l'un verrait les affectations de l'autre.
// 1. Affectations et périmètre : la direction l'affecte à une matière d'une classe ; il la voit
//    aussitôt dans « Mes classes » ; la fin d'affectation la lui retire aussitôt.
// 2. Emploi du temps et séances : la direction publie la semaine type d'une classe de 6e ;
//    l'enseignant voit sa séance du jour (demi-journée du CP dont il est titulaire), la voit
//    annulée puis rétablie. Rejouable : une nouvelle version vaut à partir de demain.
exigerInfra();
test.describe.configure({ mode: 'default' });

const expect = expectBase.configure({ timeout: 15_000 });

/** Créneau de fin de journée, tous les jours : la séance du jour existe quel que soit le jour. */
const DEBUT = '19:30';
const FIN = '20:00';
const CLASSE_6E = 'E2E 6e';

type Json = Record<string, unknown>;

/** Affectation créée par le scénario, terminée dans `afterEach`. */
let aTerminer: { entetes: Record<string, string>; affectation: Json } | null =
  null;

/** L'élément cherché, ou un échec explicite. */
function trouver<T>(liste: T[], filtre: (x: T) => boolean, quoi: string): T {
  const trouve = liste.find(filtre);
  expect(trouve, quoi).toBeTruthy();
  return trouve as T;
}

async function lire<T>(
  request: APIRequestContext,
  chemin: string,
  entetes: Record<string, string>,
): Promise<T> {
  const r = await request.get(`${URL_API}${chemin}`, { headers: entetes });
  expect(r.ok(), chemin).toBe(true);
  return (await r.json()) as T;
}

/** Créneau de 19 h 30 tous les jours dans la grille du cycle (créé s'il manque). */
async function garantirCreneau(
  request: APIRequestContext,
  entetes: Record<string, string>,
  codeCycle: string,
): Promise<void> {
  const cycles = await lire<Json[]>(request, '/api/v1/cycles', entetes);
  const cycle = trouver(cycles, (c) => c['code'] === codeCycle, codeCycle);
  const creneaux = await lire<Json[]>(
    request,
    `/api/v1/cycles/${cycle['id']}/creneaux`,
    entetes,
  );
  if (creneaux.some((c) => String(c['debut']).startsWith(DEBUT))) {
    return;
  }
  const r = await request.post(
    `${URL_API}/api/v1/cycles/${cycle['id']}/creneaux`,
    {
      headers: entetes,
      data: {
        debut: DEBUT,
        fin: FIN,
        jours: [
          'MONDAY',
          'TUESDAY',
          'WEDNESDAY',
          'THURSDAY',
          'FRIDAY',
          'SATURDAY',
          'SUNDAY',
        ],
      },
    },
  );
  expect(r.status(), `Créneau ${codeCycle}`).toBe(201);
}

/** Classe de 6e de l'école E2E (moyen : appel par séance). */
async function garantirSixieme(
  request: APIRequestContext,
  entetes: Record<string, string>,
): Promise<void> {
  const classes = await lire<Json[]>(request, '/api/v1/classes', entetes);
  if (classes.some((c) => c['nom'] === CLASSE_6E)) {
    return;
  }
  const annee = await lire<Json>(
    request,
    '/api/v1/annees-scolaires/en-cours',
    entetes,
  );
  const niveaux = await lire<Json[]>(request, '/api/v1/niveaux', entetes);
  const r = await request.post(`${URL_API}/api/v1/classes`, {
    headers: entetes,
    data: {
      anneeId: annee['id'],
      niveauId: trouver(niveaux, (n) => n['code'] === '6E', 'Niveau 6E')['id'],
      nom: CLASSE_6E,
      capacite: 40,
    },
  });
  expect(r.status(), 'Classe de 6e E2E').toBe(201);
}

/** Enseignant.e2e titulaire du CP E2E à partir d'aujourd'hui ; renvoie l'affectation. */
async function affecterTitulaire(
  request: APIRequestContext,
  entetes: Record<string, string>,
  classe: string,
): Promise<Json> {
  const annee = await lire<Json>(
    request,
    '/api/v1/annees-scolaires/en-cours',
    entetes,
  );
  const classes = await lire<Json[]>(request, '/api/v1/classes', entetes);
  const classeId = trouver(classes, (c) => c['nom'] === classe, classe)['id'];
  const r = await request.post(`${URL_API}/api/v1/affectations`, {
    headers: entetes,
    data: {
      type: 'TITULAIRE',
      anneeId: annee['id'],
      utilisateurId: ENSEIGNANT_E2E_ID,
      classeId,
      debut: new Date().toLocaleDateString('sv-SE'),
    },
  });
  expect(r.status(), 'Titulaire du CP E2E').toBe(201);
  return ((await r.json()) as Json[])[0];
}

/** Séance de 19 h 30 du CP aujourd'hui : rétablie si une exécution précédente l'a laissée annulée. */
async function seanceDuJourPrevue(
  request: APIRequestContext,
  entetes: Record<string, string>,
  classe: string,
): Promise<void> {
  const jour = new Date().toLocaleDateString('sv-SE');
  const seances = await lire<Json[]>(
    request,
    `/api/v1/seances?date=${jour}`,
    entetes,
  );
  const seance = trouver(
    seances,
    (x) => x['classe'] === classe && String(x['debut']).startsWith(DEBUT),
    `Séance de ${DEBUT} du ${classe}`,
  );
  if (seance['statut'] === 'ANNULEE') {
    const r = await request.delete(
      `${URL_API}/api/v1/seances/${seance['id']}/annulation`,
      { headers: { ...entetes, 'If-Match': `"${seance['version']}"` } },
    );
    expect(r.ok(), 'Séance rétablie').toBe(true);
  }
}

async function terminer(
  request: APIRequestContext,
  entetes: Record<string, string>,
  affectation: Json,
): Promise<void> {
  await request.post(
    `${URL_API}/api/v1/affectations/${affectation['id']}/fin`,
    {
      headers: { ...entetes, 'If-Match': `"${affectation['version']}"` },
      data: {},
    },
  );
}

// Après le scénario, même en échec ou au-delà du délai (le `request` du test est alors fermé) :
// une affectation laissée en place donnerait une classe à l'enseignant dans « Mes classes ».
test.afterEach(async ({ request }) => {
  if (aTerminer) {
    await terminer(request, aTerminer.entetes, aTerminer.affectation);
    aTerminer = null;
  }
});

test('la direction affecte un enseignant : « Mes classes » suit l’affectation, sa fin vaut aussitôt', async ({
  page,
  browser,
  request,
}) => {
  const classe = await garantirClasseE2E(request);
  await garantirMatieresE2E(request);

  // L'enseignant se présente une première fois : sans affectation, aucune classe.
  await seConnecter(page, COMPTES_E2E.enseignant);
  await lienMenu(page, 'Mes classes').click();
  await expect(page.getByTestId('aucune-classe')).toBeVisible();
  await verifierAccessibilite(page, 'Mes classes (aucune)');

  // La direction l'affecte (backoffice, second navigateur).
  const contexteDirection = await browser.newContext({
    baseURL: 'http://localhost:4200',
  });
  const direction = await contexteDirection.newPage();
  try {
    await seConnecter(direction, COMPTES_E2E.directeur);
    await lienMenu(direction, 'Affectations').click();
    await expect(direction.getByTestId('table-affectations')).toBeVisible();
    await verifierAccessibilite(direction, 'Affectations');

    await direction.getByTestId('nouvelle-affectation').click();
    await expect(direction.getByTestId('modale-affectation')).toBeVisible();
    await direction.getByTestId('champ-personne').click();
    // Il s'est déjà connecté : l'annuaire porte son nom.
    await direction
      .getByRole('option', { name: /FICTIF E2E Enseignant/ })
      .click();
    await direction.getByTestId('champ-classe-affectation').click();
    await direction.getByRole('option', { name: classe, exact: true }).click();
    await direction.getByTestId('champ-matiere-affectation').click();
    await direction.getByRole('option', { name: 'Mathématiques' }).click();
    await verifierAccessibilite(direction, 'Modale : nouvelle affectation');
    await direction.getByTestId('enregistrer-affectation').click();
    const ligne = direction.getByTestId(
      `affectation-Mathématiques · ${classe}`,
    );
    await expect(ligne).toContainText('En cours');
    await expect(ligne).toContainText('FICTIF E2E Enseignant');

    // Aussitôt : la classe apparaît chez l'enseignant, avec ses élèves.
    await page.bringToFront();
    await page.reload();
    const carte = page.getByTestId(`voir-eleves-${classe}`);
    await expect(carte).toBeVisible();
    await carte.click();
    await expect(page.getByTestId('table-eleves-classe')).toBeVisible();
    await verifierAccessibilite(page, 'Mes classes : élèves');

    // Fin d'affectation confirmée (commencée aujourd'hui : annulée, sans trace dans la liste).
    await direction.bringToFront();
    await (await autreAction(ligne, /Terminer/)).click();
    await verifierAccessibilite(
      direction,
      'Confirmation : terminer une affectation',
    );
    await direction.getByTestId('confirmer-action').click();
    await expect(ligne).toHaveCount(0);
  } finally {
    await contexteDirection.close();
  }

  // Aussitôt : plus de classe, et l'API refuse la liste des élèves.
  await page.reload();
  await expect(page.getByTestId('aucune-classe')).toBeVisible();
});

test('la direction publie l’emploi du temps ; l’enseignant voit sa séance, annulée puis rétablie', async ({
  page,
  browser,
  request,
}) => {
  // Le rétablissement n'est possible qu'avant le début de la séance (19 h 30, heure de Dakar).
  const heureDakar = new Date().getUTCHours();
  test.skip(
    heureDakar >= 19,
    'Séance du jour à 19 h 30 : scénario à lancer avant 19 h.',
  );

  const entetes = await entetesDirecteurE2E(request);
  await garantirMatieresE2E(request);
  const cp = await garantirClasseE2E(request);
  await garantirSixieme(request, entetes);
  await garantirCreneau(request, entetes, 'ELEMENTAIRE');
  await garantirCreneau(request, entetes, 'MOYEN');
  const affectation = await affecterTitulaire(request, entetes, cp);
  aTerminer = { entetes, affectation };
  await seanceDuJourPrevue(request, entetes, cp);

  const contexteDirection = await browser.newContext({
    baseURL: 'http://localhost:4200',
  });
  const direction = await contexteDirection.newPage();
  try {
    // --- La direction publie l'emploi du temps de la 6e (nouvelle version à partir de demain).
    await seConnecter(direction, COMPTES_E2E.directeur);
    await lienMenu(direction, 'Emploi du temps').click();
    // Une liste sans option (classes pas encore chargées) ne s'ouvre pas : attendre que la
    // première classe soit choisie.
    await expect(direction.getByTestId('filtre-classe-edt')).toHaveText(/\S/);
    await direction.getByTestId('filtre-classe-edt').click();
    await direction
      .getByRole('option', { name: CLASSE_6E, exact: true })
      .click();
    await expect(direction.getByTestId('grille-edt')).toBeVisible();
    await verifierAccessibilite(direction, 'Emploi du temps');
    await direction.getByTestId('modifier-emploi-du-temps').click();
    // Rejouable dans la journée : la version de demain publiée par une exécution précédente a
    // déjà ce cours, on le retire avant de l'ajouter (sinon EDT_CONFLIT_CLASSE).
    const retirer = direction
      .getByTestId(`case-MONDAY-${DEBUT}`)
      .getByRole('button', { name: /^Retirer/ });
    while ((await retirer.count()) > 0) {
      await retirer.first().click();
    }
    await direction.getByTestId(`ajouter-MONDAY-${DEBUT}`).click();
    await expect(direction.getByTestId('modale-cours')).toBeVisible();
    await direction.getByTestId('champ-cours-matiere').click();
    await direction.getByRole('option', { name: 'Mathématiques' }).click();
    await direction.getByTestId('champ-cours-groupe').fill('Groupe 1');
    await verifierAccessibilite(direction, 'Modale : ajouter un cours');
    await direction.getByTestId('ajouter-cours').click();
    await expect(direction.getByTestId(`case-MONDAY-${DEBUT}`)).toContainText(
      'Mathématiques',
    );
    await direction.getByTestId('publier-emploi-du-temps').click();
    await direction.getByTestId('confirmer-action').click();
    await expect(direction.getByTestId(`case-MONDAY-${DEBUT}`)).toContainText(
      'Groupe 1',
    );

    // --- L'enseignant voit sa séance du jour (après-midi du CP, dont il est titulaire).
    await page.bringToFront();
    await seConnecter(page, COMPTES_E2E.enseignant);
    await lienMenu(page, 'Mes séances').click();
    const maSeance = page.getByTestId(`ma-seance-${cp}-${DEBUT}`);
    await expect(maSeance).toBeVisible();
    await verifierAccessibilite(page, 'Mes séances');

    // --- La direction l'annule (motif) : l'enseignant la voit annulée, sans le motif.
    // Une page en arrière-plan ralentit ses animations : un clic n'y est jamais « stable ».
    await direction.bringToFront();
    await lienMenu(direction, 'Séances').click();
    const ligne = direction.getByTestId(`seance-${cp}-${DEBUT}`);
    await expect(ligne).toBeVisible();
    await verifierAccessibilite(direction, 'Séances');
    await expect(ligne).toContainText('Prévue');
    await (await autreAction(ligne, /^Annuler/)).click();
    await direction.getByLabel(/Motif/).fill('Sortie pédagogique E2E');
    await verifierAccessibilite(direction, 'Confirmation : annuler une séance');
    await direction.getByTestId('confirmer-action').click();
    await expect(ligne).toContainText('Annulée');
    await expect(ligne).toContainText('Sortie pédagogique E2E');

    await page.reload();
    await expect(maSeance).toContainText('Annulée');
    await expect(maSeance).not.toContainText('Sortie pédagogique E2E');

    // --- Rétablie avant son début : l'enseignant la retrouve prévue.
    await direction.bringToFront();
    await ligne.getByRole('button', { name: /Rétablir/ }).click();
    await expect(ligne).toContainText('Prévue');
    await page.reload();
    await expect(maSeance).toContainText(/Prévue|Appel/);
  } finally {
    await contexteDirection.close().catch(() => undefined);
  }
});
