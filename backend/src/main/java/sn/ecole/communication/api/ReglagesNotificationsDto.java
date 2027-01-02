package sn.ecole.communication.api;

import sn.ecole.communication.domain.NiveauPlafond;

/**
 * Réglages des SMS de l'école. {@code version} : à renvoyer dans If-Match, -1 tant que rien n'est
 * réglé. {@code consommes} : SMS partis depuis le début du mois. {@code prixUnitaire} : estimation
 * en FCFA.
 */
public record ReglagesNotificationsDto(
    int version,
    boolean actif,
    int plafondMensuel,
    long consommes,
    NiveauPlafond niveau,
    boolean simulation,
    long prixUnitaire) {}
