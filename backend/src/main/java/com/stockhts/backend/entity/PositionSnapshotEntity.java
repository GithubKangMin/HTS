package com.stockhts.backend.entity;

import com.stockhts.backend.entity.enums.ExchangeType;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "positions_snapshots", indexes = {
    @Index(name = "idx_positions_created_at", columnList = "created_at")
})
public class PositionSnapshotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String symbol;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExchangeType exchange;

    @Column(nullable = false)
    private Long qty;

    @Column(name = "tradable_qty", nullable = false)
    private Long tradableQty;

    @Column(name = "avg_cost", nullable = false)
    private Double avgCost;

    @Column(name = "pnl", nullable = false)
    private Double pnl;

    @Column(name = "pnl_rate", nullable = false)
    private Double pnlRate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Long getId() {
        return id;
    }

    public String getSymbol() {
        return symbol;
    }

    public void setSymbol(String symbol) {
        this.symbol = symbol;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ExchangeType getExchange() {
        return exchange;
    }

    public void setExchange(ExchangeType exchange) {
        this.exchange = exchange;
    }

    public Long getQty() {
        return qty;
    }

    public void setQty(Long qty) {
        this.qty = qty;
    }

    public Long getTradableQty() {
        return tradableQty;
    }

    public void setTradableQty(Long tradableQty) {
        this.tradableQty = tradableQty;
    }

    public Double getAvgCost() {
        return avgCost;
    }

    public void setAvgCost(Double avgCost) {
        this.avgCost = avgCost;
    }

    public Double getPnl() {
        return pnl;
    }

    public void setPnl(Double pnl) {
        this.pnl = pnl;
    }

    public Double getPnlRate() {
        return pnlRate;
    }

    public void setPnlRate(Double pnlRate) {
        this.pnlRate = pnlRate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
