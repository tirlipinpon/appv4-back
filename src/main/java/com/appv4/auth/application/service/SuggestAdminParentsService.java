package com.appv4.auth.application.service;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.transaction.annotation.Transactional;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.exception.AuthErrorCode;
import com.appv4.auth.application.port.in.SuggestAdminParentsUseCase;
import com.appv4.auth.application.port.out.ActiveRolePort;
import com.appv4.auth.application.port.out.AdminParentSuggestionPort;

/**
 * Autocomplétion parent pour l'admin plateforme (BACK-63).
 *
 * <p><b>Business :</b> retrouver un parent par son nom affiché, sans matcher l'email ni un enfant.
 * <p><b>Technique :</b> plie casse et accents comme les centres d'intérêt ; au plus 20 lignes.
 * <p><b>Métier / flow :</b> controller admin → ce service → {@link AdminParentSuggestionPort}.
 */
public class SuggestAdminParentsService implements SuggestAdminParentsUseCase {

	static final String FORBIDDEN = "Réservé à l'admin.";
	public static final int MAXIMUM_RESULTS = 20;
	private static final Pattern OUTER_SPACES = Pattern.compile("(?U)^\\s+|(?<!\\s)\\s+\\z");

	private final ActiveRolePort activeRolePort;
	private final AdminParentSuggestionPort parents;

	public SuggestAdminParentsService(ActiveRolePort activeRolePort, AdminParentSuggestionPort parents) {
		this.activeRolePort = activeRolePort;
		this.parents = parents;
	}

	@Override
	@Transactional(readOnly = true)
	public List<ParentSuggestion> suggest(long callerId, String query) {
		requireAdmin(callerId);
		String needle = ChildInterestList.form(query == null ? "" : OUTER_SPACES.matcher(query).replaceAll(""));
		if (needle.isEmpty()) {
			return List.of();
		}
		try (var rows = parents.orderedParents()) {
			return rows.filter(row -> ChildInterestList.form(row.displayName()).contains(needle))
					.limit(MAXIMUM_RESULTS)
					.map(row -> new ParentSuggestion(row.parentUserId(), row.displayName(), row.email()))
					.toList();
		}
	}

	private void requireAdmin(long callerId) {
		if (!activeRolePort.hasAdminRole(callerId)) {
			throw new AuthDomainException(AuthErrorCode.FORBIDDEN, FORBIDDEN);
		}
	}

}
