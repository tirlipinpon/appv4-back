-- BACK-87 : images WebP du Projet, et messages de refus gardés dans le fil.

CREATE TABLE back_child_project_images (
    id         BIGSERIAL PRIMARY KEY,
    project_id BIGINT NOT NULL REFERENCES back_child_projects (id) ON DELETE CASCADE,
    webp       BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_back_child_project_images_project
    ON back_child_project_images (project_id);

CREATE TABLE back_child_project_messages (
    id         BIGSERIAL PRIMARY KEY,
    project_id BIGINT NOT NULL REFERENCES back_child_projects (id) ON DELETE CASCADE,
    role       VARCHAR(16) NOT NULL,
    body       TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_back_child_project_messages_project
    ON back_child_project_messages (project_id);

COMMENT ON TABLE back_child_project_images IS
    'WebP gardés du Projet. Seuls ces octets comptent dans le quota.';
COMMENT ON TABLE back_child_project_messages IS
    'Lignes du fil hors boutons : refus d''image, etc.';
