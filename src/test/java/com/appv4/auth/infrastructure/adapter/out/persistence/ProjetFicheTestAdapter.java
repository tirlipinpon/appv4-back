package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetFichePort;

/** Présent seulement pour démarrer le contexte des tests web, sans base. */
@Component
@Profile("test")
public class ProjetFicheTestAdapter implements ProjetFichePort {

	@Override
	public Optional<Fiche> find(long childId) {
		return Optional.empty();
	}

	@Override
	public boolean owned(long parentUserId, long childId) {
		return false;
	}

	@Override
	public void allow(long childId, boolean allowed) {
	}
}
