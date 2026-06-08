package com.dada.hrm.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.TicketFollowUp;

public interface TicketFollowUpRepository extends JpaRepository<TicketFollowUp, Long> {
    List<TicketFollowUp> findByServiceTicketOrderByFollowUpNumberAsc(ServiceTicket serviceTicket);
}
