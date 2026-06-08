package com.dada.hrm.entity;

// User role controls permission in the application.
public enum UserRole {
    // Full access: create users, view all tickets, delete tickets.
    ADMIN,
    // Service desk employee: raise tickets, assign technicians, upload sales product data.
    EMPLOYEE,
    // Field/service technician: view assigned tickets and close with customer OTP.
    TECHNICIAN
}
