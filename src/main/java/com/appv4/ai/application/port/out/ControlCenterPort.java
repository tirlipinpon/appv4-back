package com.appv4.ai.application.port.out;

import java.util.List;
import java.util.Optional;

import com.appv4.ai.application.ExecutionCentre;
import com.appv4.ai.application.LienBesoin;
import com.appv4.ai.application.MessageIa;
import com.appv4.ai.application.ModeleCentre;

/**
 * Accès à AI Control Center pour les besoins de l'app.
 *
 * <p><b>Business :</b> les clés des fournisseurs restent dans Control Center. L'app ne les relit pas.
 * <p><b>Technique :</b> {@link #actif()} est faux tant que l'adresse ou le compte de service manque.
 * Déclarer un besoin est idempotent et n'efface ni la consigne locale ni l'historique.
 * <p><b>Métier / flow :</b> réglage admin et appel d'un besoin → ce port → API Control Center.
 */
public interface ControlCenterPort {

	boolean actif();

	void assurerApplication();

	void declarer(String code, String label);

	List<ModeleCentre> modeles();

	Optional<LienBesoin> lien(String code);

	void choisir(String code, String modelId);

	ExecutionCentre executer(String code, String requestId, List<MessageIa> messages);
}
