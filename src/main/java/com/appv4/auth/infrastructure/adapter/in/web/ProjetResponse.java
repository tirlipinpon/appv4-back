package com.appv4.auth.infrastructure.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.appv4.auth.application.port.in.ProjetOffreUseCase.ProjetLecture;

/**
 * Lecture de l'offre. Sous 8 ans, seul {@code visible} part : l'écran ne dessine pas de Projet.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjetResponse(boolean visible, Boolean offer) {

	static ProjetResponse from(ProjetLecture lecture) {
		if (!lecture.visible()) {
			return new ProjetResponse(false, null);
		}
		return new ProjetResponse(true, lecture.offer());
	}
}
