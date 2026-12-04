package com.appv4.auth.application.port.in;

import java.util.List;

/**
 * Suggestions de parents pour l'admin (BACK-63).
 *
 * <p><b>Business :</b> taper un morceau du nom affiché pour retrouver un parent.
 * <p><b>Technique :</b> liste bornée ; requête vide → liste vide.
 * <p><b>Métier / flow :</b> port in de {@code GET /api/int/admin/parents/suggestions}.
 */
public interface SuggestAdminParentsUseCase {

	record ParentSuggestion(long parentUserId, String displayName, String email) {
	}

	List<ParentSuggestion> suggest(long callerId, String query);
}
