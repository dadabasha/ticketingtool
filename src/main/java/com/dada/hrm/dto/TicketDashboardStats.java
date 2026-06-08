package com.dada.hrm.dto;

// Summary numbers for the electronics service ticket dashboard.
public record TicketDashboardStats(
                long newTickets,
                long assignedTickets,
                long inProgressTickets,
                long closedTickets,
                long createdToday,
                long activeTickets) {
}
