package com.stockhts.backend.repository;

import com.stockhts.backend.entity.LayoutProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LayoutProfileRepository extends JpaRepository<LayoutProfileEntity, Long> {

    Optional<LayoutProfileEntity> findByProfileName(String profileName);
}
