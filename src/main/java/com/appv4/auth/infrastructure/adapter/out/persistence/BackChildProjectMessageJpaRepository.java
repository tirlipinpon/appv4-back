package com.appv4.auth.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BackChildProjectMessageJpaRepository extends JpaRepository<BackChildProjectMessageEntity, Long> {

	List<BackChildProjectMessageEntity> findByProjectIdOrderByIdAsc(long projectId);
}
