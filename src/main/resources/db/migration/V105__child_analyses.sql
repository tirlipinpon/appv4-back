-- Cache de l'Analyse forces / faiblesses par enfant et fenêtre (BACK-39).
CREATE TABLE back_child_analyses (
    child_id            BIGINT NOT NULL REFERENCES back_children (id) ON DELETE CASCADE,
    window_code         VARCHAR(16) NOT NULL,
    payload_json        TEXT NOT NULL,
    watermark_instant   TIMESTAMPTZ,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (child_id, window_code),
    CONSTRAINT ck_back_child_analyses_window
        CHECK (window_code IN ('7', '30', 'all'))
);

COMMENT ON TABLE back_child_analyses IS
    'Analyse IA forces/faiblesses mise en cache par enfant et fenêtre (BACK-39).';
COMMENT ON COLUMN back_child_analyses.window_code IS
    '7, 30 ou all — même codes que la query window.';
COMMENT ON COLUMN back_child_analyses.payload_json IS
    'JSON strengths/weaknesses renvoyé au parent.';
COMMENT ON COLUMN back_child_analyses.watermark_instant IS
    'Instant du plus récent essai inclus ; un essai plus récent invalide le cache.';
