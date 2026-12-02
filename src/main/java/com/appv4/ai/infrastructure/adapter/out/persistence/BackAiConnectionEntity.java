package com.appv4.ai.infrastructure.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Connexion gardée pour un essai (BACK-84).
 *
 * <p><b>Business :</b> la clé reste en base. L'admin ne la relit pas.
 * <p><b>Technique :</b> table {@code back_ai_connections}.
 */
@Entity
@Table(name = "back_ai_connections")
public class BackAiConnectionEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 64)
	private String provider;

	@Column(nullable = false, length = 120)
	private String model;

	@Column(name = "api_key", nullable = false, length = 500)
	private String apiKey;

	@Column(name = "tested_ok", nullable = false)
	private boolean testedOk;

	@Column(name = "tested_at")
	private Instant testedAt;

	@Column(name = "is_default", nullable = false)
	private boolean isDefault;

	protected BackAiConnectionEntity() {
	}

	public BackAiConnectionEntity(String provider, String model, String apiKey) {
		this.provider = provider;
		this.model = model;
		this.apiKey = apiKey;
	}

	public Long getId() {
		return id;
	}

	public String getProvider() {
		return provider;
	}

	public String getModel() {
		return model;
	}

	public String getApiKey() {
		return apiKey;
	}

	public boolean isTestedOk() {
		return testedOk;
	}

	public Instant getTestedAt() {
		return testedAt;
	}

	public boolean isDefault() {
		return isDefault;
	}

	public void remplacerCle(String apiKey) {
		this.apiKey = apiKey;
		this.testedOk = false;
		this.testedAt = null;
		this.isDefault = false;
	}

	public void noterEssai(boolean reussi, Instant quand) {
		this.testedOk = reussi;
		this.testedAt = reussi ? quand : null;
		if (!reussi) {
			this.isDefault = false;
		}
	}

	public void marquerDefaut(boolean valeur) {
		this.isDefault = valeur;
	}
}
