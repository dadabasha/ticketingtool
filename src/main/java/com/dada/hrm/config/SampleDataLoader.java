package com.dada.hrm.config;

import java.time.LocalDate;

import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.dada.hrm.entity.ActivityStatus;
import com.dada.hrm.entity.AppUser;
import com.dada.hrm.entity.ApplicationStatus;
import com.dada.hrm.entity.BackupStatus;
import com.dada.hrm.entity.DailyActivity;
import com.dada.hrm.entity.ServiceTicket;
import com.dada.hrm.entity.TicketStatus;
import com.dada.hrm.entity.UserRole;
import com.dada.hrm.repository.AppUserRepository;
import com.dada.hrm.repository.DailyActivityRepository;
import com.dada.hrm.repository.ServiceTicketRepository;
import com.dada.hrm.service.PasswordService;

@Component
@Order(10)
public class SampleDataLoader implements CommandLineRunner {
    private static final String ADMIN_MENUS = "DASHBOARD,TICKETS,CLOSE_TICKET,USER_MANAGEMENT,REPORTS,REPORT_ALL_TICKETS,REPORT_CATEGORY,PRODUCT_UPLOAD,ROLE_MASTER,CUSTOMERS,ADD_TECHNICIANS,EDIT_HISTORY";
    private static final String EMPLOYEE_MENUS = "DASHBOARD,TICKETS,CLOSE_TICKET,REPORTS,REPORT_ALL_TICKETS,REPORT_CATEGORY,PRODUCT_UPLOAD,CUSTOMERS";
    private static final String TECHNICIAN_MENUS = "DASHBOARD,CLOSE_TICKET,TRACKING";
    // This class creates starter users and sample tickets when database is empty.
    // It helps you login immediately after running the project.
    private final AppUserRepository userRepository;
    private final DailyActivityRepository activityRepository;
    private final ServiceTicketRepository ticketRepository;
    private final PasswordService passwordService;
    private final boolean sampleDataEnabled;
    private final String sampleAdminPassword;
    private final String sampleEmployeePassword;
    private final String sampleTechnicianPassword;

    public SampleDataLoader(AppUserRepository userRepository, DailyActivityRepository activityRepository,
            ServiceTicketRepository ticketRepository, PasswordService passwordService,
            @Value("${app.sample-data.enabled:false}") boolean sampleDataEnabled,
            @Value("${app.sample-data.admin-password:}") String sampleAdminPassword,
            @Value("${app.sample-data.employee-password:}") String sampleEmployeePassword,
            @Value("${app.sample-data.technician-password:}") String sampleTechnicianPassword) {
        this.userRepository = userRepository;
        this.activityRepository = activityRepository;
        this.ticketRepository = ticketRepository;
        this.passwordService = passwordService;
        this.sampleDataEnabled = sampleDataEnabled;
        this.sampleAdminPassword = sampleAdminPassword;
        this.sampleEmployeePassword = sampleEmployeePassword;
        this.sampleTechnicianPassword = sampleTechnicianPassword;
    }

    @Override
    public void run(String... args) {
        normalizeTechnicianMenuAccess();
        if (!sampleDataEnabled) {
            // Security note:
            // Demo/sample users are disabled by default so production deployments do not
            // accidentally expose known usernames and passwords. To create sample data in
            // a local training system, explicitly set app.sample-data.enabled=true and
            // provide the three sample passwords through environment variables/properties.
            return;
        }
        if (sampleAdminPassword.isBlank() || sampleEmployeePassword.isBlank() || sampleTechnicianPassword.isBlank()) {
            // Do not create demo users with weak default passwords.
            return;
        }
        // Create these users only if they are missing.
        createUserIfMissing("admin", sampleAdminPassword, "System Admin", "admin@example.com", "9000000001", UserRole.ADMIN);
        createUserIfMissing("employee", sampleEmployeePassword, "Kiran Desk", "employee@example.com", "9000000002", UserRole.EMPLOYEE);
        createUserIfMissing("tech", sampleTechnicianPassword, "Asha Technician", "technician@example.com", "9000000003", UserRole.TECHNICIAN);
        createUserIfMissing("ravi", sampleTechnicianPassword, "Ravi Technician", "technician2@example.com", "9000000004", UserRole.TECHNICIAN);
        if (ticketRepository.count() == 0) {
            // Add example tickets so the dashboard is not blank on first run.
            AppUser employee = userRepository.findByUsername("employee").orElseThrow();
            AppUser technician = userRepository.findByUsername("tech").orElseThrow();
            createTicket("Sana Fathima", "9876543210", "sana@example.com", "LG Refrigerator",
                    "Cooling stopped after power fluctuation", "Cooling", "High", "WARRANTY", employee, technician, TicketStatus.ASSIGNED);
            createTicket("Rahul Varma", "9123456780", "rahul@example.com", "Samsung LED TV",
                    "Display turns black after 10 minutes", "Display", "Medium", "MAINTENANCE", employee, null, TicketStatus.NEW);
        }
        if (activityRepository.count() == 0) {
            // Old daily activity examples for report/export module.
            createActivity(LocalDate.now(), "Asha Kumar", "SAP ERP", ApplicationStatus.WORKING, BackupStatus.SUCCESS, 8, 7, 1, ActivityStatus.COMPLETED);
            createActivity(LocalDate.now(), "Ravi Menon", "Payroll Portal", ApplicationStatus.NOT_WORKING, BackupStatus.FAILED, 6, 4, 3, ActivityStatus.PENDING);
            createActivity(LocalDate.now().minusDays(1), "Asha Kumar", "Inventory ERP", ApplicationStatus.WORKING, BackupStatus.NOT_CHECKED, 3, 3, 0, ActivityStatus.COMPLETED);
        }
    }

