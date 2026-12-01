package com.appv4.auth.infrastructure.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.DeciderProjetUseCase;
import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.out.JwtTokenDecoder.AuthenticatedUser;
import com.appv4.configuration.OpenApiConfiguration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Projet lu et décidé par un parent (BACK-70, BACK-88).
 *
 * <p><b>Business :</b> le partage lit. Seul le référent autorise, arrête ou valide.
 * <p><b>Technique :</b> {@code /api/int/parent/children/{childId}/projet}.
 * <p><b>Métier / flow :</b> filtre JWT → ce controller → offre ou décision.
 */
@RestController
@RequestMapping("/api/int/parent/children/{childId}/projet")
@Tag(name = "Parent — projet")
@SecurityRequirement(name = OpenApiConfiguration.BEARER_JWT)
public class ParentProjetController {

	private final ProjetOffreUseCase offre;

	private final DeciderProjetUseCase decisions;

	public ParentProjetController(ProjetOffreUseCase offre, DeciderProjetUseCase decisions) {
		this.offre = offre;
		this.decisions = decisions;
	}

	@GetMapping
	@Operation(operationId = "readParentProjet", summary = "Lire le Projet d'un enfant")
	public ResponseEntity<ProjetResponse> read(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(ProjetResponse.from(decisions.lire(user.userId(), user.activeRole(), childId)));
	}

	@PostMapping("/autorisation")
	@Operation(operationId = "allowParentProjet", summary = "Autoriser ou retirer l'offre de Projet")
	public ResponseEntity<ProjetResponse> allow(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId,
			@RequestBody AllowProjetRequest request) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(ProjetResponse.from(
				offre.autoriser(user.userId(), user.activeRole(), childId, request.allowed())));
	}

	@PostMapping("/arret")
	@Operation(operationId = "stopParentProjet", summary = "Arrêter le Projet ouvert")
	public ResponseEntity<ProjetResponse> stop(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(ProjetResponse.from(decisions.arreter(user.userId(), user.activeRole(), childId)));
	}

	@PostMapping("/{projectId}/validation")
	@Operation(operationId = "validateParentProjet", summary = "Valider un Projet fini")
	public ResponseEntity<ProjetResponse> validate(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId,
			@PathVariable long projectId) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(ProjetResponse.from(
				decisions.valider(user.userId(), user.activeRole(), childId, projectId)));
	}

	public record AllowProjetRequest(boolean allowed) {
	}
}
