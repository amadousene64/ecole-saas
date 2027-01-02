# Notes et bulletins : plan et décisions

Plan validé le 02/01/2027. Règles de calcul : `regles-bulletins.md` ; cas de test réels :
`cas-de-test.json`. Une PR par étape, testée par l'école avant la suivante.

| Étape | Contenu | État |
|---|---|---|
| A | Coefficients par niveau, série et matière ; barèmes au primaire | `feat/coefficients` |
| B | Saisie des notes : l'enseignant crée un devoir ou une composition et note sa classe | à faire |
| C | Moyennes, rangs, appréciations proposées (les cas de test au centième près) | à faire |
| D | Conseil de classe : distinctions, observations, validation qui fige | à faire |
| E | Bulletin PDF : logo, cachet, signature, absences et retards | à faire |

## Décisions

1. L'enseignant note ses classes et ses matières ; le censeur et le directeur corrigent, avec motif.
2. La saisie reste ouverte jusqu'à une date fixée par le censeur pour chaque période ; ensuite, lui
   seul peut la rouvrir.
3. Moyenne simple des devoirs, puis devoirs et composition à parts égales (réglable).
4. « Absent » ne compte pas ; l'enseignant met 0 s'il le décide.
5. Le directeur et le censeur fixent les coefficients, bloqués dès qu'une note existe.
6. Ex aequo : même moyenne affichée, même rang, et le rang suivant saute (réglable).
7. Les parents voient les notes seulement après la validation du conseil.

## Étape A : coefficients et barèmes

- `GET /api/v1/coefficients` (personnel) : une grille par niveau actif, ou par série du niveau,
  saisie ou non. `PUT /api/v1/niveaux/{id}/coefficients` (`DIRECTEUR`, `CENSEUR`) remplace la grille
  entière ; `If-Match` = version lue, -1 si rien n'était saisi.
- Coefficient : plus grand que 0, au plus 20. Barème : au plus 500. Deux décimales au plus. Une
  matière sans valeur n'est pas notée à ce niveau. Le total est toujours calculé.
- Une grille par mode de notation : changer le mode d'un cycle ne transforme pas un barème en
  coefficient.
- Une matière notée ne se supprime pas et ne quitte pas le cycle concerné (`MATIERE_NOTEE`) : sinon
  le secrétariat changerait les moyennes sans le directeur ni le censeur.
- Chaque changement est journalisé (`COEFFICIENTS_MODIFIES`, avant et après).

## À faire à l'étape B, avant la première note

La grille d'aujourd'hui n'est **pas rattachée à une année** et suit le mode **actuel** du cycle. Or
l'année ouverte a son mode figé (`ParametresNiveauAnnee`). Il faut donc :

- rattacher la grille à l'année (ou en copier une par année), pour que les coefficients de
  l'an prochain ne changent pas un bulletin passé, et que le blocage ne vaille que pour l'année ;
- lire le mode figé de l'année ;
- refuser `PUT` dès qu'une note de l'année existe pour le niveau et la série ;
- faire le calcul à partir des grilles visibles, jamais de la table `coefficient` seule.

Les bulletins validés gardent leurs propres coefficients (issue #5).
