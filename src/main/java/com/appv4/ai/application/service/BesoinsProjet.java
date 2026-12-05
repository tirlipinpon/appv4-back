package com.appv4.ai.application.service;

import java.util.List;
import java.util.Optional;

import com.appv4.ai.application.ConsigneAnalyse;
import com.appv4.ai.application.ConsigneProjet;
import com.appv4.ai.application.port.out.RouteBesoin;
import com.appv4.ai.application.port.out.RouteBesoinPort;

/**
 * Pose les besoins métier manquants (Projet BACK-89, Analyse BACK-39).
 *
 * <p><b>Business :</b> chaque besoin a déjà une consigne, que l'admin peut remplacer.
 * <p><b>Technique :</b> n'écrase pas un besoin déjà là, même si sa consigne est vide.
 * <p><b>Métier / flow :</b> appelé avant une lecture admin et avant un appel au modèle.
 */
final class BesoinsProjet {

	private BesoinsProjet() {
	}

	static void assurer(RouteBesoinPort routes, List<RouteBesoin> depart) {
		RouteBesoin base = routes.trouver("question-draft").orElse(null);
		if (base == null) {
			for (RouteBesoin route : depart) {
				if ("question-draft".equals(route.code())) {
					base = route;
					break;
				}
			}
		}
		if (base == null && !depart.isEmpty()) {
			base = depart.get(0);
		}
		if (base == null) {
			return;
		}
		poser(routes, "project-dialogue", "Guider un projet", ConsigneProjet.DIALOGUE, base);
		poser(routes, "project-image", "Illustrer un projet", ConsigneProjet.IMAGE, base);
		poser(
				routes,
				"child-strengths-weaknesses",
				"Analyser forces et faiblesses",
				ConsigneAnalyse.TEXTE,
				base);
	}

	private static void poser(RouteBesoinPort routes, String code, String nom, String consigne, RouteBesoin base) {
		Optional<RouteBesoin> actuel = routes.trouver(code);
		if (actuel.isPresent()) {
			return;
		}
		routes.enregistrer(new RouteBesoin(code, nom, base.fournisseur(), base.modele(), true, consigne));
	}
}
