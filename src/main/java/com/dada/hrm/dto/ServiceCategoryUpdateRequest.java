package com.dada.hrm.dto;

import java.time.LocalDate;

// JSON body sent from Reports when admin/employee changes service category.
public record ServiceCategoryUpdateRequest(
        String serviceCategory,
        Long assignedTechnicianId,
        LocalDate expectedVisitDate,
        String warrantyClaimNumber,
        String remarks) {
}
