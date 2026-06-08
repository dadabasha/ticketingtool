package com.dada.hrm.dto;

// Summary numbers for the older daily activity dashboard.
public record DashboardStats(
        long totalActivitiesToday,
        long completedActivities,
        long pendingActivities,
        long failedBackupCount,
        long openTickets,
        long resolvedTickets) {
}
