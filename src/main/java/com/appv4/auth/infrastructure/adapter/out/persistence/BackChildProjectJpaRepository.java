package com.appv4.auth.infrastructure.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BackChildProjectJpaRepository extends JpaRepository<BackChildProjectEntity, Long> {

	boolean existsByChildId(long childId);

	boolean existsByChildIdAndState(long childId, String state);
}
