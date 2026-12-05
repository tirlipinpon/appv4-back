package com.appv4.auth.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config Google Address Validation (BACK-96, ADR 0032) — clé via env, jamais committée.
 *
 * <p><b>Business :</b> sans clé, la voie « adresse » du sélecteur École répond « indisponible » ;
 * la recherche par nom marche quand même.
 * <p><b>Technique :</b> {@code APPV4_GOOGLE_ADDRESS_VALIDATION_API_KEY} (console Google Cloud, API
 * « Address Validation » activée). L'URI reste surchargeable pour les tests.
 */
@ConfigurationProperties(prefix = "appv4.address-validation")
public class AddressValidationProperties {

	private String apiKey = "";
	private String uri = "https://addressvalidation.googleapis.com/v1:validateAddress";

	public boolean isConfigured() {
		return apiKey != null && !apiKey.isBlank();
	}

	public String getApiKey() {
		return apiKey;
	}

	public void setApiKey(String apiKey) {
		this.apiKey = apiKey;
	}

	public String getUri() {
		return uri;
	}

	public void setUri(String uri) {
		this.uri = uri;
	}
}
