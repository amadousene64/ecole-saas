package sn.ecole.communication.api;

import jakarta.validation.constraints.NotNull;

/** {@code plafondMensuel} : nombre de SMS par mois, de 1 à 100 000. */
public record ReglagesNotificationsRequete(
    @NotNull Boolean actif, @NotNull Integer plafondMensuel) {}
