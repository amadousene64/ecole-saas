-- Communication (PR 5, étape B) : activation et plafond des SMS par école, et SMS de correction.

-- Une ligne au plus par école. Sans ligne : SMS désactivés.
CREATE TABLE reglage_notifications (
  id               UUID         PRIMARY KEY,
  tenant_id        UUID         NOT NULL REFERENCES tenant(id),
  actif            BOOLEAN      NOT NULL DEFAULT false,
  plafond_mensuel  INT          NOT NULL DEFAULT 1000
    CONSTRAINT ck_reglage_notifications_plafond CHECK (plafond_mensuel BETWEEN 1 AND 100000),
  cree_le          TIMESTAMPTZ  NOT NULL DEFAULT now(),
  cree_par         UUID,
  modifie_le       TIMESTAMPTZ,
  modifie_par      UUID,
  supprime_le      TIMESTAMPTZ,
  version          INT          NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_reglage_notifications_ecole ON reglage_notifications (tenant_id)
  WHERE supprime_le IS NULL;

ALTER TABLE reglage_notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE reglage_notifications FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON reglage_notifications
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON reglage_notifications TO ecole_app;

-- rang : 0 pour la première annonce du jour et sa correction ; 1 pour une absence notée après cette
-- correction, etc. Un seul message de chaque type par rang, sans compter ceux qui ne sont pas partis.
ALTER TABLE notification ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'ABSENCE'
  CONSTRAINT ck_notification_type CHECK (type IN ('ABSENCE', 'CORRECTION'));
ALTER TABLE notification ALTER COLUMN type DROP DEFAULT;
ALTER TABLE notification ADD COLUMN rang INT NOT NULL DEFAULT 0
  CONSTRAINT ck_notification_rang CHECK (rang >= 0);

ALTER TABLE notification DROP CONSTRAINT ck_notification_statut;
ALTER TABLE notification ADD CONSTRAINT ck_notification_statut
  CHECK (statut IN ('EN_ATTENTE', 'ENVOYEE', 'ANNULEE', 'ECHEC', 'PLAFOND'));

DROP INDEX uq_notification_jour;
CREATE UNIQUE INDEX uq_notification_jour
  ON notification (tenant_id, inscription_id, responsable_id, date, type, rang)
  WHERE supprime_le IS NULL AND statut NOT IN ('ANNULEE', 'PLAFOND');
