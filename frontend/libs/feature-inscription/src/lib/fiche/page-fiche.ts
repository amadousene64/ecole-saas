import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatTabsModule } from '@angular/material/tabs';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EleveDto, InscriptionDto } from '@ecole/api-client';
import { Droits } from '../commun/droits';
import { libelleStatut, tonStatut } from '../commun/etiquettes';
import { messageErreur } from '../commun/erreurs';
import { ServiceEleves } from '../services/service-eleves';
import { ServiceResponsables } from '../services/service-responsables';
import { DonneesCode, ModaleCode } from './modale-code';
import { OngletAssiduite } from './onglet-assiduite';
import { OngletIdentite } from './onglet-identite';
import { OngletPieces } from './onglet-pieces';
import { OngletResponsables } from './onglet-responsables';
import { OngletScolarite } from './onglet-scolarite';
import { Avatar, CHAMPS_FORMULAIRE, Classe, Icone, Pastille } from '@ecole/ui';

/**
 * Fiche d'un élève : onglets Identité, Responsables, Scolarité, Assiduité et Pièces. Un onglet n'apparaît que
 * si le rôle peut au moins lire son contenu (confort d'interface : le serveur reste l'autorité).
 */
@Component({
  selector: 'ecole-page-fiche',
  providers: [CHAMPS_FORMULAIRE],
  imports: [
    Avatar,
    Classe,
    Icone,
    Pastille,
    MatButtonModule,
    MatTabsModule,
    RouterLink,
    OngletIdentite,
    OngletResponsables,
    OngletScolarite,
    OngletAssiduite,
    OngletPieces,
    ModaleCode,
  ],
  template: `
    <a class="retour" routerLink="/eleves"
      ><ecole-icone nom="retour" [taille]="20" />Élèves</a
    >
    @if (erreur(); as message) {
      <p class="message erreur" role="alert" data-testid="erreur-fiche">
        {{ message }}
      </p>
    }
    @if (eleve(); as e) {
      <header class="carte en-tete-fiche">
        <ecole-avatar [nom]="e.prenoms + ' ' + e.nom" [taille]="72" />
        <div class="identite">
          <h1 data-testid="titre-fiche">{{ e.prenoms }} {{ e.nom }}</h1>
          <p class="resume-fiche texte-secondaire">
            @if (inscription(); as i) {
              <ecole-classe [nom]="i.classe ?? ''" />
              <ecole-pastille [ton]="ton(i.statut)">{{
                libelle(i.statut)
              }}</ecole-pastille>
            }
            <span class="chiffres">{{ e.matricule }}</span>
            @if (e.compteActive) {
              <span>Compte élève activé</span>
            }
          </p>
        </div>
        @if (droits.peutEcrire() && !e.compteActive) {
          <div class="actions-fiche">
            <button
              matButton="outlined"
              type="button"
              (click)="codeEleve(e)"
              data-testid="code-eleve"
            >
              Code d'activation de l'élève
            </button>
          </div>
        }
      </header>
      <mat-tab-group
        mat-stretch-tabs="false"
        mat-align-tabs="start"
        animationDuration="0ms"
        data-testid="onglets-fiche"
      >
        <mat-tab label="Identité">
          <ng-template matTabContent
            ><ecole-onglet-identite [eleve]="e"
          /></ng-template>
        </mat-tab>
        @if (droits.voitResponsables()) {
          <mat-tab label="Responsables">
            <ng-template matTabContent
              ><ecole-onglet-responsables [eleveId]="id"
            /></ng-template>
          </mat-tab>
        }
        @if (droits.voitScolarite()) {
          <mat-tab label="Scolarité">
            <ng-template matTabContent
              ><ecole-onglet-scolarite [eleveId]="id"
            /></ng-template>
          </mat-tab>
        }
        @if (droits.voitAssiduite()) {
          <mat-tab label="Assiduité">
            <ng-template matTabContent
              ><ecole-onglet-assiduite [eleveId]="id"
            /></ng-template>
          </mat-tab>
        }
        @if (droits.voitPieces()) {
          <mat-tab label="Pièces">
            <ng-template matTabContent
              ><ecole-onglet-pieces [eleveId]="id"
            /></ng-template>
          </mat-tab>
        }
      </mat-tab-group>
    }
    @if (code(); as c) {
      <ecole-modale-code [donnees]="c" (fermee)="code.set(null)" />
    }
  `,
  styleUrls: ['../../../../ui/src/lib/styles/ecran.scss', './page-fiche.scss'],
})
export class PageFiche {
  private readonly service = inject(ServiceEleves);
  private readonly responsables = inject(ServiceResponsables);
  protected readonly droits = inject(Droits);

  protected readonly id =
    inject(ActivatedRoute).snapshot.paramMap.get('eleveId') ?? '';
  protected readonly eleve = signal<EleveDto | null>(null);
  /** Dernière inscription : classe et statut affichés sous le nom. */
  protected readonly inscription = signal<InscriptionDto | null>(null);
  protected readonly libelle = libelleStatut;
  protected readonly ton = tonStatut;
  protected readonly erreur = signal<string | null>(null);
  /** Code d'activation à afficher (une fois) ; nul : modale détruite, code oublié. */
  protected readonly code = signal<DonneesCode | null>(null);

  constructor() {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      this.eleve.set(await this.service.lire(this.id));
      void this.chargerInscription();
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }

  /** Classe et statut de l'en-tête, pour qui lit la scolarité ; sans eux, la fiche reste utilisable. */
  private async chargerInscription(): Promise<void> {
    if (!this.droits.voitScolarite()) {
      return;
    }
    try {
      const historique = await this.service.historique(this.id);
      this.inscription.set(
        [...historique].sort((a, b) =>
          (b.dateEntree ?? '').localeCompare(a.dateEntree ?? ''),
        )[0] ?? null,
      );
    } catch {
      // L'onglet « Scolarité » affiche l'erreur.
    }
  }

  protected async codeEleve(eleve: EleveDto): Promise<void> {
    this.erreur.set(null);
    try {
      const reponse = await this.responsables.codeEleve(this.id);
      this.code.set({
        titulaire: `${eleve.prenoms} ${eleve.nom}`,
        code: reponse.code ?? '',
        expireLe: reponse.expireLe,
      });
    } catch (e) {
      this.erreur.set(messageErreur(e));
    }
  }
}
