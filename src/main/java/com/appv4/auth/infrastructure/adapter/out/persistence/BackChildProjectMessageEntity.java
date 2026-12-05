package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Ligne du fil d'un Projet (BACK-87).
 *
 * <p><b>Business :</b> un refus d'image reste dans le fil.
 * <p><b>Technique :</b> table {@code back_child_project_messages}.
 */
@Entity
@Table(name = "back_child_project_messages")
public class BackChildProjectMessageEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "project_id", nullable = false)
	private long projectId;

	@Column(nullable = false, length = 16)
	private String role;

	@Column(nullable = false, columnDefinition = "text")
	private String body;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected BackChildProjectMessageEntity() {
	}

	static BackChildProjectMessageEntity of(long projectId, String role, String body) {
		BackChildProjectMessageEntity entity = new BackChildProjectMessageEntity();
		entity.projectId = projectId;
		entity.role = role;
		entity.body = body;
		return entity;
	}

	String role() {
		return role;
	}

	String body() {
		return body;
	}
}
