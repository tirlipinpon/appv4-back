package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetSessionPort;
import com.appv4.auth.application.port.out.ProjetSessionPort.Session;

/**
 * Fil du projet ouvert (BACK-85).
 *
 * <p><b>Business :</b> un enfant n'a qu'un projet ouvert.
 * <p><b>Technique :</b> {@code back_child_projects}. Absent du profil {@code test}.
 * <p><b>Métier / flow :</b> adaptateur out du fil.
 */
@Component
@Profile("!test")
public class ProjetSessionPersistenceAdapter implements ProjetSessionPort {

	private final BackChildProjectJpaRepository projects;

	public ProjetSessionPersistenceAdapter(BackChildProjectJpaRepository projects) {
		this.projects = projects;
	}

	@Override
	public Optional<Session> findOpen(long childId) {
		return projects.findByChildIdAndState(childId, "ouvert").map(BackChildProjectEntity::toSession);
	}

	@Override
	public Session create(long childId, String question) {
		BackChildProjectEntity saved = projects.save(BackChildProjectEntity.open(childId, question));
		return saved.toSession();
	}

	@Override
	public void save(Session session) {
		BackChildProjectEntity entity = projects.findById(session.id()).orElseThrow();
		entity.copy(session);
		projects.save(entity);
	}
}
