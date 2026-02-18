package com.stockhts.backend.repository;

import com.stockhts.backend.entity.PositionSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PositionSnapshotRepository extends JpaRepository<PositionSnapshotEntity, Long> {

    List<PositionSnapshotEntity> findTop200ByOrderByCreatedAtDesc();

    List<PositionSnapshotEntity> findByCreatedAtEqualsOrderBySymbolAsc(java.time.Instant createdAt);
}
