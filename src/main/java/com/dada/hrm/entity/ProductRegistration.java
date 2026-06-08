package com.dada.hrm.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

// This table stores product details received from the sales team.
// Employees use this information to identify customers who need maintenance follow-up.
@Entity
@Table(name = "product_registrations")
public class ProductRegistration {
    // ProductRegistration rows are not service tickets yet.
    // They are source data used by employees to create maintenance tickets.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String customerName;

    @Column(nullable = false, length = 30)
    private String customerPhone;

    @Column(length = 120)
    private String customerEmail;

    @Column(nullable = false, length = 120)
    private String productName;

    @Column(length = 80)
    private String productSerialNumber;

    private LocalDate purchaseDate;

    private LocalDate warrantyValidUntil;

    // Employee uses this date to decide when maintenance follow-up should happen.
    private LocalDate maintenanceDueDate;

    @Column(length = 120)
    private String salesTeamReference;

    @Column(nullable = false)
    private boolean maintenanceTicketRaised;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        // Automatically set created/updated timestamps for new CSV rows.
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        // Automatically update timestamp when this row changes.
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getProductSerialNumber() {
        return productSerialNumber;
    }

    public void setProductSerialNumber(String productSerialNumber) {
        this.productSerialNumber = productSerialNumber;
    }

    public LocalDate getPurchaseDate() {
        return purchaseDate;
    }

    public void setPurchaseDate(LocalDate purchaseDate) {
        this.purchaseDate = purchaseDate;
    }

    public LocalDate getWarrantyValidUntil() {
        return warrantyValidUntil;
    }

    public void setWarrantyValidUntil(LocalDate warrantyValidUntil) {
        this.warrantyValidUntil = warrantyValidUntil;
    }

    public LocalDate getMaintenanceDueDate() {
        return maintenanceDueDate;
    }

    public void setMaintenanceDueDate(LocalDate maintenanceDueDate) {
        this.maintenanceDueDate = maintenanceDueDate;
    }

    public String getSalesTeamReference() {
        return salesTeamReference;
    }

    public void setSalesTeamReference(String salesTeamReference) {
        this.salesTeamReference = salesTeamReference;
    }

    public boolean isMaintenanceTicketRaised() {
        return maintenanceTicketRaised;
    }

    public void setMaintenanceTicketRaised(boolean maintenanceTicketRaised) {
        this.maintenanceTicketRaised = maintenanceTicketRaised;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
