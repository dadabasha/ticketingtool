package com.dada.hrm.entity;

// Ticket lifecycle used by the service desk:
// NEW -> ASSIGNED -> IN_PROGRESS -> VISIT_LOGGED -> RESOLVED
// RESOLVED can be reopened when the same issue returns after service completion.
public enum TicketStatus {
    NEW,
    PENDING,
    ASSIGNED,
    IN_PROGRESS,
    WORKAROUND,
    VISIT_LOGGED,
    RESOLVED,
    REOPENED,
    // Legacy value kept only so older database rows can still load safely.
    CLOSED
}
