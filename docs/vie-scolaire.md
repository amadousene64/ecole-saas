# Vie scolaire : plan et décisions

Plan validé le 22/11/2026. Sources : `docs/conception/` (circuit du billet, hors-ligne,
notifications), maquettes 13 (tableau de bord du censeur), 17 (poste de surveillance), 18 (ticket
80 mm) et 19 (fil parent). Chaque PR ci-dessous met ce fichier à jour si une décision change.

## Modules

| Module | Contenu |
|---|---|
| `etablissement` | Matières, grille horaire par cycle, mode d'appel par cycle (demi-journée ou séance) |
| `personnel` | Affectations enseignant ↔ classe × matière par année ; surveillant ↔ cycles ; périmètres |
| `emploidutemps` | Emploi du temps de la semaine ; séances datées, annulées, remplaçant |
| `viescolaire` | Appel, présences, absences, retards, billets, justifications, convocations, règles |
| `communication` | Notifications (destinataire × canal × statut), préférences, Web Push, `SmsGateway`, fil parent |
| `statistique` | Indicateurs de présence (port public, agrégats seulement) |

`viescolaire` publie des événements de domaine ; `communication` les écoute et écrit dans l'outbox.

## Décisions

1. **Modules séparés** comme ci-dessus (règle 1 de CLAUDE.md).
2. **Billet hors ligne** (PR 9) : numéro provisoire avec l'identifiant du poste (`BE-P-02-0007`),
   ticket marqué « provisoire », validation par l'enseignant hors ligne « à confirmer » jusqu'à la
   synchronisation, qui attribue le numéro définitif et le QR signé.
3. **Impression** : ticket 80 mm et affichage à l'écran.
4. **Absences enregistrées à la séance.** Réglage par cycle « appel par demi-journée » (primaire :
   maître unique, pas d'emploi du temps par matière) ou « par séance ». Statistiques en
   demi-journées et en heures.
5. **Convocation au seuil de retards** : proposée seulement, confirmée par le surveillant ou le
   censeur, journalisée.
6. **Grille horaire par cycle** (validé le 22/11) : une école aux horaires communs saisit une grille
   et la copie vers les autres cycles.
7. **Matières et grille modifiables par la direction, le censeur et le secrétariat** (validé le
   22/11), à condition que toute création, modification ou suppression de matière ou de créneau
   soit tracée dans le journal d'audit (MATIERE_*, CRENEAU_*, GRILLE_COPIEE, avec l'avant et
   l'après d'une modification).

## Règles

**Notifications et accès parent**
- Aucune notification ni fil parent si `accesEspaceParent` est inactif ou si l'accès est bloqué par
  décision de justice (tests dédiés).
- La notification d'absence part à la **clôture de l'appel**, pas à chaque saisie ; un billet qui
  régularise ensuite envoie une notification de correction.
- Web Push : contenu générique (« Nouvelle information de l'école »), sans prénom. SMS minimal,
  événements proches regroupés, aucun SMS entre 21 h et 7 h, plafond de dépense par école.
- Web Push par l'API native du navigateur (`pushManager.subscribe`, gestionnaires `push` et
  `notificationclick` dans le worker), sans `@angular/service-worker` ni `SwPush`. Vérifier d'abord
  quel worker est réellement servi à l'espace parent.

**Billets**
- Après validation d'un billet : « retard autorisé, entré à HH:MM » (pas « présent »), pour garder
  le retard dans les statistiques et le seuil.
- Scan du QR par l'enseignant avec `BarcodeDetector` natif, secours par saisie du numéro, sans
  bibliothèque lourde. Le QR ne contient que l'identifiant du billet, un identifiant de clé
  (rotation) et la signature HMAC : aucune donnée personnelle.

**Droits et périmètres**
- Pièces de justification (souvent médicales) visibles seulement par la vie scolaire, le censeur et
  le directeur ; l'enseignant voit seulement « justifiée / non justifiée ».
- Surveillant limité aux cycles qui lui sont affectés (un, plusieurs ou tous).
- Enseignant limité à ses classes ; un remplaçant fait l'appel de la séance qu'il remplace.

