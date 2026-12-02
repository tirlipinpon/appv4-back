package com.appv4.ai.application.service;

import java.util.List;

import com.appv4.ai.application.ConnexionModele;
import com.appv4.ai.application.port.out.RouteBesoin;
import com.appv4.ai.application.port.out.RouteBesoinPort;

/**
 * Rattache un besoin dont le branchement n'est plus utilisable.
 *
 * <p><b>Business :</b> le besoin reste sur une ligne dont l'essai a répondu, et la phrase dit pourquoi.
 * <p><b>Technique :</b> la phrase est gardée sur le besoin. La page la montre telle quelle.
 * <p><b>Métier / flow :</b> suppression, clé remplacée, essai raté, ou lecture des besoins.
 */
final class RepliBesoin {

	private RepliBesoin() {
	}

	static String supprimee(String fournisseur, String modele) {
		return defaut("la connexion " + fournisseur + " " + modele + " a été supprimée.");
	}

	static String cleRemplacee(String fournisseur, String modele) {
		return defaut("la clé de " + fournisseur + " " + modele + " a été remplacée.");
	}

	static String essaiRate(String fournisseur, String modele) {
		return defaut("l'essai de " + fournisseur + " " + modele + " n'a plus répondu.");
	}

	static String plusUtilisable(String fournisseur, String modele) {
		return defaut("la connexion " + fournisseur + " " + modele + " n'est plus utilisable.");
	}

	static String plusAucune(String fournisseur, String modele) {
		return "Ce besoin n'a plus de connexion utilisable. Il était lié à " + fournisseur + " " + modele + ".";
	}

	static void detacher(
			RouteBesoinPort routes,
			List<ConnexionModele> connexions,
			String fournisseur,
			String modele,
			String avertissement) {
		ConnexionModele defaut = defaut(connexions);
		for (RouteBesoin route : List.copyOf(routes.toutes())) {
			if (!memeCouple(route, fournisseur, modele)) {
				continue;
			}
			if (defaut == null) {
				routes.enregistrer(copie(route, route.fournisseur(), route.modele(), plusAucune(fournisseur, modele)));
			} else {
				routes.enregistrer(copie(route, defaut.fournisseur(), defaut.modele(), avertissement));
			}
		}
	}

	static void reparer(RouteBesoinPort routes, List<ConnexionModele> connexions) {
		ConnexionModele defaut = defaut(connexions);
		for (RouteBesoin route : List.copyOf(routes.toutes())) {
			if (utilisable(connexions, route.fournisseur(), route.modele())) {
				continue;
			}
			if (defaut == null) {
				String texte = plusAucune(route.fournisseur(), route.modele());
				if (texte.equals(route.avertissement())) {
					continue;
				}
				routes.enregistrer(copie(route, route.fournisseur(), route.modele(), texte));
				continue;
			}
			String texte = vide(route.avertissement())
					? plusUtilisable(route.fournisseur(), route.modele())
					: route.avertissement();
			RouteBesoin suivant = copie(route, defaut.fournisseur(), defaut.modele(), texte);
			if (meme(route, suivant)) {
				continue;
			}
			routes.enregistrer(suivant);
		}
	}

	private static String defaut(String raison) {
		return "Ce besoin utilise le fournisseur par défaut, parce que " + raison;
	}

	private static ConnexionModele defaut(List<ConnexionModele> connexions) {
		for (ConnexionModele connexion : connexions) {
			if (connexion.parDefaut() && connexion.essaiReussi()) {
				return connexion;
			}
		}
		return null;
	}

	private static boolean utilisable(List<ConnexionModele> connexions, String fournisseur, String modele) {
		for (ConnexionModele connexion : connexions) {
			if (connexion.essaiReussi() && connexion.fournisseur().equals(fournisseur) && connexion.modele().equals(modele)) {
				return true;
			}
		}
		return false;
	}

	private static boolean memeCouple(RouteBesoin route, String fournisseur, String modele) {
		return route.fournisseur().equals(fournisseur) && route.modele().equals(modele);
	}

	private static boolean meme(RouteBesoin gauche, RouteBesoin droite) {
		return gauche.fournisseur().equals(droite.fournisseur())
				&& gauche.modele().equals(droite.modele())
				&& texte(gauche.avertissement()).equals(texte(droite.avertissement()));
	}

	private static boolean vide(String texte) {
		return texte == null || texte.isBlank();
	}

	private static String texte(String valeur) {
		return valeur == null ? "" : valeur;
	}

	private static RouteBesoin copie(RouteBesoin route, String fournisseur, String modele, String avertissement) {
		return new RouteBesoin(
				route.code(),
				route.nom(),
				fournisseur,
				modele,
				route.actif(),
				route.consigne(),
				avertissement);
	}
}
