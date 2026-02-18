package com.stockhts.backend.repository;

import com.stockhts.backend.entity.RiskPolicyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiskPolicyRepository extends JpaRepository<RiskPolicyEntity, Long> {
}