    private void normalizeTechnicianMenuAccess() {
        // Apply the same technician feature list to every technician-type user.
        // This is useful when admin created technicians earlier with different menu values.
        for (AppUser user : userRepository.findAll()) {
            if (user.getRole() == UserRole.TECHNICIAN) {
                user.setMenuAccess(addMissingMenus(user.getMenuAccess(), TECHNICIAN_MENUS));
                userRepository.save(user);
            }
        }
    }

    private String addMissingMenus(String currentAccess, String requiredAccess) {
        // Keep permissions admin already gave and append only missing values.
        String access = currentAccess == null || currentAccess.isBlank() ? "" : currentAccess.trim();
        for (String menu : requiredAccess.split(",")) {
            String cleanMenu = menu.trim();
            if (!cleanMenu.isBlank() && !("," + access + ",").contains("," + cleanMenu + ",")) {
                access = access.isBlank() ? cleanMenu : access + "," + cleanMenu;
            }
        }
        return access;
    }

    private void createUser(String username, String password, String fullName, String email, String mobileNumber, UserRole role) {
        // Helper method to create and save one user.
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPassword(passwordService.hash(password));
        user.setFullName(fullName);
        user.setEmail(email);
        user.setMobileNumber(mobileNumber);
        user.setRole(role);
        user.setMenuAccess(defaultMenus(role));
        // Demo users are normal active users, so they do not need first-login password change.
        user.setActive(true);
        user.setFailedLoginAttempts(0);
        user.setPasswordChangeRequired(false);
        userRepository.save(user);
    }

    private void createUserIfMissing(String username, String password, String fullName, String email,
            String mobileNumber, UserRole role) {
        // If user already exists, do not duplicate it.
        // If old password is plain text, convert it to hashed password.
        userRepository.findByUsername(username).ifPresentOrElse(user -> {
            if (!passwordService.isHashed(user.getPassword())) {
                user.setPassword(passwordService.hash(user.getPassword()));
            }
            if (user.getEmail() == null || user.getEmail().isBlank()) {
                user.setEmail(email);
            }
            if (user.getMobileNumber() == null || user.getMobileNumber().isBlank()) {
                user.setMobileNumber(mobileNumber);
            }
            if (role == UserRole.TECHNICIAN) {
                // Every technician must get the same field-work screens.
                // This also fixes older technician users that were created with missing menu access.
                user.setMenuAccess(addMissingMenus(user.getMenuAccess(), TECHNICIAN_MENUS));
            } else if (user.getMenuAccess() == null || user.getMenuAccess().isBlank()) {
                user.setMenuAccess(defaultMenus(role));
            } else if ((role == UserRole.ADMIN || role == UserRole.EMPLOYEE) && !user.getMenuAccess().contains("CUSTOMERS")) {
                user.setMenuAccess(user.getMenuAccess().replace("DASHBOARD", "DASHBOARD,CUSTOMERS"));
            } else if (user.getMenuAccess().contains("MASTERS")) {
                // Convert the old combined Masters menu into separate screens.
                user.setMenuAccess(defaultMenus(role));
            } else if (user.getMenuAccess().contains("REPORTS") && !user.getMenuAccess().contains("REPORT_ALL_TICKETS")) {
                // Convert the old single Reports menu into separate report permissions.
                user.setMenuAccess(defaultMenus(role));
            } else if (!user.getMenuAccess().contains("CLOSE_TICKET")) {
                // Add the new Close Ticket permission to older demo users.
                user.setMenuAccess(defaultMenus(role));
            } else if (role == UserRole.ADMIN && !user.getMenuAccess().contains("EDIT_HISTORY")) {
                // Admin should see edit history by default.
                user.setMenuAccess(addMissingMenus(user.getMenuAccess(), "EDIT_HISTORY"));
            }
            if (role == UserRole.ADMIN) {
                // Admin should see the technician master menu by default.
                user.setMenuAccess(addMissingMenus(user.getMenuAccess(), "ADD_TECHNICIANS"));
            }
            user.setActive(true);
            user.setFailedLoginAttempts(0);
            user.setPasswordChangeRequired(false);
            user.setLockedAt(null);
            userRepository.save(user);
        }, () -> createUser(username, password, fullName, email, mobileNumber, role));
    }

