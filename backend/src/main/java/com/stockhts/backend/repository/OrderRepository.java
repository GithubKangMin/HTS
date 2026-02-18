package com.stockhts.backend.repository;

import com.stockhts.backend.entity.OrderEntity;
import com.stockhts.backend.entity.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    Optional<OrderEntity> findByOrderId(String orderId);

    Optional<OrderEntity> findByClientOrderId(String clientOrderId);

    List<OrderEntity> findTop100ByStatusInOrderByOrderTimeDesc(List<OrderStatus> statuses);

    List<OrderEntity> findTop200ByOrderByOrderTimeDesc();
}
