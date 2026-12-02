package com.appv4.ai.application.port.in;

import java.util.List;

import com.appv4.ai.application.ConnexionModele;
import com.appv4.ai.application.EssaiConnexion;

/**
 * Enregistrer un branchement et l'essayer.
 *
 * <p><b>Business :</b> seul l'admin ajoute un modèle, remplace sa clé, ou le retire.
 * <p><b>Technique :</b> une clé vide n'écrit rien. Une maison sans adresse est gardée, et l'essai échoue.
 * <p><b>Métier / flow :</b> page IA → ce port → adaptateur. Le cumul des besoins n'est pas touché.
 */
public interface ConnexionModeleUseCase {

	List<ConnexionModele> lister(long callerId);

	ConnexionModele creer(long callerId, String fournisseur, String modele, String cle);

	ConnexionModele remplacerCle(long callerId, long connexionId, String cle);

	void supprimer(long callerId, long connexionId);

	ConnexionModele choisirDefaut(long callerId, long connexionId);

	EssaiConnexion essayer(long callerId, long connexionId);
}
