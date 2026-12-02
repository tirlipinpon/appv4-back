package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetMessagePort;

/**
 * Messages du fil (BACK-87).
 *
 * <p><b>Business :</b> un refus d'image reste visible ; le guide lit aussi les tours Q/R.
 * <p><b>Technique :</b> {@code back_child_project_messages}. Absent du profil {@code test}.
 */
@Component
@Profile("!test")
public class ProjetMessagePersistenceAdapter implements ProjetMessagePort {

	private final BackChildProjectMessageJpaRepository messages;

	public ProjetMessagePersistenceAdapter(BackChildProjectMessageJpaRepository messages) {
		this.messages = messages;
	}

	@Override
	public void add(long projectId, String role, String body) {
		messages.save(BackChildProjectMessageEntity.of(projectId, role, body));
	}

	@Override
	public List<String> bodies(long projectId) {
		return lignes(projectId).stream()
				.filter(ligne -> "notice".equals(ligne.role()))
				.map(Ligne::body)
				.toList();
	}

	@Override
	public List<Ligne> lignes(long projectId) {
		return messages.findByProjectIdOrderByIdAsc(projectId).stream()
				.map(entity -> new Ligne(entity.role(), entity.body()))
				.toList();
	}
}
