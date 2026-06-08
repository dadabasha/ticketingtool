package com.dada.hrm.dto;

// JSON body for creating or editing a customer in the CMS module.
public record CustomerRequest(
        String customerName,
        String customerPhone,
        String customerEmail,
        String alternatePhone,
        String addressLine,
        String city,
        String pincode,
        String customerType,
        String customerSource,
        String customerStatus,
        String latestProductName,
        String latestProductSerialNumber,
        String notes) {
}
