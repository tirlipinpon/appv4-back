package com.appv4.auth.infrastructure.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.appv4.auth.application.port.in.ProjetOffreUseCase;
import com.appv4.auth.application.port.out.JwtTokenDecoder.AuthenticatedUser;
import com.appv4.configuration.OpenApiConfiguration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Offre du Projet lue par un parent (BACK-70).
 *
 * <p><b>Business :</b> le parent référent autorise avant les 7 jours. Un parent en partage lit seulement.
 * <p><b>Technique :</b> {@code /api/int/parent/children/{childId}/projet}.
 * <p><b>Métier / flow :</b> filtre JWT → ce controller → {@link ProjetOffreUseCase}.
 */
@RestController
@RequestMapping("/api/int/parent/children/{childId}/projet")
@Tag(name = "Parent — projet")
@SecurityRequirement(name = OpenApiConfiguration.BEARER_JWT)
public class ParentProjetController {

	private final ProjetOffreUseCase offre;

	public ParentProjetController(ProjetOffreUseCase offre) {
		this.offre = offre;
	}

	@GetMapping
	@Operation(operationId = "readParentProjet", summary = "Lire l'offre de Projet d'un enfant")
	public ResponseEntity<ProjetResponse> read(
			@AuthenticationPrincipal AuthenticatedUser principal,
			@PathVariable long childId) {
		AuthenticatedUser user = CurrentAuth.require(principal);
		return ResponseEntity.ok(ProjetResponse.from(offre.lireParent(user.userId(), user.activeRole(), childId)));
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

	public record AllowProjetRequest(boolean allowed) {
	}
}
