-- Branchement : l'essai réussi est gardé, un modèle n'existe qu'une fois, un seul défaut.

ALTER TABLE back_ai_connections
    ADD COLUMN tested_ok BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN tested_at TIMESTAMPTZ,
    ADD COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX back_ai_connections_model_unique ON back_ai_connections (model);

CREATE UNIQUE INDEX back_ai_connections_one_default
    ON back_ai_connections (is_default) WHERE is_default;

COMMENT ON COLUMN back_ai_connections.tested_ok IS
    'Le dernier essai a répondu. Faux : la ligne n''est ni un choix ni le défaut.';
COMMENT ON COLUMN back_ai_connections.tested_at IS
    'Instant de l''essai qui a répondu. Sert à choisir le défaut suivant.';
COMMENT ON COLUMN back_ai_connections.is_default IS
    'Marque de repli. Une seule ligne peut la porter.';

ALTER TABLE back_ai_task_routes
    ADD COLUMN avertissement TEXT;

COMMENT ON COLUMN back_ai_task_routes.avertissement IS
    'Phrase de l''API quand le besoin est sur le repli, ou sans branchement utilisable.';
