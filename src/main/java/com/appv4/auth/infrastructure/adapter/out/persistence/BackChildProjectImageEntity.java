package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * WebP d'un Projet (BACK-87).
 *
 * <p><b>Business :</b> seul cet octet compté dans le quota.
 * <p><b>Technique :</b> table {@code back_child_project_images}.
 */
@Entity
@Table(name = "back_child_project_images")
public class BackChildProjectImageEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "project_id", nullable = false)
	private long projectId;

	@Column(nullable = false, columnDefinition = "bytea")
	private byte[] webp;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected BackChildProjectImageEntity() {
	}

	static BackChildProjectImageEntity of(long projectId, byte[] webp) {
		BackChildProjectImageEntity entity = new BackChildProjectImageEntity();
		entity.projectId = projectId;
		entity.webp = webp;
		return entity;
	}

	byte[] webp() {
		return webp;
	}
}
