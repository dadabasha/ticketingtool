package com.dada.hrm.dto;

import java.time.LocalDate;

// JSON body sent when employee/admin records a ticket follow-up.
public record TicketFollowUpRequest(
        String reason,
        String notes,
        String visitIssueObserved,
        String technicianUpdate,
        String actionTaken,
        Boolean technicianVisited,
        Boolean resolvedAfterFollowUp,
        Long newTechnicianId,
        LocalDate nextExpectedVisitDate) {
}
