# Maquettes de référence

Ces images sont la **référence visuelle** de l'interface. Tout écran construit ou modifié doit
leur ressembler (mise en page, espacements, styles des composants), pas seulement en respecter
les couleurs. En cas de doute entre ce dossier et le style par défaut d'Angular Material,
ce dossier l'emporte. Les données affichées sont fictives.

**Charte de janvier 2027.** Les images 01, 03, 04, 05, 11, 15 et 21 à 25 montrent la charte en
vigueur (captures de l'application avec des données fictives ; 15 est une reproduction). Les autres
sont antérieures : leur **mise en page** reste valable, mais leurs couleurs, leurs titres, leurs
états et leur menu suivent désormais l'image 01.

| Image | Contenu |
| --- | --- |
| 01-Fondations | **La charte** : couleurs, cycles, étiquettes de classe, textes (Andika, Figtree), états, boutons, champs, tableaux |
| 02-Espacements | Échelle d'espacement et choix page / modale / assistant / confirmation |
| 03-Liste-eleves | Liste avec en-tête de page, filtres (libellés au-dessus), tableau, pagination |
| 04-Fiche-eleve | Fiche à onglets alignés à gauche, cartes, données sensibles masquées |
| 05-Liste-eleves-telephone | Liste en cartes, filtres en pastilles, bouton flottant |
| 06-Modale-responsable | Modale de formulaire : titre, corps, pied avec actions à droite |
| 07-Confirmation-radiation | Confirmation d'une action définitive, motif obligatoire, bouton rouge |
| 08 / 09 | Assistant d'inscription : étapes, contenu 720 px centré, pied fixe |
| 10-Assistant-inscription-telephone | Assistant sur téléphone : barre de progression, boutons en bas |
| 11 à 13 | Tableaux de bord direction, comptabilité, censeur |
| 14-Menus-par-role | Menus par rôle (indicatif : les droits serveur font foi) |
| 15 / 16 | Page de connexion (ordinateur, téléphone) |
| 17 / 18 | Vie scolaire : émission d'un billet sur tablette, ticket 80 mm |
| 19 / 20 | Espace parent : fil de l'enfant, activation |
| 21 / 22 | Emploi du temps d'une classe (couleur par groupe de matières), séances d'une journée groupées par horaire |
| 23 / 24 | Téléphone : séances de l'enseignant, enfants du parent |
| 25 | Téléphone : appel d'une classe (présents par défaut, absents et retards d'un toucher) |
| 26 | Appels du jour : ceux à relancer d'abord, absents et retards dans le second onglet |

## Règles de composants à respecter (visibles sur les maquettes)

- **Libellé au-dessus du champ**, jamais à l'intérieur ni sur la bordure (pas de « floating
  label » Material) ; 8 px entre libellé et champ ; mention « (facultatif) » en gris.
- Champs de 48 px de haut, bordure 1 px #7E8A84, rayon 10 px, fond blanc.
- Onglets **alignés à gauche**, largeur de leur texte, soulignement craie de 3 px sous l'actif.
- En-tête de page : titre Andika 30/700, sous-titre gris, actions alignées à droite sur la même ligne.
- Formulaires **toujours dans une carte** (`.carte-formulaire`), de la largeur de la page, sur trois
  colonnes ; 720 px au plus dans les modales et les assistants. Bouton principal dans un pied séparé
  par un trait, à droite.
- Cartes : fond blanc, bordure 1 px #DDE3DF, rayon 14 px, sans ombre.
- Tableaux : en-têtes gris en minuscules, **lignes de 56 px**, une action visible par ligne et les
  autres dans « ⋯ » (`ecole-menu-actions`), une seule barre de défilement (celle de la
  page) ; défilement horizontal seulement dans le cadre du tableau si nécessaire.
- Listes déroulantes de valeurs lisibles (« Sénégalaise », pas « SN »).
- Menu et en-têtes de téléphone vert tableau (#17382D) ; l'entrée active prend la couleur de la page.
  La craie (#F4C843) signale seulement **où l'on est** : onglet actif, aujourd'hui, écusson.
- Une classe s'écrit toujours dans son étiquette (`ecole-classe`), à la couleur de son cycle :
  Élémentaire, Moyen, Secondaire. Ces trois mots, et pas « Primaire », « Collège », « Lycée ».
- État : une icône et un mot (`ecole-pastille`), sans fond. Personne : avatar et nom (`ecole-avatar`).
