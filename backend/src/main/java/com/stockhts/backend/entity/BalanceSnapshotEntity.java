package com.stockhts.backend.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "balance_snapshots", indexes = {
    @Index(name = "idx_balance_created_at", columnList = "created_at")
})
public class BalanceSnapshotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "total_asset", nullable = false)
    private Double totalAsset;

    @Column(name = "total_pnl", nullable = false)
    private Double totalPnl;

    @Column(name = "cash", nullable = false)
    private Double cash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Long getId() {
        return id;
    }

    public Double getTotalAsset() {
        return totalAsset;
    }

    public void setTotalAsset(Double totalAsset) {
        this.totalAsset = totalAsset;
    }

    public Double getTotalPnl() {
        return totalPnl;
    }

    public void setTotalPnl(Double totalPnl) {
        this.totalPnl = totalPnl;
    }

    public Double getCash() {
        return cash;
    }

    public void setCash(Double cash) {
        this.cash = cash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
