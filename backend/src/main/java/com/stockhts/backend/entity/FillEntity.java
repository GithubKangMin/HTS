package com.stockhts.backend.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "fills", indexes = {
    @Index(name = "idx_fills_fill_time", columnList = "fill_time")
})
public class FillEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private String orderId;

    @Column(nullable = false)
    private String symbol;

    @Column(name = "fill_qty", nullable = false)
    private Long fillQty;

    @Column(name = "fill_price", precision = 20, scale = 4, nullable = false)
    private BigDecimal fillPrice;

    @Column(name = "fill_time", nullable = false)
    private Instant fillTime;

    public Long getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getSymbol() {
        return symbol;
    }

    public void setSymbol(String symbol) {
        this.symbol = symbol;
    }

    public Long getFillQty() {
        return fillQty;
    }

    public void setFillQty(Long fillQty) {
        this.fillQty = fillQty;
    }

    public BigDecimal getFillPrice() {
        return fillPrice;
    }

    public void setFillPrice(BigDecimal fillPrice) {
        this.fillPrice = fillPrice;
    }

    public Instant getFillTime() {
        return fillTime;
    }

    public void setFillTime(Instant fillTime) {
        this.fillTime = fillTime;
    }
}