    private String defaultMenus(UserRole role) {
        if (role == UserRole.TECHNICIAN) {
            return TECHNICIAN_MENUS;
        }
        if (role == UserRole.ADMIN) {
            return ADMIN_MENUS;
        }
        return EMPLOYEE_MENUS;
    }

    private void createTicket(String customerName, String phone, String email, String product, String details,
            String issueType, String priority, String serviceCategory, AppUser employee, AppUser technician, TicketStatus status) {
        // Helper method to create one sample service ticket.
        ServiceTicket ticket = new ServiceTicket();
        ticket.setCustomerName(customerName);
        ticket.setCustomerPhone(phone);
        ticket.setCustomerEmail(email);
        ticket.setProductName(product);
        ticket.setProductSerialNumber("SN-" + Math.abs(product.hashCode()));
        ticket.setServiceCategory(serviceCategory);
        if ("WARRANTY".equals(serviceCategory)) {
            ticket.setWarrantyCompanyName("Brand Warranty Support");
            ticket.setWarrantyCompanyEmail("warranty-support@example.com");
            ticket.setWarrantyClaimNumber("WCL-" + Math.abs(product.hashCode()));
            ticket.setWarrantyValidUntil(LocalDate.now().plusMonths(8));
            ticket.setWarrantyCompanyNotified(true);
        }
        if ("MAINTENANCE".equals(serviceCategory)) {
            ticket.setMaintenancePlanName("Annual Maintenance Contract");
            ticket.setMaintenanceDueDate(LocalDate.now().plusDays(15));
        }
        ticket.setIssueType(issueType);
        ticket.setComplaintDetails(details);
        ticket.setPriority(priority);
        ticket.setRaisedBy(employee);
        ticket.setAssignedTechnician(technician);
        ticket.setExpectedVisitDate(LocalDate.now().plusDays(1));
        ticket.setStatus(status);
        // Sample tickets use 123456 as closing OTP so testing is easy.
        ticket.setClosureOtpHash(passwordService.hash("123456"));
        ticket.setClosureOtpGeneratedAt(LocalDate.now().atStartOfDay());
        ticket.setEmailNotificationSent(true);
        ticket.setWhatsappNotificationSent(true);
        ticket.setSmsNotificationSent(false);
        ticketRepository.save(ticket);
    }

    private void createActivity(LocalDate date, String engineer, String application, ApplicationStatus applicationStatus,
            BackupStatus backupStatus, int received, int resolved, int pending, ActivityStatus status) {
        // Helper method to create one sample daily activity record.
        DailyActivity activity = new DailyActivity();
        activity.setActivityDate(date);
        activity.setEngineerName(engineer);
        activity.setApplicationName(application);
        activity.setApplicationStatus(applicationStatus);
        activity.setServerHealthChecked(true);
        activity.setCpuUsage(42);
        activity.setRamUsage(68);
        activity.setDiskSpaceStatus("Healthy - 62% used");
        activity.setServicesChecked(true);
        activity.setDatabaseConnectivityChecked(true);
        activity.setBackupStatus(backupStatus);
        activity.setLogsChecked(true);
        activity.setErrorsFound(applicationStatus == ApplicationStatus.NOT_WORKING ? "API timeout observed" : "None");
        activity.setTicketsReceived(received);
        activity.setTicketsResolved(resolved);
        activity.setPendingTickets(pending);
        activity.setEscalatedIssues(pending > 0 ? "Shared with L2 team" : "None");
        activity.setRemarks("Routine daily support update");
        activity.setUpdatedBy(engineer);
        activity.setStatus(status);
        activityRepository.save(activity);
    }
}
