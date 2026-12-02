package com.appv4.ai.application;

import java.time.Instant;

/**
 * Un branchement lisible par l'admin.
 *
 * <p><b>Business :</b> le fournisseur, le modèle, l'essai et la marque se relisent. La clé ne revient pas.
 * <p><b>Technique :</b> {@code essaiLe} est l'instant de l'essai qui a répondu.
 */
public record ConnexionModele(
		long id,
		String fournisseur,
		String modele,
		boolean essaiReussi,
		boolean parDefaut,
		Instant essaiLe) {

	public ConnexionModele(long id, String fournisseur, String modele) {
		this(id, fournisseur, modele, false, false, null);
	}
}
