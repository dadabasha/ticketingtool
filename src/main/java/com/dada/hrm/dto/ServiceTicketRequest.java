package com.dada.hrm.dto;

import java.time.LocalDate;

// JSON body for creating or updating a service ticket.
// Field names here match the JSON created in static/js/app.js.
public record ServiceTicketRequest(
        String customerName,
        String customerPhone,
        String customerEmail,
        String customerAddress,
        String productName,
        String productSerialNumber,
        String serviceCategory,
        String warrantyCompanyName,
        String warrantyCompanyEmail,
        String warrantyClaimNumber,
        LocalDate warrantyValidUntil,
        String maintenancePlanName,
        LocalDate maintenanceDueDate,
        String issueType,
        String complaintDetails,
        String priority,
        Long assignedTechnicianId,
        LocalDate expectedVisitDate,
        String editRemarks) {
}
