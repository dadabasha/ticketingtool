package com.dada.hrm.dto;

import java.time.LocalDate;

// JSON body sent when employee/admin reopens a resolved ticket.
public record ReopenTicketRequest(
        String reopenReason,
        Long assignedTechnicianId,
        LocalDate nextExpectedVisitDate) {
}
