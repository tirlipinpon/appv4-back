package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetFichePort;

/**
 * Fiche et projets déjà là, pour l'offre (BACK-70).
 *
 * <p><b>Business :</b> l'âge et l'autorisation restent sur la fiche. Un projet ouvert ferme l'offre.
 * <p><b>Technique :</b> {@code back_children} et {@code back_child_projects}.
 * <p><b>Métier / flow :</b> adaptateur out du cas d'usage de l'offre.
 */
@Component
@Profile("!test")
public class ProjetFichePersistenceAdapter implements ProjetFichePort {

	private final BackChildJpaRepository children;

	private final BackChildProjectJpaRepository projects;

	public ProjetFichePersistenceAdapter(BackChildJpaRepository children, BackChildProjectJpaRepository projects) {
		this.children = children;
		this.projects = projects;
	}

	@Override
	public Optional<Fiche> find(long childId) {
		return children.findById(childId).map(child -> new Fiche(
				child.getAge(),
				child.getCreatedAt(),
				child.isActive(),
				child.isProjectOfferAllowed(),
				projects.existsByChildIdAndState(childId, "ouvert"),
				projects.existsByChildId(childId)));
	}

	@Override
	public boolean owned(long parentUserId, long childId) {
		return children.findByIdAndParentUserId(childId, parentUserId).isPresent();
	}

	@Override
	public void allow(long childId, boolean allowed) {
		BackChildEntity child = children.findById(childId).orElseThrow();
		child.setProjectOfferAllowed(allowed);
		children.save(child);
	}
}
