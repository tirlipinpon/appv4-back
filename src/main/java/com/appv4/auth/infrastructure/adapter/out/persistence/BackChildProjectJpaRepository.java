package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BackChildProjectJpaRepository extends JpaRepository<BackChildProjectEntity, Long> {

	boolean existsByChildId(long childId);

	boolean existsByChildIdAndState(long childId, String state);

	Optional<BackChildProjectEntity> findByChildIdAndState(long childId, String state);

	List<BackChildProjectEntity> findByChildIdAndStateNotOrderByIdDesc(long childId, String state);
}
