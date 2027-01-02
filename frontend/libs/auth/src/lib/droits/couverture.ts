import type { IdAction } from './table';
import type { RoleEcole } from './roles';

/**
 * Pour chaque méthode de service protégée côté serveur (relevée dans `docs/api/droits-serveur.json`
 * par `DroitsServeurTest`), ce qui la porte dans l'interface :
 * - `page` : la page qui la charge ou la déclenche (menu et garde de route) ;
 * - `action` : le bouton, l'onglet ou le champ qui la déclenche ;
 * - les deux : il faut avoir la page ET l'action ;
 * - `exception` : la méthode n'est (volontairement ou provisoirement) portée par aucun écran, avec la
 *   raison. `sauf` limite l'exception à certains rôles (les autres doivent avoir l'écran).
 * - `lecture: true` : malgré l'absence de `@Transactional(readOnly = true)` (la lecture est
 *   journalisée), c'est une lecture, pas un droit d'écriture.
 *
 * `droits-serveur.spec.ts` vérifie, pour chaque rôle : (1) l'interface ne montre jamais ce que le
 * serveur refuse ; (2) tout droit d'ÉCRITURE du serveur est accessible par l'interface, sinon une
 * exception documentée ici ; (3) chaque page du menu est portée par au moins une méthode serveur
 * autorisée au rôle. Une méthode serveur ajoutée sans entrée ici fait échouer ce test.
 */
export interface Cible {
  /** Une page, ou plusieurs quand le même écran existe dans deux applications. */
  page?: string | readonly string[];
  action?: IdAction;
  lecture?: boolean;
  exception?: { raison: string; sauf?: readonly RoleEcole[] };
}

/** Le même suivi dans l'administration et dans la vie scolaire. */
const PAGES_SUIVI = ['appels', 'appels-surveillance'];
const PAGES_APPEL = ['mes-seances', ...PAGES_SUIVI];

/** Pages d'une cible, sous forme de liste. */
export function pagesDe(cible: Cible): readonly string[] {
  return cible.page === undefined ? [] : [cible.page].flat();
}

const INTERNE = {
  raison:
    'API interne entre modules (ReferentielScolaire) : jamais appelée directement par un écran.',
};

