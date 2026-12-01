package com.appv4.auth.application.port.out;

import java.time.Instant;
import java.util.Optional;

/**
 * Fiche lue pour décider l'offre d'un Projet (BACK-70).
 *
 * <p><b>Business :</b> l'âge et la date de la fiche décident. L'autorisation est un geste du référent.
 * <p><b>Technique :</b> {@code back_children.project_offer_allowed} et {@code back_child_projects}.
 * <p><b>Métier / flow :</b> le cas d'usage lit, puis pose ou retire l'autorisation.
 */
public interface ProjetFichePort {

	Optional<Fiche> find(long childId);

	boolean owned(long parentUserId, long childId);

	void allow(long childId, boolean allowed);

	record Fiche(
			int age,
			Instant createdAt,
			boolean active,
			boolean offerAllowed,
			boolean open,
			boolean ever) {
	}
}
