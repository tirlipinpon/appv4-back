package com.appv4.ai.application.port.out;

/**
 * La route d'un besoin vers un fournisseur et un modèle (BACK-30).
 *
 * <p><b>Business :</b> un besoin inactif ne part pas. Le nom est celui que l'admin lira.
 * <p><b>Technique :</b> {@code code} est stable. {@code consigne} vide : l'appel n'ajoute pas de texte d'aide.
 */
public record RouteBesoin(
		String code,
		String nom,
		String fournisseur,
		String modele,
		boolean actif,
		String consigne,
		String avertissement) {

	public RouteBesoin(String code, String nom, String fournisseur, String modele, boolean actif, String consigne) {
		this(code, nom, fournisseur, modele, actif, consigne, null);
	}

	public RouteBesoin(String code, String nom, String fournisseur, String modele, boolean actif) {
		this(code, nom, fournisseur, modele, actif, "");
	}
}
