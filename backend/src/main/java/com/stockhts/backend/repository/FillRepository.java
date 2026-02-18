package com.stockhts.backend.repository;

import com.stockhts.backend.entity.FillEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FillRepository extends JpaRepository<FillEntity, Long> {

    List<FillEntity> findTop500ByOrderByFillTimeDesc();
}