**Périmètre et données visibles**
- Le périmètre (module `personnel`, PR 2) dit **quels élèves** chacun voit : toute l'école pour
  la direction, le censeur, le secrétariat et le comptable ; les classes affectées pour
  l'enseignant ; les classes des cycles affectés, pour l'année de l'affectation, pour le
  surveillant ; rien sans affectation. Un refus de périmètre répond `403 HORS_PERIMETRE`, identique
  pour un identifiant inexistant, hors périmètre ou d'une autre école.
- Il ne dit pas **quelles données** : chaque PR suivante écrit, pour ses données, ce que chaque rôle
  voit (ex. : le comptable ne voit ni absences ni justificatifs ; l'enseignant voit « justifiée / non
  justifiée », jamais la pièce).
- Déjà acté : enseignant et surveillant ne voient que l'inscription en cours (classe) ;
  l'historique d'inscriptions et les sorties sont réservés à la direction, au censeur et au
  secrétariat. La photo et le contact des responsables pour l'enseignant et le surveillant
  viendront avec l'appel (PR 4).
- Retirer un accès (affectation ou rôle) ne dépend jamais de Redis : la base est la référence, les
  caches du périmètre et des rôles vivent 2 minutes, Redis indisponible = lecture en base,
  invalidation écrite dans l'outbox avec le changement, tentée après le commit et rejouée jusqu'à
  réussite ; tant qu’elle attend (jusqu’au prochain passage du relais, toutes les 5 s, si Redis
  répond), le cache de cet utilisateur est ignoré.

**Appel et emploi du temps**
- Séance annulée : aucun appel attendu. Enseignant remplaçant : peut faire l'appel.
- Appel clos : l'enseignant corrige jusqu'à la fin de la journée ; ensuite seule la vie scolaire,
  avec motif et journal d'audit.

**Temps**
- Toute la logique métier datée (expiration des billets, alerte à 15 minutes, séances du jour,
  affectations en cours, purges) lit l'heure dans le `java.time.Clock` injecté (bean
  `HorlogeConfig`, fuseau `Africa/Dakar`) : jamais `now()` ni `CURRENT_DATE` en SQL (les dates
  sont passées en paramètre), jamais `Instant.now()` / `LocalDate.now()` directement. Une seule
  source de temps, et des tests qui avancent l'horloge au lieu d'attendre. Les écarts d'horloge
  entre la JVM et les conteneurs (issue #91) ne touchent plus alors la logique métier.
- Hors de cette règle, seulement le technique : délais de reprise du relais de l'outbox et
  compteur de génération du cache Redis.

**Conservation**
- Détail des absences purgé au plus tôt après la clôture des bulletins de l'année ; les totaux par
  période sont conservés avec le bulletin.

**Matières et créneaux**
- Dès qu'une matière ou un créneau est référencé (emploi du temps en PR 3, puis affectations,
  notes), sa suppression est **refusée** (409, code `MATIERE_UTILISEE` / `CRENEAU_UTILISE`) et
  l'écran propose la **désactivation** à la place. Chaque module qui y fait référence fournit un
  vérificateur d'utilisation (comme `VerificateurUtilisationClasse` pour les classes).
- Prévoir les coefficients par niveau, série et matière, et le barème du primaire
  (`docs/bulletins/regles-bulletins.md`, § 3) : ils viendront dans une table à part, clé
  (niveau, série, matière), sans changer la matière.

## PR 3 : emploi du temps (plan validé le 23/11/2026)

Module `emploidutemps` (nouveau), et compléments dans `etablissement` (mode d'appel, créneau
désactivable ; `ReferentielScolaire` lit aussi cycles, créneaux, salles, jours chômés et la salle
d'une classe) et dans `personnel` (`AffectationsScolaires` : enseignants en vigueur à une date,
noms). Toutes les dates du jour viennent du `Clock` injecté. L'assistant de mise en place
est reporté en **PR 3 bis** ; la PR 3 garde une saisie simple de la semaine type, classe par classe.

### Mode d'appel par cycle

- Réglage du cycle (`etablissement`) :
  - mode `DEMI_JOURNEE` ou `SEANCE` ;
  - **heure de séparation matin / après-midi**, réglable par cycle, 13 h par défaut.
- Valeurs par défaut : `DEMI_JOURNEE` pour l'élémentaire, `SEANCE` pour le moyen et le
  secondaire.
- Modifiable par la direction, journalisé (`MODE_APPEL_MODIFIE`). Un changement ne vaut que pour
  les séances pas encore générées.
