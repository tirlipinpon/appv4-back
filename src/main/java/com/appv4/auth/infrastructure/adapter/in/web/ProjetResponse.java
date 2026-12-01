package com.appv4.auth.infrastructure.adapter.in.web;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.appv4.auth.application.port.in.MenerProjetUseCase.Ouvert;
import com.appv4.auth.application.port.in.MenerProjetUseCase.ProjetVue;
import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;

/**
 * Lecture du Projet. Sous 8 ans, seul {@code visible} part : l'écran ne dessine pas de Projet.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjetResponse(boolean visible, Boolean offer, Fil open) {

	public record Fil(
			long id,
			String step,
			String question,
			String understood,
			String attendu,
			List<String> options,
			List<String> choices) {
	}

	static ProjetResponse from(ProjetLecture lecture) {
		if (!lecture.visible()) {
			return new ProjetResponse(false, null, null);
		}
		return new ProjetResponse(true, lecture.offer(), null);
	}

	static ProjetResponse from(ProjetVue vue) {
		if (!vue.visible()) {
			return new ProjetResponse(false, null, null);
		}
		Ouvert open = vue.open();
		if (open == null) {
			return new ProjetResponse(true, vue.offer(), null);
		}
		return new ProjetResponse(true, false, new Fil(
				open.id(),
				open.step(),
				open.question(),
				open.understood(),
				open.attendu(),
				open.options(),
				open.choices()));
	}
}
