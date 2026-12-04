package com.appv4.auth.application.port.out;

import java.time.Instant;
import java.util.Optional;

/**
 * Cache de l'Analyse par enfant et fenêtre (BACK-39).
 *
 * <p><b>Business :</b> éviter de rappeler le modèle tant qu'aucun essai plus récent
 * n'entre dans la fenêtre.
 * <p><b>Technique :</b> table {@code back_child_analyses}.
 * <p><b>Métier / flow :</b> lecture Analyse → ce port avant / après le besoin IA.
 */
public interface ChildAnalyseCachePort {

	Optional<StoredAnalyse> find(long childId, String windowCode);

	void save(StoredAnalyse row);

	/**
	 * @param payloadJson JSON {strengths,weaknesses}
	 * @param watermarkInstant instant du plus récent essai inclus, ou null
	 */
	record StoredAnalyse(
			long childId,
			String windowCode,
			String payloadJson,
			Instant watermarkInstant) {
	}
}
