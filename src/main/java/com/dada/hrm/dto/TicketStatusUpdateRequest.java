package com.dada.hrm.dto;

// JSON body sent from the Close Ticket screen status dropdown.
public record TicketStatusUpdateRequest(
        String status,
        String remarks,
        String closureOtp) {
}
