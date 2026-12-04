package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.appv4.auth.application.port.out.ChildAnalyseCachePort;

/**
 * Persiste le cache d'Analyse (BACK-39).
 *
 * <p><b>Business :</b> garder le dernier résumé IA par fenêtre.
 * <p><b>Technique :</b> JPA sur {@code back_child_analyses}. Absent du profil {@code test}.
 * <p><b>Métier / flow :</b> adapter out du port {@link ChildAnalyseCachePort}.
 */
@Component
@Profile("!test")
public class ChildAnalyseCachePersistenceAdapter implements ChildAnalyseCachePort {

	private final BackChildAnalyseJpaRepository repository;

	public ChildAnalyseCachePersistenceAdapter(BackChildAnalyseJpaRepository repository) {
		this.repository = repository;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<StoredAnalyse> find(long childId, String windowCode) {
		return repository.findById(new BackChildAnalyseEntity.Key(childId, windowCode)).map(this::toStored);
	}

	@Override
	@Transactional
	public void save(StoredAnalyse row) {
		BackChildAnalyseEntity.Key key = new BackChildAnalyseEntity.Key(row.childId(), row.windowCode());
		BackChildAnalyseEntity entity = repository.findById(key)
				.orElseGet(() -> new BackChildAnalyseEntity(
						row.childId(), row.windowCode(), row.payloadJson(), row.watermarkInstant()));
		entity.apply(row.payloadJson(), row.watermarkInstant());
		repository.save(entity);
	}

	private StoredAnalyse toStored(BackChildAnalyseEntity entity) {
		return new StoredAnalyse(
				entity.getChildId(),
				entity.getWindowCode(),
				entity.getPayloadJson(),
				entity.getWatermarkInstant());
	}
}
