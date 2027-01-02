import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  Api,
  AppelDto,
  EleveAppel,
  appelCorriger,
  appelFaire,
  appelFeuille,
} from '@ecole/api-client';
import {
  Avatar,
  Classe,
  Confirmation,
  EnTetePage,
  Icone,
  Notifications,
  Pastille,
} from '@ecole/ui';
import {
  codeErreurVs,
  enClair,
  heureCourte,
  heureDakar,
  jourDakar,
  messageErreurVs,
} from './seances-commun';

type Statut = NonNullable<EleveAppel['statut']>;

/** Ce que l'enseignant a coché pour un élève ; `heure` (HH:MM) : arrivée d'un retard. */
interface Marque {
  statut: Statut;
  heure: string | null;
}

/** Page d'où l'on vient (`data` de la route) ; « Mes séances » par défaut. */
export interface Retour {
  lien: string;
  libelle: string;
}

const PRESENT: Marque = { statut: 'PRESENT', heure: null };

/** Erreurs qui demandent de relire la feuille : elle a changé côté serveur. */
const A_RECHARGER = [
  'LISTE_MODIFIEE',
  'CONFLIT_VERSION',
  'APPEL_DEJA_FAIT',
  // Minuit est passé pendant la saisie : la feuille relue demande un motif.
  'MOTIF_REQUIS',
];

/**
 * Appel d'une séance, pensé pour le téléphone : tout le monde est présent, l'enseignant touche
 * seulement les absents et les retardataires, puis valide. Le jour même, la même page corrige
 * l'appel fait ; ensuite elle le montre sans le modifier. La vie scolaire y fait l'appel à la place
 * de l'enseignant, et le corrige aussi les jours suivants en donnant un motif.
 */
