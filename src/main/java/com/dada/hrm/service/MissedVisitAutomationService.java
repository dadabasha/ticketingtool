package com.dada.hrm.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.TicketFollowUp;
import com.dada.hrm.entity.TicketStatus;
import com.dada.hrm.repository.ServiceTicketRepository;
import com.dada.hrm.repository.TicketFollowUpRepository;

@Service
public class MissedVisitAutomationService {
    // This service is the automatic follow-up worker.
    // It checks tickets whose expected visit date is already passed but the ticket is not resolved.
    private final ServiceTicketRepository serviceTicketRepository;
    private final TicketFollowUpRepository ticketFollowUpRepository;
    private final NotificationService notificationService;

    public MissedVisitAutomationService(ServiceTicketRepository serviceTicketRepository,
            TicketFollowUpRepository ticketFollowUpRepository,
            NotificationService notificationService) {
        this.serviceTicketRepository = serviceTicketRepository;
        this.ticketFollowUpRepository = ticketFollowUpRepository;
        this.notificationService = notificationService;
    }

    @Scheduled(cron = "0 0 10 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void runAtWorkingDayStart() {
        // Employees and technicians work from 10 AM to 7 PM.
        // So missed-visit follow-up is created next day at 10 AM, not at night.
        createAutomaticFollowUpsForMissedVisits();
    }

    public void createAutomaticFollowUpsForMissedVisits() {
        LocalDate today = LocalDate.now();
        List<ServiceTicket> tickets = serviceTicketRepository.findTicketsNeedingAutoFollowUp(
                List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED), today);
        for (ServiceTicket ticket : tickets) {
            TicketFollowUp followUp = new TicketFollowUp();
            followUp.setServiceTicket(ticket);
            followUp.setFollowUpNumber(ticket.getFollowUpCount() + 1);
            followUp.setPreviousTechnician(ticket.getAssignedTechnician());
            followUp.setFollowUpBy(ticket.getRaisedBy());
            followUp.setReason("Automatic missed visit follow-up");
            followUp.setNotes("System created this follow-up because the expected visit date "
                    + ticket.getExpectedVisitDate() + " is over and the ticket is still not resolved.");
            followUp.setTechnicianVisited(false);
            followUp.setResolvedAfterFollowUp(false);
            ticketFollowUpRepository.save(followUp);

            ticket.setFollowUpCount(ticket.getFollowUpCount() + 1);
            ticket.setLastFollowUpAt(LocalDateTime.now());
            ticket.setLastAutoFollowUpDate(today);
            serviceTicketRepository.save(ticket);

            notificationService.notifyMissedVisitFollowUp(ticket, followUp);
        }
    }
}
