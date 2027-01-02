package sn.ecole.viescolaire.api;

/** Responsable à joindre ; {@code lien} : PERE, MERE, TUTEUR ou AUTRE ; téléphone en E.164. */
public record ContactAbsentDto(
    String lien, String prenoms, String nom, String telephone, boolean urgence) {

  @Override
  public String toString() {
    return "ContactAbsentDto[***]";
  }
}
