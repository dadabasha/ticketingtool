package com.dada.hrm.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.dada.hrm.entity.ActivityStatus;
import com.dada.hrm.entity.BackupStatus;
import com.dada.hrm.entity.DailyActivity;

// Database access for the older daily_activities module.
public interface DailyActivityRepository extends JpaRepository<DailyActivity, Long>, JpaSpecificationExecutor<DailyActivity> {
    // Latest 50 activity records.
    List<DailyActivity> findTop50ByOrderByActivityDateDescIdDesc();

    // Count methods are used for dashboard number cards.
    long countByActivityDate(LocalDate date);

    long countByActivityDateAndStatus(LocalDate date, ActivityStatus status);

    long countByActivityDateAndBackupStatus(LocalDate date, BackupStatus backupStatus);

    // Custom JPQL query: add all pending tickets for a date.
    @Query("select coalesce(sum(a.pendingTickets), 0) from DailyActivity a where a.activityDate = ?1")
    long openTicketsForDate(LocalDate date);

    // Custom JPQL query: add all resolved tickets for a date.
    @Query("select coalesce(sum(a.ticketsResolved), 0) from DailyActivity a where a.activityDate = ?1")
    long resolvedTicketsForDate(LocalDate date);
}
