package com.stockhts.backend.repository;

import com.stockhts.backend.entity.BalanceSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BalanceSnapshotRepository extends JpaRepository<BalanceSnapshotEntity, Long> {

    Optional<BalanceSnapshotEntity> findTopByOrderByCreatedAtDesc();
}
