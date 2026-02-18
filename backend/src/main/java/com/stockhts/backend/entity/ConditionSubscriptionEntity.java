package com.stockhts.backend.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "condition_subscriptions", indexes = {
    @Index(name = "idx_condition_seq", columnList = "condition_seq", unique = true)
})
public class ConditionSubscriptionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "condition_seq", nullable = false, unique = true)
    private String conditionSeq;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public String getConditionSeq() {
        return conditionSeq;
    }

    public void setConditionSeq(String conditionSeq) {
        this.conditionSeq = conditionSeq;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
