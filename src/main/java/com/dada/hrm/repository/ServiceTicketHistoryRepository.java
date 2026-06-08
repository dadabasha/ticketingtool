package com.dada.hrm.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.ServiceTicketHistory;

public interface ServiceTicketHistoryRepository extends JpaRepository<ServiceTicketHistory, Long> {
    // Used when employee/admin searches a ticket and wants to see all edit history.
    List<ServiceTicketHistory> findByServiceTicketOrderByModifiedAtDesc(ServiceTicket serviceTicket);
}
