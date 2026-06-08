package com.dada.hrm.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.dada.hrm.dto.CloseTicketRequest;
import com.dada.hrm.dto.ReopenTicketRequest;
import com.dada.hrm.dto.ServiceCategoryUpdateRequest;
import com.dada.hrm.dto.ServiceTicketRequest;
import com.dada.hrm.dto.TicketStatusUpdateRequest;
import com.dada.hrm.dto.TicketDashboardStats;
import com.dada.hrm.dto.TicketFollowUpRequest;
import com.dada.hrm.entity.AppUser;
import com.dada.hrm.entity.Customer;
import com.dada.hrm.entity.ProductRegistration;
import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.ServiceTicketHistory;
import com.dada.hrm.entity.TicketFollowUp;
import com.dada.hrm.entity.TicketStatus;
import com.dada.hrm.entity.UserRole;
import com.dada.hrm.repository.AppUserRepository;
import com.dada.hrm.repository.CustomerRepository;
import com.dada.hrm.repository.ProductRegistrationRepository;
import com.dada.hrm.repository.ServiceTicketHistoryRepository;
import com.dada.hrm.repository.ServiceTicketRepository;
import com.dada.hrm.repository.TicketFollowUpRepository;

import jakarta.persistence.criteria.Predicate;

@Service
public class ServiceTicketService {
    // This is the main business-logic class for the electronics service desk.
    // Ticket controller receives HTTP request, then calls this service.
    private final ServiceTicketRepository ticketRepository;
    private final AppUserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final ProductRegistrationRepository productRepository;
    private final TicketFollowUpRepository followUpRepository;
    private final ServiceTicketHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final OtpService otpService;
    private final PasswordService passwordService;

