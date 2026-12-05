package com.appv4.ai.infrastructure.adapter.out.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BackAiTaskRouteJpaRepository extends JpaRepository<BackAiTaskRouteEntity, String> {

	List<BackAiTaskRouteEntity> findAllByOrderByLabelAscCodeAsc();
}
