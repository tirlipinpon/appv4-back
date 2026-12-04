package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.stream.Stream;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.appv4.auth.application.port.out.AdminParentSuggestionPort;
import com.appv4.auth.application.service.ActiveRoles;

/**
 * Parents en base pour l'autocomplétion admin (BACK-63).
 *
 * <p><b>Business :</b> uniquement les comptes qui ont le rôle parent.
 * <p><b>Technique :</b> lit la jointure comptes/rôles par lots dans la transaction de lecture.
 * La recherche peut s'arrêter sans charger tout l'annuaire dans la JVM.
 * Absent du profil {@code test} : les tests web mockent le port.
 * <p><b>Métier / flow :</b> adapter out de {@link AdminParentSuggestionPort}.
 */
@Component
@Profile("!test")
public class AdminParentSuggestionPersistenceAdapter implements AdminParentSuggestionPort {

	private final JdbcTemplate jdbc;

	public AdminParentSuggestionPersistenceAdapter(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Stream<ParentRow> orderedParents() {
		return jdbc.queryForStream(connection -> {
			var statement = connection.prepareStatement("""
					SELECT u.id, u.display_name, u.email
					FROM back_users u
					INNER JOIN back_user_roles r ON r.user_id = u.id AND r.role = ?
					ORDER BY u.display_name, u.id
					""");
			statement.setString(1, ActiveRoles.PARENT);
			statement.setFetchSize(100);
			return statement;
		}, (rs, rowNum) -> new ParentRow(rs.getLong("id"), rs.getString("display_name"), rs.getString("email")));
	}
}
