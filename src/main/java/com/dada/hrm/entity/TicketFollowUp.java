package com.dada.hrm.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "ticket_follow_ups")
public class TicketFollowUp {
    // One row means one follow-up call/action by employee/admin.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    private ServiceTicket serviceTicket;

    // 1 means first follow-up, 2 means second follow-up, etc.
    @Column(nullable = false)
    private int followUpNumber;

    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser previousTechnician;

    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser newTechnician;

    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser followUpBy;

    @Column(nullable = false, length = 80)
    private String reason;

    @Column(length = 1600)
    private String notes;

    // What the technician observed during this visit.
    // Example: "Compressor trips after 5 minutes" or "Board voltage fluctuating".
    @Column(length = 1600)
    private String visitIssueObserved;

    // Message given by technician to employee/admin after visit.
    @Column(length = 1600)
    private String technicianUpdate;

    // Work done or next action planned during this visit.
    @Column(length = 1600)
    private String actionTaken;

    // Employee marks whether technician actually visited customer.
    @Column(nullable = false)
    private boolean technicianVisited;

    // Employee records whether ticket was resolved after the follow-up.
    // Actual ticket closure still needs customer OTP in the normal close flow.
    @Column(nullable = false)
    private boolean resolvedAfterFollowUp;

    private LocalDate nextExpectedVisitDate;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public ServiceTicket getServiceTicket() {
        return serviceTicket;
    }

    public void setServiceTicket(ServiceTicket serviceTicket) {
        this.serviceTicket = serviceTicket;
    }

    public int getFollowUpNumber() {
        return followUpNumber;
    }

    public void setFollowUpNumber(int followUpNumber) {
        this.followUpNumber = followUpNumber;
    }

    public AppUser getPreviousTechnician() {
        return previousTechnician;
    }

    public void setPreviousTechnician(AppUser previousTechnician) {
        this.previousTechnician = previousTechnician;
    }

    public AppUser getNewTechnician() {
        return newTechnician;
    }

    public void setNewTechnician(AppUser newTechnician) {
        this.newTechnician = newTechnician;
    }

    public AppUser getFollowUpBy() {
        return followUpBy;
    }

    public void setFollowUpBy(AppUser followUpBy) {
        this.followUpBy = followUpBy;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getVisitIssueObserved() {
        return visitIssueObserved;
    }

    public void setVisitIssueObserved(String visitIssueObserved) {
        this.visitIssueObserved = visitIssueObserved;
    }

    public String getTechnicianUpdate() {
        return technicianUpdate;
    }

    public void setTechnicianUpdate(String technicianUpdate) {
        this.technicianUpdate = technicianUpdate;
    }

    public String getActionTaken() {
        return actionTaken;
    }

    public void setActionTaken(String actionTaken) {
        this.actionTaken = actionTaken;
    }

    public boolean isTechnicianVisited() {
        return technicianVisited;
    }

    public void setTechnicianVisited(boolean technicianVisited) {
        this.technicianVisited = technicianVisited;
    }

    public boolean isResolvedAfterFollowUp() {
        return resolvedAfterFollowUp;
    }

    public void setResolvedAfterFollowUp(boolean resolvedAfterFollowUp) {
        this.resolvedAfterFollowUp = resolvedAfterFollowUp;
    }

    public LocalDate getNextExpectedVisitDate() {
        return nextExpectedVisitDate;
    }

    public void setNextExpectedVisitDate(LocalDate nextExpectedVisitDate) {
        this.nextExpectedVisitDate = nextExpectedVisitDate;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