@Component({
  selector: 'ecole-appel',
  imports: [
    Avatar,
    Classe,
    Confirmation,
    DatePipe,
    EnTetePage,
    Icone,
    MatButtonModule,
    Pastille,
    RouterLink,
  ],
  template: `
    <a
      class="retour"
      [routerLink]="retour.lien"
      [queryParams]="parametresRetour()"
      ><ecole-icone nom="retour" [taille]="18" />{{ retour.libelle }}</a
    >
    <ecole-en-tete-page titre="Appel" [sousTitre]="sousTitre()" />
    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-appel">
        {{ message }}
      </p>
    }
    @if (info(); as message) {
      <p class="message info" role="status" data-testid="info-appel">
        {{ message }}
      </p>
    }
    @if (feuille(); as f) {
      <p class="contexte">
        <ecole-classe [nom]="f.classe ?? ''" [cycle]="f.codeCycle" />
        @switch (f.etat) {
          @case ('FAIT') {
            <ecole-pastille ton="primaire" data-testid="etat-appel"
              >Appel fait {{ quandFait() }}</ecole-pastille
            >
          }
          @case ('EN_RETARD') {
            <ecole-pastille ton="safran" data-testid="etat-appel"
              >Appel en retard</ecole-pastille
            >
          }
          @case ('NON_FAIT') {
            <ecole-pastille ton="bissap" data-testid="etat-appel"
              >Appel non fait</ecole-pastille
            >
          }
          @case ('ANNULE') {
            <ecole-pastille ton="bissap" data-testid="etat-appel"
              >Séance annulée</ecole-pastille
            >
          }
        }
      </p>
      @if (auteurs(); as texte) {
        <p class="aide" data-testid="auteurs-appel">{{ texte }}</p>
      }
      @if (explication(); as texte) {
        <p class="aide" data-testid="explication-appel">{{ texte }}</p>
      }
      @if (eleves().length > 0) {
        <ul class="feuille" data-testid="feuille-appel">
          @for (e of eleves(); track e.inscriptionId) {
            @let m = marque(e);
            <li
              [class.absent]="m.statut === 'ABSENT'"
              [class.en-retard]="m.statut === 'RETARD'"
              [class.hors-groupe]="m.statut === 'HORS_GROUPE'"
              [attr.data-testid]="'eleve-' + e.matricule"
            >
              @if (e.photoUrl && !sansPhoto().has(e.inscriptionId ?? '')) {
                <img
                  class="photo"
                  [src]="e.photoUrl"
                  alt=""
                  width="44"
                  height="44"
                  (error)="photoManquante(e)"
                />
              } @else {
                <ecole-avatar [nom]="nom(e)" [taille]="44" />
              }
              <span class="identite">
                <strong [id]="'nom-' + e.inscriptionId">{{ nom(e) }}</strong>
                <span class="detail chiffres">{{ e.matricule }}</span>
              </span>
              @if (f.modifiable) {
                <span
                  class="choix"
                  role="group"
                  [attr.aria-labelledby]="'nom-' + e.inscriptionId"
                >
                  <button
                    type="button"
                    class="bascule absence"
                    [attr.aria-pressed]="m.statut === 'ABSENT'"
                    (click)="basculer(e, 'ABSENT')"
                  >
                    Absent
                  </button>
                  <button
                    type="button"
                    class="bascule retard"
                    [attr.aria-pressed]="m.statut === 'RETARD'"
                    (click)="basculer(e, 'RETARD')"
                  >
                    Retard
                  </button>
                </span>
                @if (m.statut === 'RETARD') {
                  <label class="precision">
                    Arrivé à
                    <input
                      type="time"
                      required
                      [min]="court(f.debut)"
                      [max]="court(f.fin)"
                      [value]="m.heure ?? ''"
                      (change)="arrivee(e, $any($event.target).value)"
                    />
                  </label>
                }
                @if (f.groupe) {
                  <button
                    type="button"
                    class="precision groupe"
                    [attr.aria-pressed]="m.statut === 'HORS_GROUPE'"
                    [attr.aria-describedby]="'nom-' + e.inscriptionId"
                    (click)="basculer(e, 'HORS_GROUPE')"
                  >
                    Pas dans ce groupe
                  </button>
                }
              } @else if (f.etat === 'FAIT') {
                @switch (m.statut) {
                  @case ('ABSENT') {
                    <ecole-pastille ton="bissap">Absent</ecole-pastille>
                  }
                  @case ('RETARD') {
                    <ecole-pastille ton="safran"
                      >En retard, {{ m.heure }}</ecole-pastille
                    >
                  }
                  @case ('HORS_GROUPE') {
                    <ecole-pastille ton="neutre"
                      >Pas dans ce groupe</ecole-pastille
                    >
                  }
                  @default {
                    <ecole-pastille ton="primaire">Présent</ecole-pastille>
                  }
                }
              }
            </li>
          }
        </ul>
        @if (f.modifiable || f.etat === 'FAIT') {
          <div class="bilan" [class.fixe]="f.modifiable">
            <p role="status" data-testid="bilan-appel">
              <strong>{{ bilan().presents }}</strong>
              {{ bilan().presents > 1 ? 'présents' : 'présent' }},
              <strong>{{ bilan().absents }}</strong>
              {{ bilan().absents > 1 ? 'absents' : 'absent' }},
              <strong>{{ bilan().retards }}</strong>
              {{ bilan().retards > 1 ? 'retards' : 'retard' }}
            </p>
            @if (f.modifiable) {
              <button
                matButton="filled"
                type="button"
                [disabled]="occupe()"
                (click)="demander()"
                data-testid="valider-appel"
              >
                {{
                  f.etat === 'FAIT'
                    ? 'Enregistrer la correction'
                    : "Valider l'appel"
                }}
              </button>
            }
          </div>
        }
      } @else if (f.etat !== 'ANNULE') {
        <p class="aide" data-testid="aucun-eleve">
          Aucun élève n'est inscrit dans cette classe.
        </p>
      }
      @if (f.corrections?.length) {
        <section class="corrections" data-testid="corrections-appel">
          <h2>Corrections après la journée</h2>
          <ul>
            @for (c of f.corrections; track c.le) {
              <li>
                <strong>{{ c.motif }}</strong>
                <span class="detail"
                  >{{ c.par }}, le
                  {{ c.le | date: "dd/MM/yyyy 'à' HH:mm" : 'UTC' }}</span
                >
              </li>
            }
          </ul>
        </section>
      }
      <ecole-confirmation
        [titre]="
          f.etat === 'FAIT'
            ? 'Corriger un appel passé'
            : 'Faire un appel oublié'
        "
        consequence="La journée est passée : le motif est gardé avec l'appel, à votre nom."
        [action]="
          f.etat === 'FAIT'
            ? 'Enregistrer la correction'
            : 'Enregistrer l’appel'
        "
        motif="obligatoire"
        [motifMax]="200"
        aideMotif="N'indiquez pas de raison médicale."
        testId="motif-appel"
        [(ouverte)]="motifDemande"
        [occupe]="occupe()"
        [erreur]="erreur()"
        (confirmee)="enregistrer($event)"
      />
    }
  `,
  styleUrls: ['../../../ui/src/lib/styles/ecran.scss', './appel.scss'],
})
export class Appel {
  private readonly api = inject(Api);
  private readonly notifications = inject(Notifications);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly seanceId = this.route.paramMap.get('id') ?? '';
  protected readonly retour: Retour = this.route.data?.['retour'] ?? {
    lien: '/mes-seances',
    libelle: 'Mes séances',
  };
  /** La même pour tous les essais de cette page : un envoi rejoué ne crée pas deux appels. */
  private readonly cle = crypto.randomUUID();

