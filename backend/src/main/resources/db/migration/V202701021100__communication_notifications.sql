-- Communication (PR 5, étape A) : SMS d'absence aux responsables. Un seul par élève, par responsable et
-- par jour. Le téléphone n'est pas recopié : il est relu au moment de l'envoi, et seuls ses deux
-- derniers chiffres sont gardés.
CREATE TABLE notification (
  id              UUID          PRIMARY KEY,
  tenant_id       UUID          NOT NULL REFERENCES tenant(id),
  appel_id        UUID          NOT NULL,
  inscription_id  UUID          NOT NULL,
  responsable_id  UUID          NOT NULL,
  date            DATE          NOT NULL,
  texte           VARCHAR(160)  NOT NULL,
  statut          VARCHAR(10)   NOT NULL DEFAULT 'EN_ATTENTE',
  envoyee_le      TIMESTAMPTZ,
  fin_telephone   VARCHAR(2),
  simulee         BOOLEAN       NOT NULL DEFAULT false,
  reference       VARCHAR(120),
  cree_le         TIMESTAMPTZ   NOT NULL DEFAULT now(),
  cree_par        UUID,
  modifie_le      TIMESTAMPTZ,
  modifie_par     UUID,
  supprime_le     TIMESTAMPTZ,
  version         INT           NOT NULL DEFAULT 0,
  CONSTRAINT uq_notification_id UNIQUE (tenant_id, id),
  CONSTRAINT fk_notification_appel FOREIGN KEY (tenant_id, appel_id)
    REFERENCES appel (tenant_id, id),
  CONSTRAINT fk_notification_inscription FOREIGN KEY (tenant_id, inscription_id)
    REFERENCES inscription (tenant_id, id),
  CONSTRAINT fk_notification_responsable FOREIGN KEY (tenant_id, responsable_id)
    REFERENCES responsable (tenant_id, id),
  CONSTRAINT ck_notification_statut CHECK (statut IN ('EN_ATTENTE', 'ENVOYEE', 'ANNULEE', 'ECHEC')),
  CONSTRAINT ck_notification_envoi CHECK ((statut = 'ENVOYEE') = (envoyee_le IS NOT NULL))
);
CREATE UNIQUE INDEX uq_notification_jour
  ON notification (tenant_id, inscription_id, responsable_id, date)
  WHERE supprime_le IS NULL AND statut <> 'ANNULEE';
CREATE INDEX ix_notification_date ON notification (tenant_id, date, cree_le);

ALTER TABLE notification ENABLE ROW LEVEL SECURITY;
ALTER TABLE notification FORCE ROW LEVEL SECURITY;
CREATE POLICY isolement_ecole ON notification
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON notification TO ecole_app;
