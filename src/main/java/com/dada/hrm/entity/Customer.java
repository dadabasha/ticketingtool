package com.dada.hrm.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

// Customer master table.
// Whenever an employee raises a service ticket, customer details are saved here also.
@Entity
@Table(name = "customers")
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String customerName;

    @Column(nullable = false, unique = true, length = 30)
    private String customerPhone;

    @Column(length = 120)
    private String customerEmail;

    @Column(length = 30)
    private String alternatePhone;

    @Column(length = 240)
    private String addressLine;

    @Column(length = 80)
    private String city;

    @Column(length = 20)
    private String pincode;

    @Column(length = 40)
    private String customerType;

    @Column(length = 60)
    private String customerSource;

    @Column(length = 40)
    private String customerStatus;

    @Column(length = 120)
    private String latestProductName;

    @Column(length = 80)
    private String latestProductSerialNumber;

    @Column(nullable = false)
    private int totalTickets;

    @Column(length = 1200)
    private String notes;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (customerType == null || customerType.isBlank()) {
            customerType = "Retail";
        }
        if (customerSource == null || customerSource.isBlank()) {
            customerSource = "Service Call";
        }
        if (customerStatus == null || customerStatus.isBlank()) {
            customerStatus = "Active";
        }
    }

    @PreUpdate
    void onUpdate() {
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

    public String getAlternatePhone() {
        return alternatePhone;
    }

    public void setAlternatePhone(String alternatePhone) {
        this.alternatePhone = alternatePhone;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public void setAddressLine(String addressLine) {
        this.addressLine = addressLine;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getPincode() {
        return pincode;
    }

    public void setPincode(String pincode) {
        this.pincode = pincode;
    }

    public String getCustomerType() {
        return customerType;
    }

    public void setCustomerType(String customerType) {
        this.customerType = customerType;
    }

    public String getCustomerSource() {
        return customerSource;
    }

    public void setCustomerSource(String customerSource) {
        this.customerSource = customerSource;
    }

    public String getCustomerStatus() {
        return customerStatus;
    }

    public void setCustomerStatus(String customerStatus) {
        this.customerStatus = customerStatus;
    }

    public String getLatestProductName() {
        return latestProductName;
    }

    public void setLatestProductName(String latestProductName) {
        this.latestProductName = latestProductName;
    }

    public String getLatestProductSerialNumber() {
        return latestProductSerialNumber;
    }

    public void setLatestProductSerialNumber(String latestProductSerialNumber) {
        this.latestProductSerialNumber = latestProductSerialNumber;
    }

    public int getTotalTickets() {
        return totalTickets;
    }

    public void setTotalTickets(int totalTickets) {
        this.totalTickets = totalTickets;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
