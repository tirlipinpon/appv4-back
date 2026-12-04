package com.appv4.auth.application.port.out;

import java.util.stream.Stream;

/**
 * Parents candidats pour l'autocomplétion admin (BACK-63).
 *
 * <p><b>Business :</b> seuls les comptes qui ont l'espace parent sont proposés.
 * <p><b>Technique :</b> parcourt les parents par nom affiché puis identifiant croissants ;
 * l'appelant ferme le flux dès qu'il a assez de correspondances.
 * <p><b>Métier / flow :</b> port out de {@code SuggestAdminParentsService}.
 */
public interface AdminParentSuggestionPort {

	record ParentRow(long parentUserId, String displayName, String email) {
	}

	Stream<ParentRow> orderedParents();
}
