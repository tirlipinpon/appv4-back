package com.appv4.auth.application.port.in;

import java.time.Instant;
import java.util.List;

/**
 * Fil d'un Projet (BACK-85, BACK-86, BACK-87).
 *
 * <p><b>Business :</b> l'enfant précise, valide, puis accepte ou refuse l'image.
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
			Pack pack,
			String notice,
			List<String> images,
			List<String> messages,
			Instant createdAt,
			String idea) {
	}

	record Clos(
			long id,
			String state,
			Pack pack,
			List<String> images,
			List<String> messages,
			String stopPhrase,
			boolean validated,
			Instant createdAt,
			String idea) {
	}

	record Pack(
			String idea,
			List<String> choices,
			String resume,
			boolean image,
			String proposition) {
	}
}
