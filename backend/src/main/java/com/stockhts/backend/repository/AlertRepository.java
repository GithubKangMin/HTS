package com.stockhts.backend.repository;

import com.stockhts.backend.entity.AlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertRepository extends JpaRepository<AlertEntity, Long> {

    List<AlertEntity> findTop500ByOrderByCreatedAtDesc();
}