  protected readonly feuille = signal<AppelDto | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly info = signal<string | null>(null);
  protected readonly occupe = signal(false);
  /** Journée passée : la confirmation demande le motif avant l'envoi. */
  protected readonly motifDemande = signal(false);
  protected readonly sansPhoto = signal<ReadonlySet<string>>(new Set());
  /** Élèves que l'enseignant a touchés depuis la dernière lecture. */
  private touches = new Set<string>();
  private readonly marques = signal<ReadonlyMap<string, Marque>>(new Map());

  protected readonly court = heureCourte;
  /** Ouverte depuis « Appels du jour » (direction, censeur, surveillant). */
  private readonly vieScolaire = this.retour.lien !== '/mes-seances';
  protected readonly nom = (e: EleveAppel) => `${e.prenoms} ${e.nom}`;
  protected readonly eleves = computed(() => this.feuille()?.eleves ?? []);

  protected readonly sousTitre = computed(() => {
    const f = this.feuille();
    if (!f) {
      return '';
    }
    const quoi = f.groupe ? `${f.matiere} (${f.groupe})` : f.matiere;
    const jour =
      f.date && f.date !== jourDakar() ? `le ${enClair(f.date)}, ` : '';
    const horaire = `${jour}de ${this.court(f.debut)} à ${this.court(f.fin)}`;
    return quoi ? `${quoi}, ${horaire}` : `Demi-journée, ${horaire}`;
  });

  /** La liste rouvre sur la journée de la séance, sauf aujourd'hui. */
  protected readonly parametresRetour = computed(() => {
    const date = this.feuille()?.date;
    return this.retour.lien !== '/mes-seances' && date && date !== jourDakar()
      ? { date }
      : {};
  });

  /** « à 08:12 », précédé du jour si l'appel s'est fait un autre jour que la séance. */
  protected readonly quandFait = computed(() => {
    const f = this.feuille();
    if (!f?.faitLe) {
      return '';
    }
    const quand = new Date(f.faitLe);
    const jour = jourDakar(quand);
    const heure = `à ${heureDakar(quand)}`;
    return !f.date || jour === f.date ? heure : `le ${enClair(jour)} ${heure}`;
  });

  /** Qui devait faire l'appel et qui l'a fait, s'ils diffèrent ou si je suis la vie scolaire. */
  protected readonly auteurs = computed(() => {
    const f = this.feuille();
    if (!f) {
      return null;
    }
    if (f.etat === 'FAIT' && f.faitPar && f.faitPar !== f.enseignant) {
      return f.enseignant
        ? `Fait par ${f.faitPar}. Enseignant prévu : ${f.enseignant}.`
        : `Fait par ${f.faitPar}.`;
    }
    return this.vieScolaire && f.enseignant
      ? `Enseignant : ${f.enseignant}.`
      : null;
  });

  protected readonly explication = computed(() => {
    const f = this.feuille();
    switch (f?.etat) {
      case 'PAS_OUVERT':
        return "L'appel s'ouvre 10 minutes avant le début de la séance.";
      case 'NON_FAIT':
        return f.modifiable
          ? "L'appel n'a pas été fait. Vous pouvez le faire maintenant, en donnant un motif."
          : "La journée est passée : l'appel ne peut plus se faire ici.";
      case 'ANNULE':
        return 'Aucun appel à faire.';
      case 'FAIT':
        if (f.modifiable && f.motifRequis) {
          return 'La journée est passée : une correction demande un motif.';
        }
        return f.modifiable
          ? this.vieScolaire
            ? 'Vous pouvez le corriger.'
            : "Vous pouvez le corriger jusqu'à la fin de la journée."
          : 'La journée est passée : seule la vie scolaire peut le corriger.';
      case undefined:
        return null;
      default:
        return 'Tout le monde est présent : touchez seulement les absents et les retards.';
    }
  });

  protected readonly bilan = computed(() => {
    const total = { presents: 0, absents: 0, retards: 0 };
    for (const e of this.eleves()) {
      switch (this.marque(e).statut) {
        case 'PRESENT':
          total.presents++;
          break;
        case 'ABSENT':
          total.absents++;
          break;
        case 'RETARD':
          total.retards++;
          break;
      }
    }
    return total;
  });

  constructor() {
    void this.charger();
  }

  protected marque(e: EleveAppel): Marque {
    return this.marques().get(e.inscriptionId ?? '') ?? PRESENT;
  }

  /** Touché une fois, le statut s'applique ; touché encore, l'élève redevient présent. */
  protected basculer(e: EleveAppel, statut: Statut): void {
    const retire = this.marque(e).statut === statut;
    this.marquer(e, {
      statut: retire ? 'PRESENT' : statut,
      heure: !retire && statut === 'RETARD' ? this.maintenant() : null,
    });
  }

