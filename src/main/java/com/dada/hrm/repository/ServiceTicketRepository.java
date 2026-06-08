package com.dada.hrm.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dada.hrm.entity.AppUser;
import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.TicketStatus;

// JpaRepository gives basic database methods: save, findById, findAll, deleteById.
// JpaSpecificationExecutor allows custom filter/search logic.
public interface ServiceTicketRepository extends JpaRepository<ServiceTicket, Long>, JpaSpecificationExecutor<ServiceTicket> {
    // Latest 80 tickets for admin/employee dashboard.
    List<ServiceTicket> findTop80ByOrderByCreatedAtDesc();

    // Technician dashboard: show only tickets assigned to that technician.
    List<ServiceTicket> findByAssignedTechnicianOrderByCreatedAtDesc(AppUser technician);

    // Dashboard count cards by ticket status.
    long countByStatus(TicketStatus status);

    long countByStatusIn(List<TicketStatus> statuses);

    // Count tickets created today.
    long countByCreatedAtBetween(LocalDateTime start, LocalDateTime end);

    // Used by service number generation to avoid reusing an existing ticket number.
    boolean existsByServiceNumber(String serviceNumber);

    // Duplicate protection:
    // Duplicate protection:
    // Duplicate means same product only. Customer name and mobile are not checked here.
    // Block only when an open ticket already exists today for the same product.
    @Query("""
            select count(t) from ServiceTicket t
            where lower(t.productName) = lower(:productName)
              and t.status not in :terminalStatuses
              and t.createdAt between :startOfDay and :endOfDay
              and (:excludeId is null or t.id <> :excludeId)
            """)
    long countOpenSameProductOnDay(@Param("productName") String productName,
            @Param("terminalStatuses") List<TicketStatus> terminalStatuses,
            @Param("startOfDay") LocalDateTime startOfDay,
            @Param("endOfDay") LocalDateTime endOfDay,
            @Param("excludeId") Long excludeId);

    // Find the highest serial already used in one financial year and service category.
    // ServiceTicketService adds 1 to this number when creating the next ticket.
    @Query("select coalesce(max(t.serviceSerial), 0) from ServiceTicket t where t.financialYear = :financialYear and t.serviceCategory = :serviceCategory")
    int findMaxServiceSerialForFinancialYearAndCategory(@Param("financialYear") int financialYear,
            @Param("serviceCategory") String serviceCategory);

    // Automation query: find open tickets where technician missed the expected visit date.
    // lastAutoFollowUpDate check avoids duplicate auto follow-ups on the same day.
    @Query("""
            select t from ServiceTicket t
            where t.status not in :terminalStatuses
              and t.expectedVisitDate < :today
              and t.assignedTechnician is not null
              and (t.lastAutoFollowUpDate is null or t.lastAutoFollowUpDate < :today)
            """)
    List<ServiceTicket> findTicketsNeedingAutoFollowUp(@Param("terminalStatuses") List<TicketStatus> terminalStatuses,
            @Param("today") LocalDate today);
}
