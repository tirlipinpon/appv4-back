package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BackChildProjectImageJpaRepository extends JpaRepository<BackChildProjectImageEntity, Long> {

	int countByProjectId(long projectId);

	List<BackChildProjectImageEntity> findByProjectIdOrderByIdAsc(long projectId);
}
