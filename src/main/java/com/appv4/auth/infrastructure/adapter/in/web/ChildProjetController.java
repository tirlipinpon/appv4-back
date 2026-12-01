package com.appv4.auth.infrastructure.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.ProjetOffreUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Offre du Projet pour l'enfant connecté (BACK-70).
 *
 * <p><b>Business :</b> sous 8 ans, l'accueil ne dessine rien.
 * <p><b>Technique :</b> {@code GET /api/ext/projet} avec Bearer enfant.
 * <p><b>Métier / flow :</b> adapter in → {@link ProjetOffreUseCase}. Pas d'appel au modèle.
 */
@RestController
@RequestMapping("/api/ext/projet")
@Tag(name = "Enfant — projet")
public class ChildProjetController {

	private final ProjetOffreUseCase offre;

	public ChildProjetController(ProjetOffreUseCase offre) {
		this.offre = offre;
	}

	@GetMapping
	@Operation(operationId = "readChildProjet", summary = "Lire l'offre de Projet de l'enfant")
	public ResponseEntity<ProjetResponse> read(
			@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
		return ResponseEntity.ok(ProjetResponse.from(offre.lireEnfant(bearer(authorization))));
	}

	private static String bearer(String authorization) {
		if (authorization == null || !authorization.startsWith("Bearer ")) {
			return "";
		}
		return authorization.substring(7).trim();
	}
}
