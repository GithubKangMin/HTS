package com.stockhts.backend.repository;

import com.stockhts.backend.entity.ConditionSubscriptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConditionSubscriptionRepository extends JpaRepository<ConditionSubscriptionEntity, Long> {

    Optional<ConditionSubscriptionEntity> findByConditionSeq(String conditionSeq);

    List<ConditionSubscriptionEntity> findByActiveTrue();
}
