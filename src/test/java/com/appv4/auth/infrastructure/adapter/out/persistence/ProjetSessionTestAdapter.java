package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetSessionPort;

/** Présent seulement pour démarrer le contexte des tests web, sans base. */
@Component
@Profile("test")
public class ProjetSessionTestAdapter implements ProjetSessionPort {

	@Override
	public Optional<Session> findOpen(long childId) {
		return Optional.empty();
	}

	@Override
	public Optional<Session> findById(long projectId) {
		return Optional.empty();
	}

	@Override
	public List<Session> findClosed(long childId) {
		return List.of();
	}

	@Override
	public Session create(long childId, String question) {
		throw new UnsupportedOperationException();
	}

	@Override
	public void save(Session session) {
	}
}
