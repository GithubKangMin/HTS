package com.stockhts.backend.entity;

import com.stockhts.backend.entity.enums.OrderStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "order_events", indexes = {
    @Index(name = "idx_order_events_order_time", columnList = "event_time"),
    @Index(name = "idx_order_events_order_id", columnList = "order_id")
})
public class OrderEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(name = "filled_qty", nullable = false)
    private Long filledQty;

    @Column(name = "remain_qty", nullable = false)
    private Long remainQty;

    @Column(name = "avg_price", precision = 20, scale = 4)
    private BigDecimal avgPrice;

    @Column(name = "reason")
    private String reason;

    @Column(name = "event_time", nullable = false)
    private Instant eventTime;

    public Long getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public Long getFilledQty() {
        return filledQty;
    }

    public void setFilledQty(Long filledQty) {
        this.filledQty = filledQty;
    }

    public Long getRemainQty() {
        return remainQty;
    }

    public void setRemainQty(Long remainQty) {
        this.remainQty = remainQty;
    }

    public BigDecimal getAvgPrice() {
        return avgPrice;
    }

    public void setAvgPrice(BigDecimal avgPrice) {
        this.avgPrice = avgPrice;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getEventTime() {
        return eventTime;
    }

    public void setEventTime(Instant eventTime) {
        this.eventTime = eventTime;
    }
}
