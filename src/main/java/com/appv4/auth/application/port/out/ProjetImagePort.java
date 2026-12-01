package com.appv4.auth.application.port.out;

import java.util.List;

/**
 * Images WebP d'un Projet (BACK-87).
 *
 * <p><b>Business :</b> seul un WebP gardé compte dans le quota.
 * <p><b>Technique :</b> table {@code back_child_project_images}.
 * <p><b>Métier / flow :</b> créer après l'accord, lire avec le Projet.
 */
public interface ProjetImagePort {

	int count(long projectId);

	void save(long projectId, byte[] webp);

	List<byte[]> list(long projectId);
}
