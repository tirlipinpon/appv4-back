package com.appv4.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.appv4.auth.application.exception.AuthDomainException;
import com.appv4.auth.application.port.out.ActiveRolePort;
import com.appv4.auth.application.port.out.AdminParentSuggestionPort;
import com.appv4.auth.application.port.out.AdminParentSuggestionPort.ParentRow;

@ExtendWith(MockitoExtension.class)
class SuggestAdminParentsServiceTest {

	@Mock
	private ActiveRolePort activeRolePort;
	@Mock
	private AdminParentSuggestionPort parents;

	private SuggestAdminParentsService service;

	@BeforeEach
	void setUp() {
		service = new SuggestAdminParentsService(activeRolePort, parents);
	}

	@Test
	void foldsAccentsAndKeepsOnlyParentsMatchingDisplayName() {
		when(activeRolePort.hasAdminRole(1L)).thenReturn(true);
		when(parents.orderedParents()).thenReturn(java.util.stream.Stream.of(
				new ParentRow(10L, "Alice Müller", "alice@example.test"),
				new ParentRow(12L, "Différent", "muller@example.test")));

		var result = service.suggest(1L, "  ÜLL  ");

		assertThat(result).extracting(r -> r.parentUserId()).containsExactly(10L);
		assertThat(result.get(0).displayName()).isEqualTo("Alice Müller");
		assertThat(result.get(0).email()).isEqualTo("alice@example.test");
	}

	@Test
	void blankQueryDoesNotScanParents() {
		when(activeRolePort.hasAdminRole(1L)).thenReturn(true);

		assertThat(service.suggest(1L, "   ")).isEmpty();
		assertThat(service.suggest(1L, "\u00a0\u2003")).isEmpty();
		assertThat(service.suggest(1L, null)).isEmpty();
		verifyNoInteractions(parents);
	}

	@Test
	void capsResultsAtTwenty() {
		when(activeRolePort.hasAdminRole(1L)).thenReturn(true);
		List<ParentRow> rows = new ArrayList<>();
		for (int i = 0; i < 25; i++) {
			rows.add(new ParentRow(i, "Parent " + i, "p" + i + "@example.test"));
		}
		when(parents.orderedParents()).thenReturn(rows.stream());

		assertThat(service.suggest(1L, "parent")).hasSize(SuggestAdminParentsService.MAXIMUM_RESULTS);
	}

	@Test
	void refusesNonAdmin() {
		when(activeRolePort.hasAdminRole(2L)).thenReturn(false);

		assertThatThrownBy(() -> service.suggest(2L, "a"))
				.isInstanceOf(AuthDomainException.class)
				.hasMessage(SuggestAdminParentsService.FORBIDDEN);
		verifyNoInteractions(parents);
	}
}
