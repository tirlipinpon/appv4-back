package com.appv4.ai.infrastructure.adapter.out.persistence;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BackAiConnectionJpaRepository extends JpaRepository<BackAiConnectionEntity, Long> {

	Optional<BackAiConnectionEntity> findFirstByProviderAndModelOrderByIdDesc(String provider, String model);

	Optional<BackAiConnectionEntity> findByModel(String model);
}
