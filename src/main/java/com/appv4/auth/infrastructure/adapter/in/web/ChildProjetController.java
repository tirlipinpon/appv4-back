package com.appv4.auth.infrastructure.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.MenerProjetUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Fil du Projet pour l'enfant connecté (BACK-70, BACK-85).
 *
 * <p><b>Business :</b> sous 8 ans, l'accueil ne dessine rien. Créer ne parle pas au modèle.
 * <p><b>Technique :</b> {@code /api/ext/projet} avec Bearer enfant.
 * <p><b>Métier / flow :</b> adapter in → {@link MenerProjetUseCase}. Le résumé n'est pas ici.
 */
@RestController
@RequestMapping("/api/ext/projet")
@Tag(name = "Enfant — projet")
public class ChildProjetController {

	private final MenerProjetUseCase fil;

	public ChildProjetController(MenerProjetUseCase fil) {
		this.fil = fil;
	}

	@GetMapping
	@Operation(operationId = "readChildProjet", summary = "Lire le Projet de l'enfant")
	public ResponseEntity<ProjetResponse> read(
			@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
		return ResponseEntity.ok(ProjetResponse.from(fil.lire(bearer(authorization))));
	}

	@PostMapping
	@Operation(operationId = "createChildProjet", summary = "Ouvrir un Projet")
	public ResponseEntity<ProjetResponse> create(
			@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
		return ResponseEntity.ok(ProjetResponse.from(fil.creer(bearer(authorization))));
	}

	@PostMapping("/reponse")
	@Operation(operationId = "answerChildProjet", summary = "Répondre dans le fil")
	public ResponseEntity<ProjetResponse> answer(
			@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
			@RequestBody(required = false) ReponseRequest request) {
		String text = request == null ? "" : request.text();
		return ResponseEntity.ok(ProjetResponse.from(fil.repondre(bearer(authorization), text)));
	}

	private static String bearer(String authorization) {
		if (authorization == null || !authorization.startsWith("Bearer ")) {
			return "";
		}
		return authorization.substring(7).trim();
	}

	public record ReponseRequest(String text) {
	}
}
