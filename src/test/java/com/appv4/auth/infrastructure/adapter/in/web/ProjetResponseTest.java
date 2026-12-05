package com.appv4.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.appv4.auth.application.port.in.MenerProjetUseCase.Clos;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Ouvert;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;

class ProjetResponseTest {

	private static final Instant CREATED = Instant.parse("2026-12-01T08:15:00Z");

	@Test
	void unOuvertPorteLaDateLeStatutEtLIdee() {
		Ouvert open = new Ouvert(
				4L,
				"idee",
				"Quelle idée ?",
				null,
				"libre",
				List.of(),
				List.of(),
				null,
				null,
				List.of(),
				List.of(),
				CREATED,
				"un jeu");

		ProjetResponse response = ProjetResponse.from(new ProjetVue(true, false, open, List.of()));

		assertThat(response.open().createdAt()).isEqualTo(CREATED);
		assertThat(response.open().idea()).isEqualTo("un jeu");
		assertThat(response.open().stateLabel()).isEqualTo("Ouvert");
		assertThat(response.open().stepLabel()).isEqualTo("Idée");
		assertThat(response.open().attenduLabel()).isEqualTo("Texte libre");
	}

	@Test
	void unClosPorteLeStatutEnClair() {
		Clos closed = new Clos(4L, "arrete", null, List.of(), List.of(), "Arrêté par Camille.", false, CREATED, "jeu");

		ProjetResponse response = ProjetResponse.from(new ProjetVue(true, false, null, List.of(closed)));

		assertThat(response.closed()).hasSize(1);
		assertThat(response.closed().get(0).stateLabel()).isEqualTo("Arrêté");
		assertThat(response.closed().get(0).createdAt()).isEqualTo(CREATED);
		assertThat(response.closed().get(0).idea()).isEqualTo("jeu");
	}
}
