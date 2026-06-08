package com.dada.hrm.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.dada.hrm.dto.CloseTicketRequest;
import com.dada.hrm.dto.ReopenTicketRequest;
import com.dada.hrm.dto.ServiceCategoryUpdateRequest;
import com.dada.hrm.dto.ServiceTicketRequest;
import com.dada.hrm.dto.TicketDashboardStats;
import com.dada.hrm.dto.TicketFollowUpRequest;
import com.dada.hrm.dto.TicketStatusUpdateRequest;
import com.dada.hrm.entity.AppUser;
import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.ServiceTicketHistory;
import com.dada.hrm.entity.TicketFollowUp;
import com.dada.hrm.entity.TicketStatus;
import com.dada.hrm.entity.UserRole;
import com.dada.hrm.repository.AppUserRepository;
import com.dada.hrm.repository.ServiceTicketRepository;
import com.dada.hrm.service.ServiceTicketService;
import com.dada.hrm.service.SessionAccessService;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/tickets")
public class ServiceTicketController {
    // Controller receives HTTP requests from the browser.
    // ServiceTicketService contains the real business rules.
    private final ServiceTicketService ticketService;
    private final ServiceTicketRepository ticketRepository;
    private final AppUserRepository userRepository;
    private final SessionAccessService sessionAccessService;

    public ServiceTicketController(ServiceTicketService ticketService, ServiceTicketRepository ticketRepository,
            AppUserRepository userRepository, SessionAccessService sessionAccessService) {
        this.ticketService = ticketService;
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.sessionAccessService = sessionAccessService;
    }