- **Demi-journée (élémentaire)** : pas d'emploi du temps par matière.
  - Chaque jour de classe, une séance « matin » et une « après-midi » par classe.
  - Bornes : premier début et dernière fin des créneaux de cours du cycle, avant ou après l'heure
    de séparation.
  - Une demi-journée sans créneau de cours ne crée pas de séance.
  - Appel : le maître titulaire affecté à la date de la séance.
- **Séance (moyen, secondaire)** : une séance par cours de la semaine type. Appel : l'enseignant
  affecté à la classe et à la matière à la date de la séance.
- L'enseignant d'une séance n'est jamais recopié : il se déduit des affectations datées (PR 2).

### Semaine type et groupes

- Un **cours** : une classe, un jour, un créneau de cours de la grille de son cycle, une matière
  enseignée dans ce cycle, une salle facultative (à défaut, celle de la classe) et un **groupe
  facultatif** (demi-groupe : « Espagnol », « Arabe », « TP 1 »…).
  - Pas de groupe : toute la classe.
  - L'écran de gestion des groupes viendra plus tard. Le modèle et les contraintes les prévoient
    dès maintenant.
- **Versions** : les cours d'une classe sont regroupés dans une version datée. Elle vaut à partir
  de `valable_du`, et jusqu'à `valable_au` exclu quand une nouvelle version la remplace. Une
  seule version est en vigueur à une date.
- **Conflits refusés** à l'enregistrement :
  - même classe, même jour, même créneau (`EDT_CONFLIT_CLASSE`) : refusé si l'un des deux cours
    concerne toute la classe, ou si les deux ont le même groupe. Deux groupes différents peuvent
    partager un créneau ;
  - même salle à des heures qui se chevauchent un même jour (`EDT_CONFLIT_SALLE`) ;
  - même enseignant, d'après ses affectations à la date d'effet, à des heures qui se
    chevauchent (`EDT_CONFLIT_ENSEIGNANT`).
  - Une affectation créée plus tard n'est pas refusée pour autant : le conflit est signalé à
    l'écran.

### Séances du jour

- Une séance est datée et appartient à une classe. Elle porte :
  - le créneau, la matière, la salle et le groupe (mode « séance ») ;
  - ou `MATIN` / `APRES_MIDI` (mode « demi-journée ») ;
  - dans les deux cas : début, fin, statut (`PREVUE`, `ANNULEE`), cause et motif d'annulation,
    remplaçant éventuel.
- **Unicité en base** : `UNIQUE (tenant_id, classe_id, date, debut, groupe)`, groupe vide compris.
  La génération fait `INSERT … ON CONFLICT DO NOTHING`, sous la marque « journée générée »
  (une ligne par école et par date). Deux requêtes simultanées donnent une seule séance, sans
  erreur.
- **Moment de génération** : la première lecture des séances d'une date de l'année (jours passés
  compris, 7 jours au plus), ou une annulation, un remplacement, un jour non travaillé sur cette
  date. La génération est déterministe (versions de semaine type et affectations datées) : une
  journée passée se génère à l'identique à sa première lecture.
  - Seules la direction et le censeur génèrent une autre journée qu'aujourd'hui (lecture,
    annulation ou remplacement à l'avance). L'enseignant et le surveillant ne génèrent que la
    journée d'aujourd'hui ; un autre jour, l'enseignant ne voit que les séances déjà générées.
  - **Écart au plan** : pas de tâche planifiée à 5 h. Une tâche sans utilisateur ne passe pas les
    `@PreAuthorize` des lectures du référentiel, et il n'existe pas encore de contexte de
    sécurité « système » ; à créer (avec revue de sécurité) si les statistiques (PR 11) ont
    besoin des journées sans lecture.
- **Jours sans séance** : hors des dates de l'année, jour férié ou de vacances, jour absent des
  créneaux de la grille, jour déclaré non travaillé.
- **Calendrier modifié** (férié ou vacances ajoutés, modifiés ou retirés) : sur les journées déjà
  générées, à partir d'aujourd'hui, les séances d'un jour devenu chômé sont retirées (suppression
  logique), et celles d'un jour redevenu ouvré sont générées. Ce retrait publie
  `SeancesAnnulees` (PR 4, étape C).

### Annulations

