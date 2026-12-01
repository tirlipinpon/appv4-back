package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetImagePort;

/** Présent seulement pour démarrer le contexte des tests web, sans base. */
@Component
@Profile("test")
public class ProjetImageTestAdapter implements ProjetImagePort {

	@Override
	public int count(long projectId) {
		return 0;
	}

	@Override
	public void save(long projectId, byte[] webp) {
	}

	@Override
	public List<byte[]> list(long projectId) {
		return List.of();
	}
}