    @GetMapping
    public List<ServiceTicket> list(@RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) String search, HttpSession session) {
        // Same URL returns different data depending on role:
        // admin/employee see all tickets, technician sees assigned tickets only.
        sessionAccessService.requireAnyMenu(session, "CLOSE_TICKET", "TRACKING", "REPORTS");
        return ticketService.list(currentUser(session), status, search);
    }

    @GetMapping("/dashboard")
    public TicketDashboardStats dashboard(HttpSession session) {
        sessionAccessService.currentUserId(session);
        return ticketService.dashboard();
    }

    @GetMapping("/report")
    public Page<ServiceTicket> report(@RequestParam(required = false) String serviceCategory,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            HttpSession session) {
        sessionAccessService.requireMenu(session,
                serviceCategory == null || serviceCategory.isBlank() ? "REPORT_ALL_TICKETS" : "REPORT_CATEGORY");
        // Report screen always shows 15 tickets per page.
        // Page number starts from 0 internally, while the UI shows page 1, 2, 3...
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), 15, Sort.by(Sort.Direction.DESC, "createdAt"));
        return ticketService.ticketReport(currentUser(session), serviceCategory, fromDate, toDate, pageRequest);
    }

    @PostMapping
    public ServiceTicket create(@RequestBody ServiceTicketRequest request, HttpSession session) {
        // Only admin and employee can raise customer service tickets.
        sessionAccessService.requireRoleAndMenu(session, "TICKETS", UserRole.ADMIN, UserRole.EMPLOYEE);
        return ticketService.create(request, currentUser(session));
    }

    @PutMapping("/{id}")
    public ServiceTicket update(@PathVariable Long id, @RequestBody ServiceTicketRequest request, HttpSession session) {
        sessionAccessService.requireRoleAndAnyMenu(session, new UserRole[] { UserRole.ADMIN, UserRole.EMPLOYEE },
                "TICKETS", "REPORTS", "REPORT_ALL_TICKETS", "REPORT_CATEGORY");
        return ticketService.update(id, request, currentUser(session));
    }

    @PostMapping("/{id}/start")
    public ServiceTicket start(@PathVariable Long id, HttpSession session) {
        // Technician starts work after visiting or contacting the customer.
        sessionAccessService.requireRoleAndMenu(session, "CLOSE_TICKET",
                UserRole.ADMIN, UserRole.EMPLOYEE, UserRole.TECHNICIAN);
        return ticketService.start(id, currentUser(session));
    }

    @PostMapping("/{id}/close")
    public ServiceTicket close(@PathVariable Long id, @RequestBody CloseTicketRequest request, HttpSession session) {
        // Close requires customer OTP. The OTP check happens inside ServiceTicketService.
        sessionAccessService.requireRoleAndMenu(session, "CLOSE_TICKET",
                UserRole.ADMIN, UserRole.EMPLOYEE, UserRole.TECHNICIAN);
        return ticketService.close(id, request, currentUser(session));
    }

    @PostMapping("/{id}/status")
    public ServiceTicket updateStatus(@PathVariable Long id, @RequestBody TicketStatusUpdateRequest request,
            HttpSession session) {
        sessionAccessService.requireRoleAndMenu(session, "CLOSE_TICKET",
                UserRole.ADMIN, UserRole.EMPLOYEE, UserRole.TECHNICIAN);
        return ticketService.updateStatus(id, request, currentUser(session));
    }

    @PostMapping("/{id}/category")
    public ServiceTicket updateServiceCategory(@PathVariable Long id,
            @RequestBody ServiceCategoryUpdateRequest request, HttpSession session) {
        sessionAccessService.requireRoleAndAnyMenu(session, new UserRole[] { UserRole.ADMIN, UserRole.EMPLOYEE },
                "REPORTS", "REPORT_ALL_TICKETS", "REPORT_CATEGORY", "CLOSE_TICKET");
        return ticketService.updateServiceCategory(id, request, currentUser(session));
    }

    @PostMapping("/{id}/reopen")
    public ServiceTicket reopen(@PathVariable Long id, @RequestBody ReopenTicketRequest request, HttpSession session) {
        // Employee/admin reopens a resolved ticket when the customer reports the same issue again.
        sessionAccessService.requireRoleAndAnyMenu(session, new UserRole[] { UserRole.ADMIN, UserRole.EMPLOYEE },
                "CLOSE_TICKET", "REPORTS", "REPORT_ALL_TICKETS", "REPORT_CATEGORY");
        return ticketService.reopen(id, request, currentUser(session));
    }

    @PostMapping("/{id}/follow-ups")
    public TicketFollowUp followUp(@PathVariable Long id, @RequestBody TicketFollowUpRequest request, HttpSession session) {
        // Employee/admin records missed visit follow-up and can reassign technician.
        sessionAccessService.requireRoleAndAnyMenu(session, new UserRole[] { UserRole.ADMIN, UserRole.EMPLOYEE },
                "CLOSE_TICKET", "REPORTS", "REPORT_ALL_TICKETS", "REPORT_CATEGORY");
        return ticketService.recordFollowUp(id, request, currentUser(session));
    }

    @GetMapping("/{id}/follow-ups")
    public List<TicketFollowUp> followUps(@PathVariable Long id, HttpSession session) {
        sessionAccessService.requireAnyMenu(session, "CLOSE_TICKET", "REPORTS", "REPORT_ALL_TICKETS", "REPORT_CATEGORY");
        return ticketService.followUps(id, currentUser(session));
    }

    @GetMapping("/{id}/history")
    public List<ServiceTicketHistory> history(@PathVariable Long id, HttpSession session) {
        AppUser user = currentUser(session);
        if (!hasMenuAccess(user, "EDIT_HISTORY")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Edit history access denied");
        }
        return ticketService.histories(id, user);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id, HttpSession session) {
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireAnyMenu(session, "REPORTS", "REPORT_ALL_TICKETS", "REPORT_CATEGORY");
        ticketRepository.deleteById(id);
    }

    private AppUser currentUser(HttpSession session) {
        // Convert the logged-in session id into the full AppUser database row.
        return userRepository.findById(sessionAccessService.currentUserId(session)).orElseThrow();
    }

    private boolean hasMenuAccess(AppUser user, String menu) {
        // The admin controls these comma-separated menu permissions in User Access.
        if (user.getMenuAccess() == null || user.getMenuAccess().isBlank()) {
            return false;
        }
        return ("," + user.getMenuAccess() + ",").contains("," + menu + ",");
    }
}