    public ServiceTicketService(ServiceTicketRepository ticketRepository, AppUserRepository userRepository,
            CustomerRepository customerRepository, ProductRegistrationRepository productRepository,
            TicketFollowUpRepository followUpRepository, ServiceTicketHistoryRepository historyRepository,
            NotificationService notificationService, OtpService otpService, PasswordService passwordService) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.followUpRepository = followUpRepository;
        this.historyRepository = historyRepository;
        this.notificationService = notificationService;
        this.otpService = otpService;
        this.passwordService = passwordService;
    }

    public List<ServiceTicket> list(AppUser currentUser, TicketStatus status, String search) {
        // Technicians should only see their own assigned work.
        // Admins and employees can see the full service desk queue.
        if (currentUser.getRole() == UserRole.TECHNICIAN) {
            return ticketRepository.findByAssignedTechnicianOrderByCreatedAtDesc(currentUser);
        }
        if (status == null && (search == null || search.isBlank())) {
            return ticketRepository.findTop80ByOrderByCreatedAtDesc();
        }
        Specification<ServiceTicket> spec = (root, query, cb) -> {
            Predicate predicate = cb.conjunction();
            if (status != null) {
                predicate = cb.and(predicate, cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String like = "%" + search.toLowerCase() + "%";
                Predicate customer = cb.like(cb.lower(root.get("customerName")), like);
                Predicate phone = cb.like(cb.lower(root.get("customerPhone")), like);
                Predicate product = cb.like(cb.lower(root.get("productName")), like);
                Predicate serviceNumber = cb.like(cb.lower(root.get("serviceNumber")), like);
                predicate = cb.and(predicate, cb.or(customer, phone, product, serviceNumber));
            }
            return predicate;
        };
        return ticketRepository.findAll(spec);
    }

    @Transactional
    public ServiceTicket create(ServiceTicketRequest request, AppUser employee) {
        // Step 1: Copy the customer, product, warranty, and maintenance data from the
        // form.
        preventDuplicateSameDayTicket(request, null);
        ServiceTicket ticket = new ServiceTicket();
        applyRequest(ticket, request);
        assignServiceNumber(ticket);
        saveCustomerMaster(request);
        saveProductFromTicket(request);
        ticket.setRaisedBy(employee);
        // Step 2: First stage only captures the complaint.
        // Technician assignment happens later from Reports after category checking.
        ticket.setAssignedTechnician(null);
        ticket.setStatus(TicketStatus.NEW);
        // Step 3: Generate the resolve OTP now and store only its hash in the database.
        String closureOtp = generateClosureOtp(ticket);
        ticket = ticketRepository.save(ticket);
        // Step 4: Send the real OTP to the customer by email/WhatsApp.
        // The technician must ask the customer for this OTP before resolving the
        // ticket.
        notificationService.notifyTicketRaised(ticket, closureOtp);
        if (ticket.getAssignedTechnician() != null) {
            notificationService.notifyTicketAssigned(ticket);
        }
        return ticketRepository.save(ticket);
    }

    @Transactional
    public ServiceTicket update(Long id, ServiceTicketRequest request, AppUser modifiedBy) {
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        String editRemarks = required(request.editRemarks(), "Edit remarks");
        String oldData = ticketSnapshot(ticket);
        preventDuplicateSameDayTicket(request, id);
        applyRequest(ticket, request);
        saveCustomerMaster(request);
        saveProductFromTicket(request);
        if (request.assignedTechnicianId() != null) {
            ticket.setAssignedTechnician(loadTechnician(request.assignedTechnicianId()));
            if (ticket.getStatus() == TicketStatus.NEW || ticket.getStatus() == TicketStatus.REOPENED) {
                ticket.setStatus(TicketStatus.ASSIGNED);
            }
            notificationService.notifyTicketAssigned(ticket);
        }
        if (!ticket.hasClosureOtp()) {
            notificationService.notifyTicketRaised(ticket, generateClosureOtp(ticket));
        }
        ServiceTicket savedTicket = ticketRepository.save(ticket);
        saveEditHistory(savedTicket, modifiedBy, editRemarks, oldData, ticketSnapshot(savedTicket));
        return savedTicket;
    }

    public ServiceTicket start(Long id, AppUser technician) {
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        requireAssignedTechnician(ticket, technician);
        if (!ticket.hasClosureOtp()) {
            notificationService.notifyTicketRaised(ticket, generateClosureOtp(ticket));
        }
        ticket.setStatus(TicketStatus.IN_PROGRESS);
        notificationService.notifyTicketStarted(ticket);
        return ticketRepository.save(ticket);
    }

    public ServiceTicket close(Long id, CloseTicketRequest request, AppUser technician) {
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        requireAssignedTechnician(ticket, technician);
        if (ticket.getStatus() != TicketStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start the ticket before resolving it");
        }
        // The ticket closes only when the OTP typed by the technician matches the
        // hashed OTP that was generated when the ticket was raised.
        requireValidClosureOtp(ticket, request.closureOtp());
        ticket.setTechnicianNotes(required(request.technicianNotes(), "Work remarks"));
        ticket.setClosureSummary(required(request.closureSummary(), "Closure remarks"));
        ticket.setClosedBy(technician);
        ticket.setClosedByUsername(technician.getUsername());
        ticket.setClosedByRole(technician.getRole().name());
        ticket.setStatus(TicketStatus.RESOLVED);
        ticket.setClosedAt(LocalDateTime.now());
        notificationService.notifyTicketClosed(ticket);
        return ticketRepository.save(ticket);
    }

    @Transactional
    public ServiceTicket updateStatus(Long id, TicketStatusUpdateRequest request, AppUser user) {
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        requireAssignedTechnician(ticket, user);
        TicketStatus targetStatus = parseStatus(request.status());
        if (!List.of(TicketStatus.PENDING, TicketStatus.IN_PROGRESS, TicketStatus.WORKAROUND, TicketStatus.REOPENED,
                TicketStatus.CLOSED, TicketStatus.RESOLVED).contains(targetStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a valid status");
        }

        String remarks = required(request.remarks(), "Remarks");
        if (targetStatus == TicketStatus.REOPENED) {
            if (!isTerminalStatus(ticket.getStatus())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Only resolved or closed tickets can be reopened");
            }
            ticket.setReopenCount(ticket.getReopenCount() + 1);
            ticket.setReopenedAt(LocalDateTime.now());
            ticket.setReopenedByUsername(user.getUsername());
            ticket.setReopenedByRole(user.getRole().name());
            ticket.setReopenReason(remarks);
            ticket.setClosedAt(null);
            ticket.setClosedBy(null);
            ticket.setClosedByUsername(null);
            ticket.setClosedByRole(null);
            ticket.setTechnicianNotes(null);
            ticket.setClosureSummary(null);
            generateClosureOtp(ticket);
            ticket.setStatus(TicketStatus.REOPENED);
        } else if (targetStatus == TicketStatus.RESOLVED) {
            requireValidClosureOtp(ticket, request.closureOtp());
            markResolved(ticket, user, remarks, TicketStatus.RESOLVED);
            notificationService.notifyTicketClosed(ticket);
        } else if (targetStatus == TicketStatus.CLOSED) {
            if (user.getRole() != UserRole.ADMIN) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admin can close without OTP");
            }
            markResolved(ticket, user, remarks, TicketStatus.CLOSED);
        } else {
            ticket.setStatus(targetStatus);
            ticket.setLastFollowUpAt(LocalDateTime.now());
        }

        TicketFollowUp log = new TicketFollowUp();
        log.setServiceTicket(ticket);
        log.setFollowUpNumber(ticket.getFollowUpCount() + 1);
        log.setPreviousTechnician(ticket.getAssignedTechnician());
        log.setFollowUpBy(user);
        log.setReason("Status updated to " + targetStatus.name().replace('_', ' '));
        log.setNotes(remarks);
        log.setVisitIssueObserved(remarks);
        log.setTechnicianUpdate(remarks);
        log.setActionTaken(remarks);
        log.setTechnicianVisited(targetStatus != TicketStatus.PENDING);
        log.setResolvedAfterFollowUp(isTerminalStatus(targetStatus));
        ticket.setFollowUpCount(ticket.getFollowUpCount() + 1);
        ticket.setLastFollowUpAt(LocalDateTime.now());
        ticketRepository.save(ticket);
        followUpRepository.save(log);
        return ticketRepository.save(ticket);
    }

    @Transactional
    public ServiceTicket updateServiceCategory(Long id, ServiceCategoryUpdateRequest request, AppUser modifiedBy) {
        if (modifiedBy.getRole() != UserRole.ADMIN && modifiedBy.getRole() != UserRole.EMPLOYEE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only admin or employee can change service category");
        }
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        String oldData = ticketSnapshot(ticket);
        String newCategory = required(request.serviceCategory(), "Service category").toUpperCase();
        if (!List.of("SERVICE", "WARRANTY", "MAINTENANCE").contains(newCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a valid service category");
        }
        String remarks = required(request.remarks(), "Remarks");
        String oldCategory = ticket.getServiceCategory();
        ticket.setServiceCategory(newCategory);
        if ("SERVICE".equals(newCategory) || "MAINTENANCE".equals(newCategory)) {
            if (request.expectedVisitDate() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Expected visit date is required for service or maintenance");
            }
            ticket.setExpectedVisitDate(request.expectedVisitDate());
            ticket.setWarrantyClaimNumber(null);
            if (request.assignedTechnicianId() != null) {
                ticket.setAssignedTechnician(loadTechnician(request.assignedTechnicianId()));
            }
            if (!isTerminalStatus(ticket.getStatus())) {
                ticket.setStatus(TicketStatus.ASSIGNED);
            }
        } else if ("WARRANTY".equals(newCategory)) {
            // Warranty follows the warranty-company process, not field technician
            // assignment.
            ticket.setAssignedTechnician(null);
            ticket.setExpectedVisitDate(null);
            if (!isTerminalStatus(ticket.getStatus())) {
                ticket.setStatus(TicketStatus.ASSIGNED);
            }
            ticket.setWarrantyClaimNumber(blankToNull(request.warrantyClaimNumber()));
            ticket.setWarrantyCompanyNotified(false);
        }
        ServiceTicket savedTicket = ticketRepository.save(ticket);
        String claimNote = "WARRANTY".equals(newCategory) && savedTicket.getWarrantyClaimNumber() != null
                ? " Claim number: " + savedTicket.getWarrantyClaimNumber() + "."
                : "";
        saveEditHistory(savedTicket, modifiedBy,
                "Service category changed from " + oldCategory + " to " + newCategory + "." + claimNote + " " + remarks,
                oldData, ticketSnapshot(savedTicket));
        TicketFollowUp log = new TicketFollowUp();
        log.setServiceTicket(savedTicket);
        log.setFollowUpNumber(savedTicket.getFollowUpCount() + 1);
        log.setPreviousTechnician(savedTicket.getAssignedTechnician());
        log.setFollowUpBy(modifiedBy);
        log.setReason("Service category changed");
        log.setNotes("Changed from " + oldCategory + " to " + newCategory + "." + claimNote + " " + remarks);
        log.setVisitIssueObserved(remarks);
        log.setTechnicianUpdate(remarks);
        log.setActionTaken("Service category updated");
        log.setTechnicianVisited(false);
        log.setResolvedAfterFollowUp(false);
        savedTicket.setFollowUpCount(savedTicket.getFollowUpCount() + 1);
        savedTicket.setLastFollowUpAt(LocalDateTime.now());
        ticketRepository.save(savedTicket);
        followUpRepository.save(log);
        if (("SERVICE".equals(newCategory) || "MAINTENANCE".equals(newCategory))
                && savedTicket.getAssignedTechnician() != null) {
            notificationService.notifyTicketAssigned(savedTicket);
        }
        if ("WARRANTY".equals(newCategory)) {
            notificationService.notifyWarrantyCompany(savedTicket);
        }
        return ticketRepository.save(savedTicket);
    }

    @Transactional
    public ServiceTicket reopen(Long id, ReopenTicketRequest request, AppUser reopenedBy) {
        if (reopenedBy.getRole() != UserRole.ADMIN && reopenedBy.getRole() != UserRole.EMPLOYEE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only admin or employee can reopen a resolved ticket");
        }
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        if (!isTerminalStatus(ticket.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only resolved tickets can be reopened");
        }
        String reason = required(request.reopenReason(), "Reopen reason");
        AppUser previousTechnician = ticket.getAssignedTechnician();
        if (request.assignedTechnicianId() != null) {
            ticket.setAssignedTechnician(loadTechnician(request.assignedTechnicianId()));
        }
        ticket.setExpectedVisitDate(request.nextExpectedVisitDate());
        ticket.setReopenCount(ticket.getReopenCount() + 1);
        ticket.setReopenedAt(LocalDateTime.now());
        ticket.setReopenedByUsername(reopenedBy.getUsername());
        ticket.setReopenedByRole(reopenedBy.getRole().name());
        ticket.setReopenReason(reason);
        ticket.setClosedAt(null);
        ticket.setClosedBy(null);
        ticket.setClosedByUsername(null);
        ticket.setClosedByRole(null);
        ticket.setTechnicianNotes(null);
        ticket.setClosureSummary(null);
        String closureOtp = generateClosureOtp(ticket);
        ticket.setStatus(ticket.getAssignedTechnician() == null ? TicketStatus.REOPENED : TicketStatus.ASSIGNED);

        TicketFollowUp reopenLog = new TicketFollowUp();
        reopenLog.setServiceTicket(ticket);
        reopenLog.setFollowUpNumber(ticket.getFollowUpCount() + 1);
        reopenLog.setPreviousTechnician(previousTechnician);
        reopenLog.setNewTechnician(ticket.getAssignedTechnician());
        reopenLog.setFollowUpBy(reopenedBy);
        reopenLog.setReason("Ticket reopened");
        reopenLog.setNotes(reason);
        reopenLog.setTechnicianVisited(false);
        reopenLog.setResolvedAfterFollowUp(false);
        reopenLog.setNextExpectedVisitDate(request.nextExpectedVisitDate());
        ticket.setFollowUpCount(ticket.getFollowUpCount() + 1);
        ticket.setLastFollowUpAt(LocalDateTime.now());

        ServiceTicket savedTicket = ticketRepository.save(ticket);
        followUpRepository.save(reopenLog);
        notificationService.notifyTicketRaised(savedTicket, closureOtp);
        if (savedTicket.getAssignedTechnician() != null) {
            notificationService.notifyTicketAssigned(savedTicket);
        }
        return ticketRepository.save(savedTicket);
    }

    @Transactional
    public TicketFollowUp recordFollowUp(Long id, TicketFollowUpRequest request, AppUser employee) {
        // Employees/admins use this when expected visit date is missed,
        // or when they want to assign a different technician.
        if (employee.getRole() != UserRole.ADMIN && employee.getRole() != UserRole.EMPLOYEE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admin or employee can record follow-up");
        }
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        if (isTerminalStatus(ticket.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Resolved ticket does not need follow-up. Reopen it if the issue has returned.");
        }

        TicketFollowUp followUp = new TicketFollowUp();
        followUp.setServiceTicket(ticket);
        followUp.setFollowUpNumber(ticket.getFollowUpCount() + 1);
        followUp.setPreviousTechnician(ticket.getAssignedTechnician());
        followUp.setFollowUpBy(employee);
        followUp.setReason(required(request.reason(), "Follow-up reason"));
        followUp.setNotes(request.notes());
        followUp.setTechnicianVisited(Boolean.TRUE.equals(request.technicianVisited()));
        followUp.setResolvedAfterFollowUp(Boolean.TRUE.equals(request.resolvedAfterFollowUp()));
        if (followUp.isTechnicianVisited() && !followUp.isResolvedAfterFollowUp()) {
            followUp.setVisitIssueObserved(required(request.visitIssueObserved(), "Problem observed by technician"));
            followUp.setTechnicianUpdate(required(request.technicianUpdate(), "Technician update"));
        } else {
            followUp.setVisitIssueObserved(request.visitIssueObserved());
            followUp.setTechnicianUpdate(request.technicianUpdate());
        }
        followUp.setActionTaken(request.actionTaken());
        followUp.setNextExpectedVisitDate(request.nextExpectedVisitDate());

        if (request.newTechnicianId() != null) {
            AppUser newTechnician = loadTechnician(request.newTechnicianId());
            followUp.setNewTechnician(newTechnician);
            ticket.setAssignedTechnician(newTechnician);
            ticket.setStatus(TicketStatus.ASSIGNED);
            notificationService.notifyTicketAssigned(ticket);
        }
        if (Boolean.TRUE.equals(request.technicianVisited()) && !Boolean.TRUE.equals(request.resolvedAfterFollowUp())
                && ticket.getStatus() == TicketStatus.IN_PROGRESS) {
            ticket.setStatus(TicketStatus.VISIT_LOGGED);
        }
        if (request.nextExpectedVisitDate() != null) {
            ticket.setExpectedVisitDate(request.nextExpectedVisitDate());
        }
        ticket.setFollowUpCount(ticket.getFollowUpCount() + 1);
        ticket.setLastFollowUpAt(LocalDateTime.now());
        ticketRepository.save(ticket);
        return followUpRepository.save(followUp);
    }

    public List<TicketFollowUp> followUps(Long id, AppUser currentUser) {
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        if (currentUser.getRole() == UserRole.TECHNICIAN
                && (ticket.getAssignedTechnician() == null
                        || !ticket.getAssignedTechnician().getId().equals(currentUser.getId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ticket is not assigned to this technician");
        }
        return followUpRepository.findByServiceTicketOrderByFollowUpNumberAsc(ticket);
    }

    public List<ServiceTicketHistory> histories(Long id, AppUser currentUser) {
        ServiceTicket ticket = ticketRepository.findById(id).orElseThrow();
        if (currentUser.getRole() == UserRole.TECHNICIAN
                && (ticket.getAssignedTechnician() == null
                        || !ticket.getAssignedTechnician().getId().equals(currentUser.getId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ticket is not assigned to this technician");
        }
        return historyRepository.findByServiceTicketOrderByModifiedAtDesc(ticket);
    }

    public TicketDashboardStats dashboard() {
        LocalDate today = LocalDate.now();
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay().minusNanos(1);
        long newTickets = ticketRepository.countByStatus(TicketStatus.NEW);
        long assigned = ticketRepository
                .countByStatusIn(List.of(TicketStatus.ASSIGNED, TicketStatus.REOPENED, TicketStatus.PENDING));
        long inProgress = ticketRepository
                .countByStatusIn(List.of(TicketStatus.IN_PROGRESS, TicketStatus.VISIT_LOGGED, TicketStatus.WORKAROUND));
        long closed = ticketRepository.countByStatusIn(List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED));
        return new TicketDashboardStats(newTickets, assigned, inProgress, closed,
                ticketRepository.countByCreatedAtBetween(start, end), newTickets + assigned + inProgress);
    }

    public Page<ServiceTicket> ticketReport(AppUser currentUser, String serviceCategory, LocalDate fromDate,
            LocalDate toDate, Pageable pageable) {
        // Report screen filter:
        // serviceCategory can be SERVICE, WARRANTY, MAINTENANCE, or blank for all.
        // fromDate/toDate use createdAt because reports normally show when ticket was
        // raised.
        Specification<ServiceTicket> spec = (root, query, cb) -> {
            Predicate predicate = cb.conjunction();
            if (currentUser.getRole() == UserRole.TECHNICIAN) {
                predicate = cb.and(predicate, cb.equal(root.get("assignedTechnician"), currentUser));
            }
            if (serviceCategory != null && !serviceCategory.isBlank()) {
                predicate = cb.and(predicate, cb.equal(root.get("serviceCategory"), serviceCategory.toUpperCase()));
            }
            if (fromDate != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate.atStartOfDay()));
            }
            if (toDate != null) {
                LocalDateTime endOfToDate = toDate.plusDays(1).atStartOfDay().minusNanos(1);
                predicate = cb.and(predicate, cb.lessThanOrEqualTo(root.get("createdAt"), endOfToDate));
            }
            return predicate;
        };
        return ticketRepository.findAll(spec, pageable);
    }

    private void applyRequest(ServiceTicket ticket, ServiceTicketRequest request) {
        // This method is shared by create and update so ticket validation stays in one
        // place.
        ticket.setCustomerName(required(request.customerName(), "Customer name"));
        ticket.setCustomerPhone(required(request.customerPhone(), "Customer phone"));
        ticket.setCustomerEmail(request.customerEmail());
        ticket.setCustomerAddress(request.customerAddress());
        ticket.setProductName(required(request.productName(), "Product name"));
        ticket.setProductSerialNumber(request.productSerialNumber());
        ticket.setServiceCategory(required(request.serviceCategory(), "Service category").toUpperCase());
        ticket.setWarrantyCompanyName(request.warrantyCompanyName());
        ticket.setWarrantyCompanyEmail(request.warrantyCompanyEmail());
        ticket.setWarrantyClaimNumber(request.warrantyClaimNumber());
        ticket.setWarrantyValidUntil(request.warrantyValidUntil());
        ticket.setMaintenancePlanName(request.maintenancePlanName());
        ticket.setMaintenanceDueDate(request.maintenanceDueDate());
        ticket.setIssueType(required(request.issueType(), "Issue type"));
        ticket.setComplaintDetails(required(request.complaintDetails(), "Complaint details"));
        ticket.setPriority(required(request.priority(), "Priority"));
        ticket.setExpectedVisitDate(request.expectedVisitDate());
    }

    private void preventDuplicateSameDayTicket(ServiceTicketRequest request, Long excludeId) {
        // Business rule:
        // Duplicate means same product only. Customer name and mobile are not checked
        // here.
        // Example: TV and Washing Machine can have separate tickets today.
        // But the same product should not be saved twice while the earlier ticket is
        // open.
        // If the earlier matching ticket is RESOLVED/CLOSED, a new ticket is allowed.
        // This backend check protects the database even if user double-clicks Save or
        // opens two tabs.
        String productName = required(request.productName(), "Product name");
        LocalDate today = LocalDate.now();
        long duplicates = ticketRepository.countOpenSameProductOnDay(productName,
                List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED), today.atStartOfDay(),
                today.plusDays(1).atStartOfDay().minusNanos(1), excludeId);
        if (duplicates > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Duplicate ticket blocked. An open ticket already exists today for the same product. Resolve the previous same-product ticket first, or choose a different product.");
        }
    }

    private AppUser loadTechnician(Long id) {
        AppUser technician = userRepository.findById(id).orElseThrow();
        // Only technician-type users are allowed in the assignedTechnician column.
        if (technician.getRole() != UserRole.TECHNICIAN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected user is not a technician");
        }
        return technician;
    }

    private boolean isTerminalStatus(TicketStatus status) {
        return status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED;
    }

    private TicketStatus parseStatus(String status) {
        try {
            return TicketStatus.valueOf(required(status, "Status").toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ticket status");
        }
    }

    private void markResolved(ServiceTicket ticket, AppUser user, String remarks, TicketStatus status) {
        ticket.setTechnicianNotes(remarks);
        ticket.setClosureSummary(remarks);
        ticket.setClosedBy(user);
        ticket.setClosedByUsername(user.getUsername());
        ticket.setClosedByRole(user.getRole().name());
        ticket.setStatus(status);
        ticket.setClosedAt(LocalDateTime.now());
    }

    private synchronized void assignServiceNumber(ServiceTicket ticket) {
        // This method creates the automatic service number.
        // Financial year rule:
        // - April 1 to December 31 uses the current calendar year.
        // - January 1 to March 31 still belongs to the previous financial year.
        // Example: 15-Jan-2027 belongs to financial year 2026-27.
        // Format:
        // - SERVICE -> S262700001
        // - WARRANTY -> W262700001
        // - MAINTENANCE -> M262700001
        int financialYear = currentFinancialYear(LocalDate.now());
        String serviceCategory = ticket.getServiceCategory();
        int nextSerial = ticketRepository.findMaxServiceSerialForFinancialYearAndCategory(financialYear,
                serviceCategory) + 1;
        String prefix = serviceNumberPrefix(serviceCategory);
        String yearCode = financialYearCode(financialYear);
        String serviceNumber = prefix + yearCode + String.format("%05d", nextSerial);
        while (ticketRepository.existsByServiceNumber(serviceNumber)) {
            nextSerial++;
            serviceNumber = prefix + yearCode + String.format("%05d", nextSerial);
        }
        ticket.setFinancialYear(financialYear);
        ticket.setServiceSerial(nextSerial);
        ticket.setServiceNumber(serviceNumber);
    }

    private int currentFinancialYear(LocalDate date) {
        if (date.getMonthValue() >= 4) {
            return date.getYear();
        }
        return date.getYear() - 1;
    }

    private String financialYearCode(int financialYear) {
        // If financialYear is 2026, the service number year code becomes 2627.
        int startYear = financialYear % 100;
        int endYear = (financialYear + 1) % 100;
        return String.format("%02d%02d", startYear, endYear);
    }

    private String serviceNumberPrefix(String serviceCategory) {
        // Prefix depends on ticket type selected in the service ticket form.
        if ("WARRANTY".equalsIgnoreCase(serviceCategory)) {
            return "W";
        }
        if ("MAINTENANCE".equalsIgnoreCase(serviceCategory)) {
            return "M";
        }
        return "S";
    }

    private void saveCustomerMaster(ServiceTicketRequest request) {
        // Customer master is updated every time a ticket is saved.
        // Phone number is used as the unique identity because service centers usually
        // identify callers by mobile.
        String phone = required(request.customerPhone(), "Customer phone");
        Customer customer = customerRepository.findByCustomerPhone(phone).orElseGet(Customer::new);
        customer.setCustomerName(required(request.customerName(), "Customer name"));
        customer.setCustomerPhone(phone);
        customer.setCustomerEmail(request.customerEmail());
        if (request.customerAddress() != null && !request.customerAddress().isBlank()) {
            customer.setAddressLine(request.customerAddress());
        }
        customer.setLatestProductName(request.productName());
        customer.setLatestProductSerialNumber(request.productSerialNumber());
        if (customer.getCustomerSource() == null || customer.getCustomerSource().isBlank()) {
            customer.setCustomerSource("Service Ticket");
        }
        if (customer.getCustomerStatus() == null || customer.getCustomerStatus().isBlank()) {
            customer.setCustomerStatus("Active");
        }
        if (customer.getCustomerType() == null || customer.getCustomerType().isBlank()) {
            customer.setCustomerType("Retail");
        }
        customer.setTotalTickets(customer.getId() == null ? 1 : customer.getTotalTickets() + 1);
        customerRepository.save(customer);
    }

    private void saveProductFromTicket(ServiceTicketRequest request) {
        // This makes the application learn new products from service tickets also.
        // Next time the same customer calls, employee can select the product and serial
        // from dropdown.
        String phone = required(request.customerPhone(), "Customer phone");
        String productName = required(request.productName(), "Product name");
        String serial = request.productSerialNumber();
        boolean alreadyExists = serial != null && !serial.isBlank()
                ? productRepository.findFirstByCustomerPhoneAndProductSerialNumberIgnoreCase(phone, serial).isPresent()
                : productRepository.findFirstByCustomerPhoneAndProductNameIgnoreCase(phone, productName).isPresent();
        if (alreadyExists) {
            return;
        }
        ProductRegistration product = new ProductRegistration();
        product.setCustomerName(required(request.customerName(), "Customer name"));
        product.setCustomerPhone(phone);
        product.setCustomerEmail(request.customerEmail());
        product.setProductName(productName);
        product.setProductSerialNumber(serial);
        product.setMaintenanceDueDate(request.maintenanceDueDate());
        product.setWarrantyValidUntil(request.warrantyValidUntil());
        product.setSalesTeamReference("Service Ticket Entry");
        productRepository.save(product);
    }

    private String generateClosureOtp(ServiceTicket ticket) {
        String closureOtp = otpService.generateSixDigitOtp();
        // Never store the plain OTP. Store the hashed value, just like a password.
        ticket.setClosureOtpHash(passwordService.hash(closureOtp));
        ticket.setClosureOtpGeneratedAt(LocalDateTime.now());
        return closureOtp;
    }

    private void saveEditHistory(ServiceTicket ticket, AppUser modifiedBy, String editRemarks, String oldData,
            String newData) {
        ServiceTicketHistory history = new ServiceTicketHistory();
        history.setServiceTicket(ticket);
        history.setModifiedBy(modifiedBy);
        history.setEditRemarks(editRemarks);
        history.setOldData(oldData);
        history.setNewData(newData);
        historyRepository.save(history);
    }

    private String ticketSnapshot(ServiceTicket ticket) {
        // Human-readable snapshot used by the edit history screen.
        // This is intentionally plain text so a non-technical admin can read what
        // changed.
        StringBuilder snapshot = new StringBuilder()
                .append("Customer: ").append(safe(ticket.getCustomerName())).append("\n")
                .append("Mobile: ").append(safe(ticket.getCustomerPhone())).append("\n")
                .append("Email: ").append(safe(ticket.getCustomerEmail())).append("\n")
                .append("Address: ").append(safe(ticket.getCustomerAddress())).append("\n")
                .append("Product: ").append(safe(ticket.getProductName())).append("\n")
                .append("Serial: ").append(safe(ticket.getProductSerialNumber())).append("\n")
                .append("Category: ").append(safe(ticket.getServiceCategory())).append("\n");
        if ("WARRANTY".equalsIgnoreCase(ticket.getServiceCategory())) {
            snapshot.append("Warranty Company: ").append(safe(ticket.getWarrantyCompanyName())).append("\n")
                    .append("Warranty Email: ").append(safe(ticket.getWarrantyCompanyEmail())).append("\n")
                    .append("Claim No: ").append(safe(ticket.getWarrantyClaimNumber())).append("\n")
                    .append("Warranty Valid Until: ").append(safeDate(ticket.getWarrantyValidUntil())).append("\n");
        }
        if ("MAINTENANCE".equalsIgnoreCase(ticket.getServiceCategory())) {
            snapshot.append("Maintenance Plan: ").append(safe(ticket.getMaintenancePlanName())).append("\n")
                    .append("Maintenance Due: ").append(safeDate(ticket.getMaintenanceDueDate())).append("\n");
        }
        snapshot.append("Issue Type: ").append(safe(ticket.getIssueType())).append("\n")
                .append("Complaint: ").append(safe(ticket.getComplaintDetails())).append("\n")
                .append("Priority: ").append(safe(ticket.getPriority())).append("\n")
                .append("Expected Visit: ").append(safeDate(ticket.getExpectedVisitDate())).append("\n")
                .append("Technician: ").append(ticket.getAssignedTechnician() == null ? "Not assigned"
                        : safe(ticket.getAssignedTechnician().getFullName()))
                .append("\n")
                .append("Status: ").append(ticket.getStatus());
        return snapshot.toString();
    }

    private void requireAssignedTechnician(ServiceTicket ticket, AppUser technician) {
        // Admin and employee can help resolve any ticket with customer OTP.
        // Technicians can resolve only their own assigned tickets.
        if (technician.getRole() == UserRole.ADMIN || technician.getRole() == UserRole.EMPLOYEE) {
            return;
        }
        if (ticket.getAssignedTechnician() == null
                || !ticket.getAssignedTechnician().getId().equals(technician.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ticket is not assigned to this technician");
        }
    }

    private void requireValidClosureOtp(ServiceTicket ticket, String closureOtp) {
        if (!ticket.hasClosureOtp()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resolve OTP was not generated for this ticket");
        }
        if (closureOtp == null || closureOtp.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resolve OTP is required");
        }
        if (!passwordService.matches(closureOtp.trim(), ticket.closureOtpHashForVerification())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Enter correct OTP");
        }
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return value.trim();
    }

    private String blankToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "Not set" : value.trim();
    }

    private String safeDate(LocalDate value) {
        return value == null ? "Not set" : value.toString();
    }
}
