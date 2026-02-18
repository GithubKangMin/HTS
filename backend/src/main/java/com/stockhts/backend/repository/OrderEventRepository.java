package com.stockhts.backend.repository;

import com.stockhts.backend.entity.OrderEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderEventRepository extends JpaRepository<OrderEventEntity, Long> {

    List<OrderEventEntity> findTop500ByOrderByEventTimeDesc();
}