- **Séance annulée** : aucun appel attendu, aucune absence comptée, la séance sort des
  statistiques de présence. Motif obligatoire, journalisé (`SEANCE_ANNULEE`).
  - Direction et censeur : une séance du jour ou à venir, pas encore terminée.
  - Surveillant : une séance du jour, pas encore terminée, dans les cycles qu'il surveille
    aujourd'hui (quels que soient ses autres rôles), motif « absence de l'enseignant » seulement.
  - Une séance qui a un remplaçant a lieu : elle ne s'annule pas pour « absence de l'enseignant »
    (`SEANCE_REMPLACEE`) ; on retire d'abord le remplaçant.
  - Le motif est lu par la vie scolaire : l'écran rappelle « N'indiquez pas de raison médicale ».
- **Rétablir** (direction, censeur) : tant que la séance n'a pas commencé ; jamais pour une
  séance d'un jour non travaillé ; refusé (`REMPLACANT_OCCUPE`) si, depuis l'annulation,
  un remplacement donnerait deux cours au même moment à celui qui fait la séance.
- **Annulation en masse** (direction, censeur), un jour donné, aujourd'hui ou plus tard :
  - pour toute l'école, un cycle, un enseignant ou une classe (grève, sortie…) ; une classe hors
    de l'année en cours ou une personne sans le rôle enseignant : 404 (`CLASSE_INTROUVABLE`,
    `ENSEIGNANT_INTROUVABLE`) ;
  - seulement les séances pas encore terminées : le jour non travaillé est la seule action qui
    annule toute la journée, appels compris ;
  - motif obligatoire, journalisée (`SEANCES_ANNULEES`).
- **Jour non travaillé** (direction, censeur) :
  - pour les fêtes décrétées au dernier moment (Korité, Tabaski, Tamkharit, Maouloud) ;
    utilisable le jour même ;
  - annule toutes les séances du jour, **même si un appel a déjà été fait** : les absences
    saisies sont neutralisées et aucune notification d'absence ne part ;
  - motif obligatoire, journalisé (`JOUR_NON_TRAVAILLE`) ;
  - le jour reste marqué : aucune séance n'y est plus générée.
- Chaque annulation (une séance, en masse ou jour non travaillé) publie l'événement
  `SeancesAnnulees` : date, identifiants des séances, et `jourNonTravaille` (vrai pour une
  journée déclarée non travaillée ou devenue chômée). Les notifications (PR 5) s'y abonneront, par
  l'outbox :
  - pour une séance annulée, l'appel est refusé ;
  - pour un jour non travaillé, les absences déjà saisies sont neutralisées et leurs
    notifications ne partent pas.

### Remplaçant

- Désigné par la direction ou le censeur, pour une séance du jour ou à venir. Journalisé
  (`SEANCE_REMPLACANT`).
- Il doit avoir le rôle enseignant dans l'école. Il est refusé s'il a déjà un cours au même
  moment (`REMPLACANT_OCCUPE`), qu'il s'agisse de ses propres séances ou d'un autre remplacement.
- Il fait l'appel de **cette séance seulement**. Il voit les élèves de la classe pour cette séance,
  le jour même (PR 4).
- Son périmètre ne s'élargit pas : la fiche d'un élève, les autres séances et les autres jours
  restent refusés (`HORS_PERIMETRE`).
- L'enseignant prévu ne fait plus l'appel de cette séance. Le remplaçant ne reçoit pas
  l'identifiant de l'enseignant qu'il remplace.
- Il ne se retire pas non plus si l'enseignant prévu remplace lui-même ailleurs au même moment
  (`REMPLACANT_OCCUPE`) : on change d'abord cet autre remplacement.
- Le remplaçant d'une séance passée ou terminée ne se retire plus (`SEANCE_TERMINEE`) : celui qui
  a fait l'appel ne change pas.

### Changement de la semaine type en cours d'année

- La première version d'une classe peut valoir dès aujourd'hui. Une nouvelle version prend effet
  au plus tôt **demain**. Les séances passées et celles d'aujourd'hui restent telles quelles.
- Une version future pas encore entrée en vigueur peut être remplacée : elle est retirée et
  journalisée.
