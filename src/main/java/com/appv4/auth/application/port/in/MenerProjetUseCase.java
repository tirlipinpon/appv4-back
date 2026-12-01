package com.appv4.auth.application.port.in;

import java.util.List;

/**
 * Fil d'un Projet (BACK-85, BACK-86).
 *
 * <p><b>Business :</b> l'enfant précise, valide ses choix, puis termine sur le résumé.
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
			Ouvert open,
			List<Clos> closed) {
	}

	record Ouvert(
			long id,
			String step,
			String question,
			String understood,
			String attendu,
			List<String> options,
			List<String> choices,
			Pack pack) {
	}

	record Clos(
			long id,
			String state,
			Pack pack) {
	}

	record Pack(
			String idea,
			List<String> choices,
			String resume,
			boolean image,
			String proposition) {
	}
}
