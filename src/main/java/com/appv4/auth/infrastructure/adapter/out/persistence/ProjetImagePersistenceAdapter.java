package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.ProjetImagePort;

/**
 * WebP du Projet (BACK-87).
 *
 * <p><b>Business :</b> un WebP gardé compte dans le quota.
 * <p><b>Technique :</b> {@code back_child_project_images}. Absent du profil {@code test}.
 */
@Component
@Profile("!test")
public class ProjetImagePersistenceAdapter implements ProjetImagePort {

	private final BackChildProjectImageJpaRepository images;

	public ProjetImagePersistenceAdapter(BackChildProjectImageJpaRepository images) {
		this.images = images;
	}

	@Override
	public int count(long projectId) {
		return images.countByProjectId(projectId);
	}

	@Override
	public void save(long projectId, byte[] webp) {
		images.save(BackChildProjectImageEntity.of(projectId, webp));
	}

	@Override
	public List<byte[]> list(long projectId) {
		return images.findByProjectIdOrderByIdAsc(projectId).stream()
				.map(BackChildProjectImageEntity::webp)
				.toList();
	}
}
