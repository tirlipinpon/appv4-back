package com.appv4.auth.application.port.in;

import java.util.List;

/**
 * Fil d'un Projet ouvert (BACK-85).
 *
 * <p><b>Business :</b> l'enfant envoie son idée, confirme, puis répond à une question à la fois.
 * <p><b>Technique :</b> {@code POST /api/ext/projet} et {@code POST /api/ext/projet/reponse}.
 * <p><b>Métier / flow :</b> jeton enfant → offre → guide. La voix n'est pas gardée.
 */
public interface MenerProjetUseCase {

	ProjetVue lire(String rawToken);

	ProjetVue creer(String rawToken);

	ProjetVue repondre(String rawToken, String text);

	record ProjetVue(
			boolean visible,
			boolean offer,
			Ouvert open) {
	}

	record Ouvert(
			long id,
			String step,
			String question,
			String understood,
			String attendu,
			List<String> options,
			List<String> choices) {
	}
}
