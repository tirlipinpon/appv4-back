package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Projet d'un enfant (BACK-70).
 *
 * <p><b>Business :</b> un seul ouvert à la fois. Cette story ne remplit pas encore le fil.
 * <p><b>Technique :</b> table {@code back_child_projects}.
 */
@Entity
@Table(name = "back_child_projects")
public class BackChildProjectEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "child_id", nullable = false)
	private long childId;

	@Column(nullable = false, length = 16)
	private String state;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt = Instant.now();

	protected BackChildProjectEntity() {
	}

	public long getChildId() {
		return childId;
	}

	public String getState() {
		return state;
	}
}
