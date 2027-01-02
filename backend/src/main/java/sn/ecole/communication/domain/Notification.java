package sn.ecole.communication.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import sn.ecole.shared.domain.TenantAwareEntity;

/**
 * SMS pour un responsable : une absence par élève et par jour, puis une correction si l'élève est
 * finalement là. Seule une absence notée après cette correction est annoncée de nouveau. Le
 * téléphone n'y est pas recopié.
 */
@Entity
@Table(name = "notification")
public class Notification extends TenantAwareEntity {

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10, updatable = false)
  private TypeNotification type;

  /** 0 : première annonce du jour et sa correction ; 1 : après une première correction ; etc. */
  @Column(nullable = false, updatable = false)
  private int rang;

  @Column(name = "appel_id", nullable = false, updatable = false)
  private UUID appelId;

  @Column(name = "inscription_id", nullable = false, updatable = false)
  private UUID inscriptionId;

  @Column(name = "responsable_id", nullable = false, updatable = false)
  private UUID responsableId;

  @Column(nullable = false, updatable = false)
  private LocalDate date;

  @Column(nullable = false, length = TexteSms.LONGUEUR_MAX, updatable = false)
  private String texte;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private StatutNotification statut = StatutNotification.EN_ATTENTE;

  @Column(name = "envoyee_le")
  private Instant envoyeeLe;

  @Column(name = "fin_telephone", length = 2)
  private String finTelephone;

  @Column(nullable = false)
  private boolean simulee;

  /** Identifiant donné par l'opérateur. */
  @Column(length = 120)
  private String reference;

  protected Notification() {}

  public static Notification absence(
      UUID appelId,
      UUID inscriptionId,
      UUID responsableId,
      LocalDate date,
      int rang,
      String texte) {
    return preparee(
        TypeNotification.ABSENCE, appelId, inscriptionId, responsableId, date, rang, texte);
  }

  /** Corrige l'absence annoncée, auprès du même responsable. */
  public static Notification correction(Notification annoncee, UUID appelId, String texte) {
    return preparee(
        TypeNotification.CORRECTION,
        appelId,
        annoncee.inscriptionId,
        annoncee.responsableId,
        annoncee.date,
        annoncee.rang,
        texte);
  }

  private static Notification preparee(
      TypeNotification type,
      UUID appelId,
      UUID inscriptionId,
      UUID responsableId,
      LocalDate date,
      int rang,
      String texte) {
    Notification n = new Notification();
    n.type = type;
    n.rang = rang;
    n.appelId = Objects.requireNonNull(appelId);
    n.inscriptionId = Objects.requireNonNull(inscriptionId);
    n.responsableId = Objects.requireNonNull(responsableId);
    n.date = Objects.requireNonNull(date);
    n.texte = Objects.requireNonNull(texte);
    return n;
  }

  /** {@code telephone} : seuls ses deux derniers chiffres sont gardés. */
  public void envoyee(Instant quand, String telephone, String reference, boolean simulee) {
    exigerEnAttente();
    this.statut = StatutNotification.ENVOYEE;
    this.envoyeeLe = Objects.requireNonNull(quand);
    this.finTelephone = telephone.substring(telephone.length() - 2);
    this.reference = reference;
    this.simulee = simulee;
  }

  public void annuler() {
    exigerEnAttente();
    this.statut = StatutNotification.ANNULEE;
  }

  /** Toutes les tentatives ont échoué. */
  public void echec() {
    exigerEnAttente();
    this.statut = StatutNotification.ECHEC;
  }

  /** Le plafond du mois est atteint : le message ne part pas. */
  public void plafonner() {
    exigerEnAttente();
    this.statut = StatutNotification.PLAFOND;
  }

  private void exigerEnAttente() {
    if (!enAttente()) {
      throw new IllegalStateException("Notification déjà traitée.");
    }
  }

  public boolean enAttente() {
    return statut == StatutNotification.EN_ATTENTE;
  }

  public TypeNotification getType() {
    return type;
  }

  public int getRang() {
    return rang;
  }

  public UUID getAppelId() {
    return appelId;
  }

  public UUID getInscriptionId() {
    return inscriptionId;
  }

  public UUID getResponsableId() {
    return responsableId;
  }

  public LocalDate getDate() {
    return date;
  }

  public String getTexte() {
    return texte;
  }

  public StatutNotification getStatut() {
    return statut;
  }

  public Instant getEnvoyeeLe() {
    return envoyeeLe;
  }

  public String getFinTelephone() {
    return finTelephone;
  }

  public boolean isSimulee() {
    return simulee;
  }

  public String getReference() {
    return reference;
  }
}
