package sn.ecole.communication.domain;

import java.text.Normalizer;
import java.time.LocalTime;

/**
 * Texte d'un SMS d'absence ou de correction, sur un seul SMS : 160 caractères de l'alphabet GSM. Un
 * seul caractère hors de cet alphabet (ê, ï, ’) ferait passer le message à 70 caractères, donc à
 * plusieurs SMS payants : il est remplacé par la lettre sans accent.
 */
public final class TexteSms {

  public static final int LONGUEUR_MAX = 160;

  private static final int NOM_MAX = 35;
  private static final LocalTime FIN_MATINEE = LocalTime.of(12, 0);
  private static final String GSM =
      "@£$¥èéùìòÇØøÅåÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿"
          + "abcdefghijklmnopqrstuvwxyzäöñüà";

  private TexteSms() {}

  /**
   * « École Exemple : Awa est notée absente ce matin, à 8h. Infos : 33 800 00 00 »
   *
   * @param telephone de l'école, en E.164 ; null : sans la dernière phrase
   */
  public static String absence(
      String ecole, String prenoms, boolean feminin, LocalTime debut, String telephone) {
    String fait = court(prenoms) + (feminin ? " est notée absente " : " est noté absent ");
    return signe(ecole, fait + moment(debut), telephone);
  }

  /**
   * « École Exemple : Awa est arrivée ce matin, à 8h40. » ou « École Exemple : correction, Awa est
   * notée présente ce matin, à 8h. »
   *
   * @param arrivee heure d'arrivée d'un retard ; null s'il est présent
   */
  public static String correction(
      String ecole,
      String prenoms,
      boolean feminin,
      LocalTime debut,
      LocalTime arrivee,
      String telephone) {
    String fait =
        arrivee != null
            ? court(prenoms) + (feminin ? " est arrivée " : " est arrivé ") + moment(arrivee)
            : "correction, "
                + court(prenoms)
                + (feminin ? " est notée présente " : " est noté présent ")
                + moment(debut);
    return signe(ecole, fait, telephone);
  }

  /**
   * « École Exemple : correction, Awa n'avait pas cours ce matin, à 8h. » : cours d'un autre
   * demi-groupe, où personne ne l'a vu.
   */
  public static String pasDeCours(String ecole, String prenoms, LocalTime debut, String telephone) {
    return signe(
        ecole, "correction, " + court(prenoms) + " n'avait pas cours " + moment(debut), telephone);
  }

  private static String signe(String ecole, String fait, String telephone) {
    String texte = court(ecole) + " : " + fait + ".";
    return telephone == null ? texte : texte + " Infos : " + lisible(telephone);
  }

  /** « ce matin, à 8h05 ». */
  private static String moment(LocalTime heure) {
    return (heure.isBefore(FIN_MATINEE) ? "ce matin" : "cet après-midi")
        + ", à "
        + heure.getHour()
        + "h"
        + (heure.getMinute() == 0 ? "" : deux(heure.getMinute()));
  }

  private static String deux(int n) {
    return n < 10 ? "0" + n : String.valueOf(n);
  }

  private static String court(String s) {
    String propre = gsm(s.strip());
    return propre.length() <= NOM_MAX ? propre : propre.substring(0, NOM_MAX).strip();
  }

  /** Numéro sénégalais sans indicatif, groupé ; un autre pays reste tel quel. */
  private static String lisible(String e164) {
    if (!e164.matches("\\+221\\d{9}")) {
      return e164;
    }
    String n = e164.substring(4);
    return String.join(
        " ", n.substring(0, 2), n.substring(2, 5), n.substring(5, 7), n.substring(7));
  }

  /** Ce que la décomposition des accents ne sait pas remplacer. */
  private static String sansLigature(String s) {
    return s.replace('’', '\'')
        .replace("œ", "oe")
        .replace("Œ", "OE")
        .replace('ŋ', 'n')
        .replace('Ŋ', 'N')
        .replace('–', '-')
        .replace('—', '-')
        .replaceAll("[\\u00A0\\u202F]", " ");
  }

  static String gsm(String s) {
    StringBuilder propre = new StringBuilder();
    for (char c : sansLigature(s).toCharArray()) {
      if (GSM.indexOf(c) >= 0) {
        propre.append(c);
        continue;
      }
      for (char d : Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).toCharArray()) {
        if (GSM.indexOf(d) >= 0) {
          propre.append(d);
        }
      }
    }
    return propre.toString();
  }
}