  protected arrivee(e: EleveAppel, heure: string): void {
    this.marquer(e, { statut: 'RETARD', heure: heure || null });
  }

  protected photoManquante(e: EleveAppel): void {
    this.sansPhoto.update((s) => new Set(s).add(e.inscriptionId ?? ''));
  }

  /** Envoie, ou demande d'abord le motif si la journée est passée. */
  protected async demander(): Promise<void> {
    if (this.heureManquante()) {
      return;
    }
    if (this.feuille()?.motifRequis) {
      this.erreur.set(null);
      this.motifDemande.set(true);
    } else {
      await this.enregistrer();
    }
  }

  /** Un retard sans heure d'arrivée : le dit, et rien ne part. */
  private heureManquante(): boolean {
    const sansHeure = this.eleves().find((e) => {
      const m = this.marque(e);
      return m.statut === 'RETARD' && !m.heure;
    });
    if (sansHeure) {
      this.erreur.set(`Indiquez l'heure d'arrivée de ${this.nom(sansHeure)}.`);
    }
    return !!sansHeure;
  }

  protected async enregistrer(motif?: string): Promise<void> {
    const f = this.feuille();
    if (!f || this.occupe()) {
      return;
    }
    this.erreur.set(null);
    this.info.set(null);
    this.occupe.set(true);
    const body = {
      presences: this.eleves().map((e) => {
        const m = this.marque(e);
        return {
          inscriptionId: e.inscriptionId ?? '',
          statut: m.statut,
          ...(m.heure ? { heureArrivee: m.heure } : {}),
        };
      }),
      ...(motif ? { motif } : {}),
    };
    try {
      const reponse =
        f.version === undefined || f.version === null
          ? await this.api.invoke(appelFaire, {
              id: this.seanceId,
              'Idempotency-Key': this.cle,
              body,
            })
          : await this.api.invoke(appelCorriger, {
              id: this.seanceId,
              'If-Match': `"${f.version}"`,
              body,
            });
      this.montrer(reponse);
      this.motifDemande.set(false);
      this.notifications.succes(
        f.etat === 'FAIT' ? 'Correction enregistrée.' : 'Appel enregistré.',
      );
    } catch (e) {
      await this.apresEchec(e);
    } finally {
      this.occupe.set(false);
    }
  }

  /**
   * La feuille a changé entre-temps (élève arrivé dans la classe, appel fait sur un autre
   * appareil) : on la relit en gardant ce que l'enseignant a coché, et il valide de nouveau.
   */
  private async apresEchec(e: unknown): Promise<void> {
    if (!A_RECHARGER.includes(codeErreurVs(e) ?? '')) {
      this.erreur.set(messageErreurVs(e));
      return;
    }
    this.motifDemande.set(false);
    const minuit = codeErreurVs(e) === 'MOTIF_REQUIS';
    const coches = [...this.marques()].filter(([id]) => this.touches.has(id));
    await this.charger();
    if (this.feuille() && !this.erreur()) {
      this.marques.update((lues) => new Map([...lues, ...coches]));
      coches.forEach(([id]) => this.touches.add(id));
      this.info.set(
        minuit
          ? 'La journée est passée. Vos choix sont gardés : validez de nouveau, en donnant un motif.'
          : 'La liste a changé entre-temps. Vos choix sont gardés : vérifiez-les, puis validez de nouveau.',
      );
    }
  }

  private async charger(): Promise<void> {
    this.erreur.set(null);
    try {
      this.montrer(await this.api.invoke(appelFeuille, { id: this.seanceId }));
    } catch (e) {
      this.erreur.set(messageErreurVs(e));
    }
  }

  private montrer(f: AppelDto): void {
    const marques = new Map<string, Marque>();
    for (const e of f.eleves ?? []) {
      marques.set(e.inscriptionId ?? '', {
        statut: e.statut ?? 'PRESENT',
        heure: e.heureArrivee ? this.court(e.heureArrivee) : null,
      });
    }
    this.feuille.set(f);
    this.marques.set(marques);
    this.touches = new Set();
  }

  private marquer(e: EleveAppel, m: Marque): void {
    this.touches.add(e.inscriptionId ?? '');
    this.marques.update((x) => new Map(x).set(e.inscriptionId ?? '', m));
  }

  /** L'heure qu'il est à Dakar, ramenée dans la séance. */
  private maintenant(): string | null {
    const f = this.feuille();
    if (f?.motifRequis) {
      return null; // Saisie un autre jour : l'heure d'arrivée se demande.
    }
    const heure = heureDakar();
    const [debut, fin] = [this.court(f?.debut), this.court(f?.fin)];
    return heure < debut ? debut : heure > fin ? fin : heure;
  }
}
