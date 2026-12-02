package com.appv4.auth.application.port.out;

import java.util.List;

/**
 * Lignes du fil d'un Projet (BACK-87).
 *
 * <p><b>Business :</b> un refus d'image reste visible ; le guide reçoit aussi l'historique Q/R.
 * <p><b>Technique :</b> table {@code back_child_project_messages}.
 * <p><b>Métier / flow :</b> écrit après un refus ou un tour de précision, relu avec le Projet.
 */
public interface ProjetMessagePort {

	/**
	 * Une ligne persistée du fil.
	 *
	 * <p>{@code notice} = refus d'image affiché à l'enfant ;
	 * {@code assistant}/{@code user} = historique pour le modèle.
	 */
	record Ligne(String role, String body) {
	}

	void add(long projectId, String role, String body);

	/** Corps visibles à l'enfant (refus / notices). */
	List<String> bodies(long projectId);

	/** Historique complet (rôles inclus) pour l'appel au modèle. */
	List<Ligne> lignes(long projectId);
}
