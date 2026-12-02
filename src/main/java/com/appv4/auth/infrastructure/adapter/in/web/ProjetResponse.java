package com.appv4.auth.infrastructure.adapter.in.web;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.appv4.auth.application.port.in.MenerProjetUseCase.Clos;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Ouvert;
import com.appv4.auth.application.port.in.MenerProjetUseCase.Pack;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;

/**
 * Lecture du Projet. Sous 8 ans, seul {@code visible} part : l'écran ne dessine pas de Projet.
 *
 * <p><b>Business :</b> chaque Projet porte sa date de création, son statut en clair et son idée si elle existe.
 * <p><b>Technique :</b> {@code createdAt} vient de la ligne. Les libellés viennent de {@link ProjetTextes}.
 * <p><b>Métier / flow :</b> même forme pour l'enfant et pour le parent.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjetResponse(boolean visible, Boolean offer, Fil open, List<ClosFil> closed) {

	public record Fil(
			long id,
			String step,
			String question,
			String understood,
			String attendu,
			List<String> options,
			List<String> choices,
			PackFil pack,
			String notice,
			List<String> images,
			List<String> messages,
			Instant createdAt,
			String idea,
			String stateLabel,
			String stepLabel,
			String attenduLabel) {
	}

	public record ClosFil(
			long id,
			String state,
			PackFil pack,
			List<String> images,
			List<String> messages,
			String stopPhrase,
			Boolean validated,
			Instant createdAt,
			String idea,
			String stateLabel) {
	}

	public record PackFil(
			String idea,
			List<String> choices,
			String resume,
			boolean image,
			String proposition) {
	}

	static ProjetResponse from(ProjetLecture lecture) {
		if (!lecture.visible()) {
			return new ProjetResponse(false, null, null, null);
		}
		return new ProjetResponse(true, lecture.offer(), null, null);
	}

	static ProjetResponse from(ProjetVue vue) {
		if (!vue.visible()) {
			return new ProjetResponse(false, null, null, null);
		}
		Fil open = vue.open() == null ? null : fil(vue.open());
		List<ClosFil> closed = vue.closed().stream().map(ProjetResponse::clos).toList();
		return new ProjetResponse(true, open == null ? vue.offer() : false, open, closed.isEmpty() ? null : closed);
	}

	private static Fil fil(Ouvert open) {
		return new Fil(
				open.id(),
				open.step(),
				open.question(),
				open.understood(),
				open.attendu(),
				open.options(),
				open.choices(),
				pack(open.pack()),
				open.notice(),
				emptyToNull(open.images()),
				emptyToNull(open.messages()),
				open.createdAt(),
				blankToNull(open.idea()),
				ProjetTextes.etat("ouvert"),
				ProjetTextes.etape(open.step()),
				ProjetTextes.attendu(open.attendu()));
	}

	private static ClosFil clos(Clos clos) {
		return new ClosFil(
				clos.id(),
				clos.state(),
				pack(clos.pack()),
				emptyToNull(clos.images()),
				emptyToNull(clos.messages()),
				clos.stopPhrase(),
				clos.validated(),
				clos.createdAt(),
				blankToNull(clos.idea()),
				ProjetTextes.etat(clos.state()));
	}

	private static PackFil pack(Pack pack) {
		if (pack == null) {
			return null;
		}
		return new PackFil(pack.idea(), pack.choices(), pack.resume(), pack.image(), pack.proposition());
	}

	private static List<String> emptyToNull(List<String> values) {
		return values == null || values.isEmpty() ? null : values;
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value;
	}
}