- Journées futures déjà générées (par une annulation ou un remplacement à l'avance) :
  - les séances qui ne correspondent plus à la nouvelle version sont retirées (suppression
    logique, journalisée) ;
  - les nouvelles sont générées ;
  - une séance qui correspond encore (même jour, créneau, matière et groupe) garde son
    annulation ou son remplaçant.
- Changer les heures, les jours ou le type d'un créneau utilisé est refusé (`CRENEAU_UTILISE`) :
  on crée un nouveau créneau, puis une nouvelle version.

### Matière ou créneau utilisés

- Ports publics d'`etablissement` : `VerificateurUtilisationMatiere` et
  `VerificateurUtilisationCreneau`, sur le modèle de `VerificateurUtilisationClasse`.
  - `emploidutemps` les implémente : un élément cité par une version ou une séance, quelle que soit
    l'année, est utilisé.
  - `personnel` implémente celui des matières : une affectation cite la matière.
  - `emploidutemps` implémente aussi `VerificateurUtilisationClasse` : une classe qui a une
    version ou des séances ne se supprime plus.
- Supprimer un élément utilisé renvoie 409 `MATIERE_UTILISEE` ou `CRENEAU_UTILISE`. L'écran propose
  « Désactiver » à la place.
- Le créneau reçoit un indicateur `actif`, comme la matière. Un élément désactivé :
  - n'est plus proposé dans une nouvelle version ;
  - reste dans les versions et les séances existantes.

### Données visibles par rôle

| Rôle | Semaine type | Séances | Écriture |
|---|---|---|---|
| Direction, censeur | Toute l'école | Toute l'école | Semaine type, annulation (à l'avance, en masse), jour non travaillé, remplaçant ; mode d'appel (direction) |
| Secrétariat | Toute l'école, lecture seule | — | — |
| Surveillant | Classes de ses cycles | Aujourd'hui, classes de ses cycles | Annuler une séance du jour (absence de l'enseignant) |
| Enseignant | La sienne, d'après ses affectations | Les siennes et celles où il remplace | — |
| Comptable, parent, élève | Rien pour l'instant | Rien | — |

- Les noms des enseignants sont visibles à l'intérieur de ce périmètre.
- Le motif d'une annulation n'est visible que de la direction, du censeur et du surveillant.
  L'enseignant voit seulement « annulée ».
- Pour chaque point d'accès, le périmètre le plus restrictif s'applique. Le périmètre du surveillant
  se calcule aujourd'hui, d'après ses affectations en cours : un autre rôle (enseignant, comptable)
  ne l'élargit pas.
- Les réponses (listes et réponses avec ETag) portent `Cache-Control: no-store`.

### Tests (en plus des tests d'isolement A/B et de droits par endpoint)

- **Génération** :
  - idempotence (deux générations en parallèle donnent une seule séance) ;
  - férié, vacances, jour absent de la grille, hors année, jour non travaillé ;
  - demi-journées et heure de séparation ;
  - groupes ;
  - horloge fixée puis avancée.
- **Annulations** : annulation, rétablissement, surveillant (motif, cycle, jour), annulation en
  masse par portée, jour non travaillé.
- **Remplaçant** : limité à sa séance, refusé sans le rôle enseignant ou s'il est occupé.
- **Changements** :
  - nouvelle version (passé intact, journées futures réconciliées) ;
  - conflits de classe et de groupe, de salle et d'enseignant ;
  - `MATIERE_UTILISEE` et `CRENEAU_UTILISE`, désactivation ;
  - calendrier modifié.
- **Accès** : données visibles pour chaque rôle du tableau.
- **Interface** : « Emploi du temps » et « Séances » (backoffice), « Mes séances » (vie scolaire),
  mode d'appel, menus figés.
- **e2e** : la direction saisit la semaine type d'une classe de l'école E2E ; l'enseignant voit sa
  séance du jour, puis la voit annulée.

## PR 4 : appel et absences (plan validé le 01/01/2027)

Module `viescolaire`. Trois étapes, une PR chacune :

- **A** : l'enseignant fait l'appel de ses séances et le corrige le jour même ;
- **B** : la vie scolaire suit les appels du jour, les fait à la place de l'enseignant et corrige les
  jours suivants, avec motif ;
- **C** : séances annulées ou jour non travaillé après l'appel (absences neutralisées, #97), et onglet
  « Assiduité » de la fiche élève.

### Décisions

1. Tant que les billets n'existent pas (PR 6), l'enseignant marque un élève « en retard » avec son
   heure d'arrivée, comprise dans la séance.
2. L'appel ouvre **10 minutes avant** le début et ferme à la fin de la journée. Il est signalé en
   retard **15 minutes après** le début.
3. Si l'enseignant ne le fait pas, le surveillant du cycle, le censeur ou le directeur peut le faire
   (étape B) ; son nom est enregistré.
4. Pendant l'appel, l'enseignant voit le nom, le matricule et la photo. **Les contacts des
   responsables sont réservés à la vie scolaire** (plus strict que le plan de novembre).
5. Demi-groupe : toute la classe s'affiche, avec « Pas dans ce groupe », qui n'est pas une absence.
   Le choix est repris au cours suivant du même groupe.

### Étape A : ce qui est en place

- **Une ligne par élève**, présents compris (`presence`), rattachée à l'inscription : la liste ne
  dépend pas des changements de classe ultérieurs. Élèves pré-inscrits et inscrits, comme « Mes
  classes ».
- **Saisie en une fois** : `POST /seances/{id}/appel` avec `Idempotency-Key` (la même saisie rejouée
  renvoie l'appel déjà fait ; modifiée entre-temps, elle est refusée et l'écran garde les choix), puis `PUT` avec `If-Match` pour corriger. Une liste de classe changée
  entre la lecture et l'envoi est refusée (`LISTE_MODIFIEE`) : aucun élève n'est oublié en silence.
- **Qui** : celui qui fait la séance (enseignant affecté à cette date, ou remplaçant désigné). Le
  remplaçant ne voit la classe que pour sa séance, le jour même ; un enseignant qui a quitté la
  classe ne relit plus ses anciennes listes. Tout autre cas répond
  `403 HORS_PERIMETRE`, comme une séance inconnue.
- **Séance annulée** : aucun appel, aucune liste. La ligne de la séance est verrouillée pendant la
  saisie : une annulation simultanée passe avant ou après, jamais pendant.
- **Journal d'audit** : `APPEL_FAIT`, `APPEL_CORRIGE` (avant et après, identifiants seulement).
- Ports publics ajoutés : `SeancesScolaires` (`emploidutemps`), `ElevesDeClasse` (`inscription`).
- Pas de scénario e2e de l'appel : il ne s'ouvre qu'à l'heure de la séance, et l'e2e tourne à
  l'heure réelle. Les heures sont testées côté serveur avec l'horloge de test.

### Étape B : ce qui est en place

- **Appels du jour** (`GET /api/v1/appels?date=`) : administration (directeur, censeur : toute
  l'école) et vie scolaire (surveillant : ses cycles). À relancer d'abord (en retard, non faits),
  puis à faire, faits, plus tard, annulés. Second onglet : élèves absents ou en retard, une ligne
  par élève. Une séance annulée ne signale plus personne.
- Une journée passée jamais ouverte n'est générée que par la direction ou le censeur ; le
  surveillant ne voit alors que les séances déjà générées.
- **Faire l'appel à la place de l'enseignant**, sur la même feuille : celui qui l'a fait est
  enregistré (`fait_par`) et affiché.
- **Les jours suivants**, la vie scolaire fait l'appel oublié ou corrige, avec un **motif
  obligatoire** (`MOTIF_REQUIS`), pendant l'année en cours. Le motif est gardé dans
  `correction_tardive` et affiché à la vie scolaire seulement ; le journal d'audit garde qui,
  quand et quels élèves, sans le motif (texte libre).
- **Contacts** (`GET /api/v1/appels/absents/{inscriptionId}/contacts`) : seulement pour un élève
  signalé ce jour-là, dans une classe suivie, **7 jours au plus** après l'absence et tant qu'il est
  inscrit ; lus à la demande et journalisés (`CONTACTS_ABSENT_LUS`). Un responsable sans accès à l'espace parent n'y figure pas.
- Limite connue : un appel oublié fait plus tard liste les élèves inscrits aujourd'hui ; un élève
  parti entre-temps n'y figure pas.
- Écrans partagés par les deux applications : lib `feature-vie-scolaire`.

### Étape C : ce qui est en place

- **Absences neutralisées sans rien recopier** : les totaux se calculent sur les séances qui ont eu
  lieu (`SeancesScolaires.tenues`). Séance annulée, jour non travaillé, ou jour devenu férié ou en
  vacances après l'appel : les absences ne comptent plus dès la lecture suivante. L'appel reste en
  base. Une séance annulée après son début ne se rétablit pas : ses absences ne reviennent pas.
- **#97** : un changement de calendrier qui retire des séances publie `SeancesAnnulees`
  (`jourNonTravaille` vrai). L'événement servira aux notifications (PR 5) ; l'appel n'en a pas
  besoin.
- **Limites connues** :
  - le calendrier ne change pas le passé : un férié d'hier saisi aujourd'hui n'efface pas les
    absences d'hier (la vie scolaire les corrige dans « Appels du jour ») ;
  - un férié saisi par erreur puis retiré le jour même : les séances sont générées de nouveau et leur
    appel est à refaire ; retiré un autre jour, la journée reste sans séance ;
  - un élève dont la sortie est saisie en retard garde les absences notées entre-temps ;
  - corriger tard un ancien appel y ajoute les élèves arrivés depuis dans la classe, présents par
    défaut.
- **Onglet « Assiduité »** de la fiche élève (`GET /api/v1/eleves/{eleveId}/assiduite`), année en
  cours : heures et séances d'absence, demi-journées, retards, puis le détail.
  - Une **demi-journée d'absence** : absent à une séance au moins, et vu (présent ou en retard) à
    aucune autre séance de la demi-journée dont l'appel est fait. La séparation est celle du cycle.
  - Lu par la **direction et le censeur** seulement. Le surveillant n'a pas encore de fiche élève ;
    l'espace parent vient en PR 10.

## PR 5 : SMS d'absence (plan validé le 02/01/2027)

Module `communication`. Trois étapes, une PR chacune :

- **A** : préparation des messages, envoi **simulé**, écran « Notifications » du directeur ;
- **B** : correction après l'envoi, plafond par mois et par école, activation école par école
  (désactivée au départ) ;
- **C** : envoi réel (API SMS d'Orange Sénégal) et suivi de la réception. Avant elle : accès Orange,
  formalité auprès de la CDP, accord des parents à l'inscription (#36).

### Décisions

1. Le message part **30 minutes après l'appel** (`ecole.notifications.delai-absence`), si l'élève est
   toujours absent.
2. **Un seul SMS par élève, par responsable et par jour**, même s'il manque plusieurs cours.
3. Aucun SMS pour un retard.
4. Le prénom seulement : ni nom de famille, ni motif.
5. Une erreur corrigée après l'envoi : un SMS de correction, une seule fois (étape B).
6. Plafond de dépense par mois et par école : alerte à 80 %, arrêt à 100 % (étape B).
7. L'assiduité d'un élève reste réservée à la direction et au censeur ; le surveillant y aura accès,
   pour ses cycles, avec les justificatifs (PR 7).

### Étape A : ce qui est en place

- `viescolaire` publie `AppelEnregistre` quand un appel est fait ou corrigé **le jour même** ;
  `communication` l'écrit dans l'outbox, à traiter après le délai. Une saisie des jours suivants ne
  prévient personne.
- Après le délai, l'appel est **relu** : élève corrigé, séance annulée ou élève parti, aucun message.
  Un absent ajouté par une correction attend son propre délai. L'absence est relue une dernière fois
  juste avant l'envoi.
- Jamais entre 21 h et 7 h, ni un autre jour que celui de l'absence : le message est alors abandonné.
- Responsables : ceux dont le lien a l'accès à l'espace parent **et** les notifications. Le droit et
  le téléphone sont relus à l'envoi ; le téléphone n'est ni recopié dans `notification`, ni journalisé.
- Le texte tient sur un seul SMS (160 caractères GSM) : un caractère hors alphabet (ï, ê, œ) est
  remplacé, sinon le message en coûterait plusieurs.
- `SmsGateway` : seule `SmsSimule` existe, rien ne part. Sur le poste de développement, le délai est
  d'une minute.
- Écran « Notifications » (`GET /api/v1/notifications?date=`) : directeur seulement.
- À prévoir avant l'étape C : durée de conservation des textes, et doublon
  possible si le serveur s'arrête entre l'envoi et son enregistrement.
- Un envoi qui échoue 10 fois passe en « Échec » et reste visible à l'écran.

### Étape B : ce qui est en place

- **Activation et plafond par école** (`GET` et `PUT /api/v1/notifications/reglages`, directeur) :
  SMS **désactivés au départ**, plafond de 1 000 SMS par mois civil. Chaque changement est journalisé
  (`NOTIFICATIONS_REGLEES`). Le coût affiché est une estimation (`ecole.notifications.prix-sms`).
- **Plafond** : alerte à 80 % sur « Notifications » et sur l'accueil du directeur ; à 100 %, les
  absences ne partent plus (`PLAFOND`). Une fois le plafond relevé, elles ne sont pas rattrapées, mais
  une nouvelle absence du jour est annoncée. SMS réels et simulés se comptent à part. Une
  **correction** dépasse le plafond, comme l'absence notée après elle : la famille ne reste ni
  inquiète ni rassurée à tort. Les autres règles (SMS activés, heures, droit du responsable) valent
  aussi pour elle.
- **SMS de correction**, 2 minutes après la correction de l'appel
  (`ecole.notifications.delai-correction`), au responsable qui a reçu l'annonce, une fois par
  annonce : « notée présente ce matin, à 8h », « arrivée ce matin, à 8h40 », ou
  « n'avait pas cours » si l'élève est d'un autre demi-groupe.
  - Rien si l'élève manque encore à un autre cours du jour : le message rassurerait à tort.
  - Rien quand la séance est annulée après l'envoi : personne n'y a vu l'élève.
  - Une absence notée **après** une correction est annoncée de nouveau (`rang`).

### PR 3 bis : assistant de mise en place (4 étapes, brouillon serveur)

1. **Cycles** : mode d'appel, heure de séparation, contrôle de la grille horaire.
2. **Enseignements** : matières prévues et enseignant affecté de chaque classe ; les matières sans
   enseignant sont signalées sans blocage.
3. **Placement** : grille de chaque classe (jours × créneaux), avec matière, salle et groupe ; les
   conflits s'affichent pendant la saisie.
4. **Vérification et date d'effet** : conflits restants (bloquants), heures par matière, journées
   futures touchées, puis publication des versions.

Brouillon serveur :
- un par école et par année, partagé par la direction et le censeur ;
- verrou `If-Match` ;
- supprimé à la publication ou après 30 jours sans modification ;
- aucune donnée d'élève.

L'assistant sert aussi à modifier la semaine type : il part des versions en vigueur.

## Découpage en PR

| # | Branche | Contenu | Maquettes |
|---|---|---|---|
| 1 | `feat/matieres-grille` | Matières (groupe, cycles, ordre), grille horaire par cycle, écran « Matières et horaires » | — |
| 2 | `feat/affectations` | `personnel` : affectations enseignant ↔ classe × matière, surveillant ↔ cycles, périmètres (#31, #32) | — |
| 3 | `feat/emploi-du-temps` | `emploidutemps` : mode d'appel, semaine type (saisie par classe, groupes), séances du jour, annulations, jour non travaillé, remplaçant | — |
| 3 bis | `feat/edt-assistant` | Assistant de mise en place en 4 étapes, brouillon serveur | — |
| 4 | `feat/appel` | `viescolaire` : mode d'appel par cycle, appel par séance ou demi-journée, clôture, corrections | — |
| 5 | `feat/notifications-socle` | `communication` : notifications, préférences, worker, `SmsGateway`, notification à la clôture | — |
| 6 | `feat/billets` | Poste de surveillance, numéro, QR HMAC (SVG serveur), ticket 80 mm, scan `BarcodeDetector`, expiration, alerte 15 min, seuil et convocation proposée | 17, 18 |
| 7 | `feat/justifications` | Vie scolaire et parent (pièce analysée), règle des N jours, visibilité des pièces | 19 |
| 8 | `feat/web-push` | VAPID, abonnements, worker natif, accusé de lecture, bascule SMS, budgets parent | 19 |
| 9 | `feat/appel-hors-ligne` | PWA vie scolaire, IndexedDB, synchronisation idempotente, billets provisoires | — |
| 10 | `feat/fil-parent` | Fil par enfant paginé, multi-enfants, correction après billet | 19 |
| 11 | `feat/stats-presence` | Demi-journées et heures, tableau de bord censeur et direction, purge après clôture des bulletins | 13 |
