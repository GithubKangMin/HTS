package com.stockhts.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "risk_policies")
public class RiskPolicyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "max_order_amount", nullable = false)
    private Double maxOrderAmount;

    @Column(name = "max_daily_loss_pct", nullable = false)
    private Double maxDailyLossPct;

    @Column(name = "max_position_pct", nullable = false)
    private Double maxPositionPct;

    @Column(name = "require_confirm", nullable = false)
    private boolean requireConfirm;

    @Column(name = "kill_switch", nullable = false)
    private boolean killSwitch;

    public Long getId() {
        return id;
    }

    public Double getMaxOrderAmount() {
        return maxOrderAmount;
    }

    public void setMaxOrderAmount(Double maxOrderAmount) {
        this.maxOrderAmount = maxOrderAmount;
    }

    public Double getMaxDailyLossPct() {
        return maxDailyLossPct;
    }

    public void setMaxDailyLossPct(Double maxDailyLossPct) {
        this.maxDailyLossPct = maxDailyLossPct;
    }

    public Double getMaxPositionPct() {
        return maxPositionPct;
    }

    public void setMaxPositionPct(Double maxPositionPct) {
        this.maxPositionPct = maxPositionPct;
    }

    public boolean isRequireConfirm() {
        return requireConfirm;
    }

    public void setRequireConfirm(boolean requireConfirm) {
        this.requireConfirm = requireConfirm;
    }

    public boolean isKillSwitch() {
        return killSwitch;
    }

    public void setKillSwitch(boolean killSwitch) {
        this.killSwitch = killSwitch;
    }
}
