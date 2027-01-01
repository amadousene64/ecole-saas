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
  EnTetePage,
  Icone,
  Notifications,
  Pastille,
} from '@ecole/ui';
import { codeErreurVs, messageErreurVs } from './seances-commun';

type Statut = NonNullable<EleveAppel['statut']>;

/** Ce que l'enseignant a coché pour un élève ; `heure` (HH:MM) : arrivée d'un retard. */
interface Marque {
  statut: Statut;
  heure: string | null;
}

const PRESENT: Marque = { statut: 'PRESENT', heure: null };

/** Erreurs qui demandent de relire la feuille : elle a changé côté serveur. */
const A_RECHARGER = ['LISTE_MODIFIEE', 'CONFLIT_VERSION', 'APPEL_DEJA_FAIT'];

/**
 * Appel d'une séance, pensé pour le téléphone : tout le monde est présent, l'enseignant touche
 * seulement les absents et les retardataires, puis valide. Le jour même, la même page corrige
 * l'appel fait ; ensuite elle le montre sans le modifier.
 */
@Component({
  selector: 'ecole-appel',
  imports: [
    Avatar,
    Classe,
    EnTetePage,
    Icone,
    MatButtonModule,
    Pastille,
    RouterLink,
  ],
  template: `
    <a class="retour" routerLink="/mes-seances"
      ><ecole-icone nom="retour" [taille]="18" />Mes séances</a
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
              >Appel fait à {{ heureFaite() }}</ecole-pastille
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
                (click)="enregistrer()"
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
    }
  `,
  styleUrls: ['../../../../libs/ui/src/lib/styles/ecran.scss', './appel.scss'],
})
export class Appel {
  private readonly api = inject(Api);
  private readonly notifications = inject(Notifications);
  private readonly seanceId =
    inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';
  /** La même pour tous les essais de cette page : un envoi rejoué ne crée pas deux appels. */
  private readonly cle = crypto.randomUUID();

  protected readonly feuille = signal<AppelDto | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly info = signal<string | null>(null);
  protected readonly occupe = signal(false);
  protected readonly sansPhoto = signal<ReadonlySet<string>>(new Set());
  /** Élèves que l'enseignant a touchés depuis la dernière lecture. */
  private touches = new Set<string>();
  private readonly marques = signal<ReadonlyMap<string, Marque>>(new Map());

  protected readonly court = (h: string | undefined) => (h ?? '').slice(0, 5);
  protected readonly nom = (e: EleveAppel) => `${e.prenoms} ${e.nom}`;
  protected readonly eleves = computed(() => this.feuille()?.eleves ?? []);

  protected readonly sousTitre = computed(() => {
    const f = this.feuille();
    if (!f) {
      return '';
    }
    const quoi = f.groupe ? `${f.matiere} (${f.groupe})` : f.matiere;
    const horaire = `de ${this.court(f.debut)} à ${this.court(f.fin)}`;
    return quoi ? `${quoi}, ${horaire}` : `Demi-journée, ${horaire}`;
  });

  protected readonly heureFaite = computed(() => {
    const quand = this.feuille()?.faitLe;
    return quand
      ? new Date(quand).toLocaleTimeString('fr', {
          hour: '2-digit',
          minute: '2-digit',
          timeZone: 'Africa/Dakar',
        })
      : '';
  });

  protected readonly explication = computed(() => {
    const f = this.feuille();
    switch (f?.etat) {
      case 'PAS_OUVERT':
        return "L'appel s'ouvre 10 minutes avant le début de la séance.";
      case 'NON_FAIT':
        return "La journée est passée : l'appel ne peut plus se faire ici.";
      case 'ANNULE':
        return 'Aucun appel à faire.';
      case 'FAIT':
        return f.modifiable
          ? "Vous pouvez le corriger jusqu'à la fin de la journée."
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

  protected async enregistrer(): Promise<void> {
    const f = this.feuille();
    if (!f || this.occupe()) {
      return;
    }
    const sansHeure = this.eleves().find((e) => {
      const m = this.marque(e);
      return m.statut === 'RETARD' && !m.heure;
    });
    if (sansHeure) {
      this.erreur.set(`Indiquez l'heure d'arrivée de ${this.nom(sansHeure)}.`);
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
    const coches = [...this.marques()].filter(([id]) => this.touches.has(id));
    await this.charger();
    if (this.feuille() && !this.erreur()) {
      this.marques.update((lues) => new Map([...lues, ...coches]));
      coches.forEach(([id]) => this.touches.add(id));
      this.info.set(
        'La liste a changé entre-temps. Vos choix sont gardés : vérifiez-les, puis validez de nouveau.',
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
  private maintenant(): string {
    const f = this.feuille();
    const heure = new Date().toLocaleTimeString('fr', {
      hour: '2-digit',
      minute: '2-digit',
      timeZone: 'Africa/Dakar',
    });
    const [debut, fin] = [this.court(f?.debut), this.court(f?.fin)];
    return heure < debut ? debut : heure > fin ? fin : heure;
  }
}
