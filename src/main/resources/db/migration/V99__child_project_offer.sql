-- BACK-70 : l'offre d'un Projet, et la table prête pour le fil.

ALTER TABLE back_children
    ADD COLUMN project_offer_allowed BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN back_children.project_offer_allowed IS
    'Le parent référent a autorisé l''offre avant les 7 jours. Sous 8 ans, le geste est refusé.';

CREATE TABLE back_child_projects (
    id BIGSERIAL PRIMARY KEY,
    child_id BIGINT NOT NULL REFERENCES back_children (id) ON DELETE CASCADE,
    state VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_back_child_projects_state CHECK (state IN ('ouvert', 'fini', 'lasse', 'arrete'))
);

CREATE UNIQUE INDEX uq_back_child_projects_one_open
    ON back_child_projects (child_id)
    WHERE state = 'ouvert';

COMMENT ON TABLE back_child_projects IS
    'Projet d''un enfant. Un seul ouvert à la fois. Le fil vient plus tard.';