export const COUVERTURE: Readonly<Record<string, Cible>> = {
  // --- Établissement : profil, images, années, périodes, calendrier ---
  'EtablissementService.lire': { page: 'etablissement' },
  'EtablissementService.modifier': {
    page: 'etablissement',
    action: 'etablissement.ecrire',
  },
  // Logo : directeur et secrétariat. Cachet et signature : directeur seul (masqués au secrétariat).
  'EtablissementService.deposerImage': {
    page: 'etablissement',
    action: 'etablissement.ecrire',
  },
  'EtablissementService.supprimerImage': {
    page: 'etablissement',
    action: 'etablissement.ecrire',
  },
  'AnneeScolaireService.lister': { page: 'annees' },
  'AnneeScolaireService.lire': { page: 'annees' },
  'AnneeScolaireService.enCours': { page: 'annees' },
  'AnneeScolaireService.creer': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  'AnneeScolaireService.modifier': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  'AnneeScolaireService.supprimer': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  // Ouverture et clôture d'une année : directeur seul.
  'AnneeScolaireService.ouvrir': {
    page: 'annees',
    action: 'etablissement.direction',
  },
  'AnneeScolaireService.cloturer': {
    page: 'annees',
    action: 'etablissement.direction',
  },
  'CalendrierService.lister': { page: 'annees' },
  'CalendrierService.ajouter': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  'CalendrierService.modifier': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  'CalendrierService.supprimer': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  'PeriodeService.lister': { page: 'annees' },
  'PeriodeService.generer': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },
  'PeriodeService.modifier': {
    page: 'annees',
    action: 'etablissement.ecrire',
  },

  // --- Marque publique : pages de connexion Keycloak, sans compte (nom, ville, phrase, logo) ---
  'MarquePubliqueService.marque': {
    exception: {
      raison:
        'Marque affichée sur la page de connexion Keycloak, avant toute authentification : appelée par le thème Keycloak, jamais par une application (aucun rôle).',
    },
  },
  'MarquePubliqueService.logo': {
    exception: {
      raison:
        'Logo seul (jamais cachet ni signature) affiché sur la page de connexion Keycloak, avant toute authentification : appelé par le thème Keycloak, jamais par une application.',
    },
  },

  // --- Établissement : structure (cycles, niveaux, séries, options) ---
  'CycleService.lister': { page: 'structure' },
  // Paramètres de notation des cycles : directeur seul.
  'CycleService.modifier': {
    page: 'structure',
    action: 'etablissement.direction',
  },
  'NiveauService.lister': { page: 'structure' },
  'NiveauService.lire': { page: 'structure' },
  'NiveauService.creer': { page: 'structure', action: 'etablissement.ecrire' },
  'NiveauService.modifier': {
    page: 'structure',
    action: 'etablissement.ecrire',
  },
  'NiveauService.supprimer': {
    page: 'structure',
    action: 'etablissement.ecrire',
  },
  'NiveauService.definirSeries': {
    page: 'structure',
    action: 'etablissement.ecrire',
  },
  // --- Affectations du personnel ---
  'AffectationService.lister': { page: 'affectations' },
  'AffectationService.creer': {
    page: 'affectations',
    action: 'affectations.gerer',
  },
  'AffectationService.changerPeriode': {
    page: 'affectations',
    action: 'affectations.gerer',
  },
  'AffectationService.terminer': {
    page: 'affectations',
    action: 'affectations.gerer',
  },
  'AnnuairePersonnel.affectables': { page: 'affectations' },
  // « Mes classes » de l'enseignant (le surveillant y a droit côté serveur : écran avec l'appel).
  'AffectationService.miennes': { page: 'mes-classes' },
  // --- Emploi du temps ---
  'EmploiDuTempsService.semaine': { page: 'emploi-du-temps' },
  'EmploiDuTempsService.publier': {
    page: 'emploi-du-temps',
    action: 'emploidutemps.gerer',
  },
  'EmploiDuTempsService.maSemaine': { page: 'mes-seances' },
  'SeanceService.duJour': { page: 'seances' },
  'SeanceService.joursNonTravailles': { page: 'seances' },
  'SeanceService.annuler': { page: 'seances', action: 'emploidutemps.gerer' },
  'SeanceService.retablir': { page: 'seances', action: 'emploidutemps.gerer' },
  'SeanceService.designerRemplacant': {
    page: 'seances',
    action: 'emploidutemps.gerer',
  },
  'SeanceService.retirerRemplacant': {
    page: 'seances',
    action: 'emploidutemps.gerer',
  },
  'SeanceService.annulerEnMasse': {
    page: 'seances',
    action: 'emploidutemps.gerer',
  },
  'SeanceService.declarerJourNonTravaille': {
    page: 'seances',
    action: 'emploidutemps.gerer',
  },
  'SeanceService.deMesCycles': { page: 'seances-surveillance' },
  'SeanceService.signalerAbsenceEnseignant': { page: 'seances-surveillance' },
  'SeanceService.miennes': { page: 'mes-seances' },
  // Appel d'une séance, ouvert depuis « Mes séances » (enseignant) ou « Appels du jour ».
  'AppelService.miens': { page: 'mes-seances' },
  'AppelService.feuille': { page: PAGES_APPEL },
  'AppelService.faire': { page: PAGES_APPEL },
  'AppelService.corriger': { page: PAGES_APPEL },
  // Suivi : les appels de la journée, puis les contacts d'un absent (lecture journalisée).
  'SuiviAppelsService.duJour': { page: PAGES_SUIVI },
  'NotificationService.duJour': { page: 'notifications' },
  'ReglageNotificationsService.lire': { page: 'notifications' },
  'ReglageNotificationsService.regler': { page: 'notifications' },
  'SuiviAppelsService.contacts': { page: PAGES_SUIVI },
  // Mode d'appel du cycle, réglé depuis « Matières et horaires » : directeur seul.
  'CycleService.reglerAppel': {
    page: 'enseignements',
    action: 'etablissement.direction',
  },
  // Lectures et contrôles entre modules.
  'SeancesScolairesService.seance': { exception: INTERNE },
  'SeancesScolairesService.verrouiller': { exception: INTERNE },
  'SeancesScolairesService.aMaCharge': { exception: INTERNE },
  'SeanceService.pourAppel': { exception: INTERNE },
  'SeanceService.aSurveiller': { exception: INTERNE },
  'SeanceService.surveille': { exception: INTERNE },
  'SeancesScolairesService.aSurveiller': { exception: INTERNE },
  'SeancesScolairesService.surveille': { exception: INTERNE },
  'ContactsEleveService.aJoindre': { exception: INTERNE },
  'ContactsEleveService.correspondants': { exception: INTERNE },
  'SeancesScolairesService.tenues': { exception: INTERNE },
  'ElevesDeClasseService.inscriptionsDe': { exception: INTERNE },
  'ElevesDeClasseService.inscrits': { exception: INTERNE },
  'ElevesDeClasseService.parInscriptions': { exception: INTERNE },
  'ReferentielScolaireService.cycles': { exception: INTERNE },
  'ReferentielScolaireService.creneaux': { exception: INTERNE },
  'ReferentielScolaireService.salles': { exception: INTERNE },
  'ReferentielScolaireService.joursChomes': { exception: INTERNE },
  'AffectationsScolairesService.enseignantsLe': { exception: INTERNE },
  'AffectationsScolairesService.noms': { exception: INTERNE },
  'AffectationsScolairesService.mesCyclesSurveilles': { exception: INTERNE },
  'AffectationsScolairesService.matiereUtilisee': { exception: INTERNE },
  'UtilisationEmploiDuTemps.matiereUtilisee': { exception: INTERNE },
  'UtilisationEmploiDuTemps.creneauUtilise': { exception: INTERNE },
  'UtilisationEmploiDuTemps.classeUtilisee': { exception: INTERNE },
  'UtilisationEmploiDuTemps.optionUtilisee': { exception: INTERNE },
  // --- Matières et grille horaire des cycles ---
  'CoefficientService.lister': { page: 'enseignements' },
  'CoefficientService.definir': {
    page: 'enseignements',
    action: 'notation.ecrire',
  },
  'MatiereService.lister': { page: 'enseignements' },
  'MatiereService.creer': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'MatiereService.modifier': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'MatiereService.supprimer': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'MatiereService.ajouterModele': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'CreneauService.lister': { page: 'enseignements' },
  'CreneauService.creer': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'CreneauService.modifier': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'CreneauService.supprimer': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'CreneauService.copier': {
    page: 'enseignements',
    action: 'enseignements.ecrire',
  },
  'SerieService.lister': { page: 'structure' },
  'SerieService.lire': { page: 'structure' },
  'SerieService.creer': { page: 'structure', action: 'etablissement.ecrire' },
  'SerieService.modifier': {
    page: 'structure',
    action: 'etablissement.ecrire',
  },
  'SerieService.supprimer': {
    page: 'structure',
    action: 'etablissement.ecrire',
  },
  'OptionEnseignementService.lister': { page: 'classes' },
  'OptionEnseignementService.creer': {
    exception: {
      raison:
        "Pas encore d'écran des options d'enseignement (elles servent aux emplois du temps et aux notes, modules à venir).",
    },
  },
  'OptionEnseignementService.modifier': {
    exception: {
      raison:
        "Pas encore d'écran des options d'enseignement (modules à venir).",
    },
  },
  'OptionEnseignementService.supprimer': {
    exception: {
      raison:
        "Pas encore d'écran des options d'enseignement (modules à venir).",
    },
  },

  // --- Établissement : classes et salles ---
  'ClasseService.lister': { page: 'classes' },
  'ClasseService.lire': { page: 'classes' },
  'ClasseService.options': { page: 'classes' },
  'ClasseService.creer': { page: 'classes', action: 'etablissement.ecrire' },
  'ClasseService.modifier': { page: 'classes', action: 'etablissement.ecrire' },
  'ClasseService.supprimer': {
    page: 'classes',
    action: 'etablissement.ecrire',
  },
  'ClasseService.definirOptions': {
    exception: {
      raison:
        "Pas encore d'écran des options d'une classe (liées aux options d'enseignement, modules à venir).",
    },
  },
  'SalleService.lister': { page: 'classes' },
  'SalleService.lire': { page: 'classes' },
  'SalleService.creer': { page: 'classes', action: 'etablissement.ecrire' },
  'SalleService.modifier': { page: 'classes', action: 'etablissement.ecrire' },
  'SalleService.supprimer': { page: 'classes', action: 'etablissement.ecrire' },
  'ReferentielScolaireService.annee': { exception: INTERNE },
  'ReferentielScolaireService.anneeEnCours': { exception: INTERNE },
  'ReferentielScolaireService.classe': { exception: INTERNE },
  'ReferentielScolaireService.classes': { exception: INTERNE },
  'ReferentielScolaireService.nomsClasses': { exception: INTERNE },
  'ReferentielScolaireService.parametresNotation': { exception: INTERNE },
  'ReferentielScolaireService.periodes': { exception: INTERNE },
  'ReferentielScolaireService.niveaux': { exception: INTERNE },
  'ReferentielScolaireService.anneesEtCyclesDesClasses': { exception: INTERNE },
  'ReferentielScolaireService.matieres': { exception: INTERNE },

  // --- Tableau de bord de la direction (accueil du directeur) ---
  'TableauDeBordService.direction': {
    page: 'accueil-backoffice',
    action: 'statistiques.voir',
  },
  'StatistiquesInscriptionService.effectifs': {
    page: 'accueil-backoffice',
    action: 'statistiques.voir',
  },
  'StatistiquesInscriptionService.suivi': {
    page: 'accueil-backoffice',
    action: 'statistiques.voir',
  },
  'StatistiquesInscriptionService.inscriptionsParSemaine': {
    page: 'accueil-backoffice',
    action: 'statistiques.voir',
  },

  // --- Élèves et inscriptions ---
  'EleveService.rechercher': { page: 'eleves' },
  'EleveService.lire': { page: 'eleves' },
  'AssiduiteService.deLEleve': {
    page: 'eleves',
    action: 'eleves.assiduite.voir',
  },
  'EleveService.creer': { page: 'eleves-nouveau', action: 'eleves.creer' },
  // Assistant d'inscription (page « Nouvel élève ») : brouillon enregistré à chaque étape.
  'BrouillonInscriptionService.ouvrir': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'BrouillonInscriptionService.lister': {
    page: 'eleves',
    action: 'eleves.creer',
  },
  'BrouillonInscriptionService.lire': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'BrouillonInscriptionService.enregistrer': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'BrouillonInscriptionService.abandonner': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'BrouillonInscriptionService.finaliser': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'PieceService.deposerDansBrouillon': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'PieceService.listerDuBrouillon': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'PieceService.supprimerDuBrouillon': {
    page: 'eleves-nouveau',
    action: 'eleves.creer',
  },
  'EleveService.modifier': { page: 'eleves', action: 'eleves.ecrire' },
  'EleveService.deposerPhoto': {
    exception: {
      raison:
        "Pas encore d'écran pour la photo de l'élève (la fiche ne l'affiche pas encore).",
    },
  },
  'EleveService.supprimerPhoto': {
    exception: {
      raison:
        "Pas encore d'écran pour la photo de l'élève (la fiche ne l'affiche pas encore).",
    },
  },
  'EleveService.supprimer': {
    exception: {
      raison:
        "Suppression logique d'un élève créé par erreur (directeur seul) : rare, pas d'écran dédié pour l'instant.",
    },
  },
  'EleveService.moi': {
    exception: {
      raison:
        "Fiche de l'élève connecté : écran à venir dans l'espace parent (l'élève n'a pas encore de fiche).",
    },
  },
  'ImportElevesService.analyser': { page: 'import', action: 'eleves.importer' },
  'ImportElevesService.importer': { page: 'import', action: 'eleves.importer' },
  'InscriptionService.inscrire': { page: 'eleves', action: 'eleves.ecrire' },
  'InscriptionService.valider': { page: 'eleves', action: 'eleves.ecrire' },
  'InscriptionService.modifier': { page: 'eleves', action: 'eleves.ecrire' },
  // Transfert, abandon : secrétariat et directeur ; radiation : directeur seul (action dédiée).
  'InscriptionService.sortir': { page: 'eleves', action: 'eleves.ecrire' },
  'InscriptionService.historique': {
    page: 'eleves',
    action: 'eleves.scolarite.voir',
  },
  'InscriptionService.lire': {
    page: 'eleves',
    action: 'eleves.scolarite.voir',
  },
  'InscriptionService.elevesDeLaClasse': {
    page: 'eleves',
    action: 'eleves.scolarite.voir',
  },
  // Étape Scolarité de l'assistant et colonne « Inscrits » de la liste des classes.
  'InscriptionService.remplissage': {
    page: 'eleves',
    action: 'eleves.scolarite.voir',
  },

  // --- Responsables, liens, codes d'activation ---
  'LienParentalService.lister': {
    page: 'eleves',
    action: 'eleves.responsables.voir',
  },
  'LienParentalService.fratrie': {
    page: 'eleves',
    action: 'eleves.responsables.voir',
  },
  'LienParentalService.ajouter': { page: 'eleves', action: 'eleves.ecrire' },
  'LienParentalService.modifier': { page: 'eleves', action: 'eleves.ecrire' },
  'LienParentalService.supprimer': { page: 'eleves', action: 'eleves.ecrire' },
  'LienParentalService.definirAccesEspaceParent': {
    page: 'eleves',
    action: 'eleves.acces-parent',
  },
  'LienParentalService.enfantsDuParentConnecte': { page: 'enfants' },
  'ResponsableService.lire': { page: 'eleves', action: 'eleves.ecrire' },
  'ResponsableService.rechercherParNom': {
    page: 'eleves',
    action: 'eleves.ecrire',
  },
  'ResponsableService.rechercherParTelephone': {
    page: 'eleves',
    action: 'eleves.ecrire',
  },
  'ResponsableService.creer': { page: 'eleves', action: 'eleves.ecrire' },
  'ResponsableService.modifier': { page: 'eleves', action: 'eleves.ecrire' },
  'ResponsableService.delierCompte': {
    exception: {
      raison:
        "Délier le compte d'un responsable (directeur seul) : sera porté par la page « Comptes parents » (issue #44).",
    },
  },
  'ActivationService.emettrePourEleve': {
    page: 'eleves',
    action: 'eleves.ecrire',
  },
  'ActivationService.emettrePourResponsable': {
    page: 'eleves',
    action: 'eleves.ecrire',
  },
  'ActivationService.activer': {
    exception: {
      raison:
        "Activation par le parent ou l'élève lui-même, avec le code de l'école : écran de l'espace parent, ouvert à tout compte connecté (aucun rôle exigé).",
    },
  },

  // --- Dossier : données sensibles, pièces ---
  // Lecture du contenu : journalisée (donc non « readOnly ») mais c'est une lecture.
  'DossierSensibleService.lire': {
    page: 'eleves',
    action: 'eleves.sensible.lire',
    lecture: true,
  },
  'DossierSensibleService.etat': {
    page: 'eleves',
    action: 'eleves.sensible.etat',
  },
  'DossierSensibleService.modifier': {
    page: 'eleves',
    action: 'eleves.ecrire',
  },
  'PieceService.lister': { page: 'eleves', action: 'eleves.pieces.voir' },
  'PieceService.deposer': { page: 'eleves', action: 'eleves.ecrire' },
  'PieceService.supprimer': { page: 'eleves', action: 'eleves.ecrire' },
  // Ouverture d'une pièce : journalisée ; le certificat médical se limite au directeur et au
  // censeur (action dédiée dans la fiche).
  'PieceService.url': {
    page: 'eleves',
    action: 'eleves.pieces.voir',
    lecture: true,
  },

  // --- Paramètres d'inscription ---
  'ParametresInscriptionService.lire': {
    exception: {
      raison:
        "Pas encore d'écran du format du matricule et de la politique de capacité (à venir dans les paramètres).",
    },
  },
  'ParametresInscriptionService.modifier': {
    exception: {
      raison:
        "Pas encore d'écran du format du matricule et de la politique de capacité (directeur seul, à venir dans les paramètres).",
    },
  },
};
