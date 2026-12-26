package com.unitech.masterdata.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "component_sequences")
public class ComponentSequence {

    @Id
    @Column(name = "component_number", length = 100)
    private String componentNumber;

    @Column(name = "next_seq", nullable = false)
    private Long nextSeq = 1L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ComponentSequence() {}

    public ComponentSequence(String componentNumber, Long nextSeq) {
        this.componentNumber = componentNumber;
        this.nextSeq = nextSeq;
    }

    @PrePersist
    @PreUpdate
    protected void onTouch() {
        updatedAt = Instant.now();
    }

    public String getComponentNumber() { return componentNumber; }
    public void setComponentNumber(String componentNumber) { this.componentNumber = componentNumber; }
    public Long getNextSeq() { return nextSeq; }
    public void setNextSeq(Long nextSeq) { this.nextSeq = nextSeq; }
    public Instant getUpdatedAt() { return updatedAt; }
}
