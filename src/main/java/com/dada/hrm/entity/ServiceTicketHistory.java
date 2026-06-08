package com.dada.hrm.entity;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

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
@Table(name = "service_ticket_history")
public class ServiceTicketHistory {
    // One row is created every time admin/employee edits an existing ticket.
    // This keeps the old ticket data as proof, instead of replacing it silently.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    private ServiceTicket serviceTicket;

    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser modifiedBy;

    @Column(nullable = false, length = 1000)
    private String editRemarks;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String oldData;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String newData;

    @Column(nullable = false)
    private LocalDateTime modifiedAt;

    @PrePersist
    void onCreate() {
        modifiedAt = LocalDateTime.now();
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

    public AppUser getModifiedBy() {
        return modifiedBy;
    }

    public void setModifiedBy(AppUser modifiedBy) {
        this.modifiedBy = modifiedBy;
    }

    public String getEditRemarks() {
        return editRemarks;
    }

    public void setEditRemarks(String editRemarks) {
        this.editRemarks = editRemarks;
    }

    public String getOldData() {
        return oldData;
    }

    public void setOldData(String oldData) {
        this.oldData = oldData;
    }

    public String getNewData() {
        return newData;
    }

    public void setNewData(String newData) {
        this.newData = newData;
    }

    public LocalDateTime getModifiedAt() {
        return modifiedAt;
    }
}
