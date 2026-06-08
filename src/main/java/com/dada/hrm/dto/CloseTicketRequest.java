package com.dada.hrm.dto;

// DTO means "Data Transfer Object".
// This record represents the JSON body sent when technician closes a ticket.
public record CloseTicketRequest(String technicianNotes, String closureSummary, String closureOtp) {
}
