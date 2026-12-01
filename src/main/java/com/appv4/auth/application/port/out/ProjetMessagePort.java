package com.appv4.auth.application.port.out;

import java.util.List;

/**
 * Lignes du fil d'un Projet (BACK-87).
 *
 * <p><b>Business :</b> un refus d'image reste visible, sans octet.
 * <p><b>Technique :</b> table {@code back_child_project_messages}.
 * <p><b>Métier / flow :</b> écrit après un refus, relu avec le Projet.
 */
public interface ProjetMessagePort {

	void add(long projectId, String role, String body);

	List<String> bodies(long projectId);
}
