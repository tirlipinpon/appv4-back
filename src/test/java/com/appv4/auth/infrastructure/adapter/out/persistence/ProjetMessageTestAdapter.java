package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetMessagePort;

/** Présent seulement pour démarrer le contexte des tests web, sans base. */
@Component
@Profile("test")
public class ProjetMessageTestAdapter implements ProjetMessagePort {

	@Override
	public void add(long projectId, String role, String body) {
	}

	@Override
	public List<String> bodies(long projectId) {
		return List.of();
	}

	@Override
	public List<Ligne> lignes(long projectId) {
		return List.of();
	}
}
