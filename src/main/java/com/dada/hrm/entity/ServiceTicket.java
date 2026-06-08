package com.dada.hrm.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "service_tickets")
public class ServiceTicket {
    // Every field in this class becomes a column in the service_tickets table,
    // except relationship fields like raisedBy and assignedTechnician.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Human-friendly service ticket number shown to users and customers.
    // Example: S262700001 means Service ticket, financial year 2026-27, serial 1.
    @Column(name = "service_number", unique = true, length = 30)
    private String serviceNumber;

    // Financial year starts on April 1 and ends on March 31.
    // For 01-Apr-2026 to 31-Mar-2027, this value is 2026.
    @Column(name = "financial_year")
    private Integer financialYear;

    // Serial number inside one financial year. This resets to 1 every April 1.
    @Column(name = "service_serial")
    private Integer serviceSerial;

    @Column(nullable = false, length = 120)
    private String customerName;

    @Column(nullable = false, length = 30)
    private String customerPhone;

    @Column(length = 120)
    private String customerEmail;

    // Address captured at ticket time. Customer master also stores address,
    // but keeping it here preserves the exact service-location address for this ticket.
    @Column(length = 240)
    private String customerAddress;

    @Column(nullable = false, length = 120)
    private String productName;

    @Column(length = 80)
    private String productSerialNumber;

    @Column(length = 40)
    private String serviceCategory;

    // Warranty-specific fields. These are filled only when serviceCategory = WARRANTY.
    @Column(length = 120)
    private String warrantyCompanyName;

    @Column(length = 120)
    private String warrantyCompanyEmail;

    @Column(length = 80)
    private String warrantyClaimNumber;

    private LocalDate warrantyValidUntil;

    @Column(length = 120)
    private String maintenancePlanName;

    private LocalDate maintenanceDueDate;

    @Column(nullable = false, length = 80)
    private String issueType;

    @Column(nullable = false, length = 1600)
    private String complaintDetails;

    @Column(nullable = false, length = 30)
    private String priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    // Many tickets can be raised by one employee/admin user.
    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser raisedBy;

    // Many tickets can be assigned to one technician.
    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser assignedTechnician;

    @Column(length = 1600)
    private String technicianNotes;

    @Column(length = 500)
    private String closureSummary;

    // User who closed the ticket. We keep both the relationship and text fields:
    // the relationship helps reports open the full user record, while username/role
    // remain readable even if user details change later.
    @ManyToOne(fetch = FetchType.EAGER)
    private AppUser closedBy;

    @Column(length = 80)
    private String closedByUsername;

    @Column(length = 30)
    private String closedByRole;

    // Reopen details are filled when a resolved ticket gets the same issue again.
    @Column(nullable = false)
    private int reopenCount;

    private LocalDateTime reopenedAt;

    @Column(length = 80)
    private String reopenedByUsername;

    @Column(length = 30)
    private String reopenedByRole;

    @Column(length = 800)
    private String reopenReason;

    private LocalDate expectedVisitDate;

    private LocalDateTime closedAt;

    // Number of employee follow-ups recorded because technician did not visit
    // or the ticket needed technician reassignment.
    @Column(nullable = false)
    private int followUpCount;

    // Last follow-up date/time. This helps employee quickly see the latest action.
    private LocalDateTime lastFollowUpAt;

    // Date when the system last created an automatic missed-visit follow-up.
    // This prevents the scheduler from creating the same auto follow-up many times in one day.
    private LocalDate lastAutoFollowUpDate;

    @Column
    private boolean emailNotificationSent;

    @Column(nullable = false)
    private boolean whatsappNotificationSent;

    @Column(nullable = false)
    private boolean smsNotificationSent;

    @Column(nullable = false)
    private boolean warrantyCompanyNotified;

    // We store only the OTP hash. The real OTP is sent to the customer.
    @Column(length = 255)
    private String closureOtpHash;

    private LocalDateTime closureOtpGeneratedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        // JPA runs this method automatically before inserting a new row.
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = TicketStatus.NEW;
        }
        if (priority == null || priority.isBlank()) {
            priority = "Medium";
        }
        if (serviceCategory == null || serviceCategory.isBlank()) {
            serviceCategory = "SERVICE";
        }
    }

    @PreUpdate
    void onUpdate() {
        // JPA runs this method automatically before updating an existing row.
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getServiceNumber() {
        return serviceNumber;
    }

    public void setServiceNumber(String serviceNumber) {
        this.serviceNumber = serviceNumber;
    }

    public Integer getFinancialYear() {
        return financialYear;
    }

    public void setFinancialYear(Integer financialYear) {
        this.financialYear = financialYear;
    }

    public Integer getServiceSerial() {
        return serviceSerial;
    }

    public void setServiceSerial(Integer serviceSerial) {
        this.serviceSerial = serviceSerial;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public String getCustomerAddress() {
        return customerAddress;
    }

    public void setCustomerAddress(String customerAddress) {
        this.customerAddress = customerAddress;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getProductSerialNumber() {
        return productSerialNumber;
    }

    public void setProductSerialNumber(String productSerialNumber) {
        this.productSerialNumber = productSerialNumber;
    }

    public String getServiceCategory() {
        return serviceCategory;
    }

    public void setServiceCategory(String serviceCategory) {
        this.serviceCategory = serviceCategory;
    }

    public String getWarrantyCompanyName() {
        return warrantyCompanyName;
    }

    public void setWarrantyCompanyName(String warrantyCompanyName) {
        this.warrantyCompanyName = warrantyCompanyName;
    }

    public String getWarrantyCompanyEmail() {
        return warrantyCompanyEmail;
    }

    public void setWarrantyCompanyEmail(String warrantyCompanyEmail) {
        this.warrantyCompanyEmail = warrantyCompanyEmail;
    }

    public String getWarrantyClaimNumber() {
        return warrantyClaimNumber;
    }

    public void setWarrantyClaimNumber(String warrantyClaimNumber) {
        this.warrantyClaimNumber = warrantyClaimNumber;
    }

    public LocalDate getWarrantyValidUntil() {
        return warrantyValidUntil;
    }

    public void setWarrantyValidUntil(LocalDate warrantyValidUntil) {
        this.warrantyValidUntil = warrantyValidUntil;
    }

    public String getMaintenancePlanName() {
        return maintenancePlanName;
    }

    public void setMaintenancePlanName(String maintenancePlanName) {
        this.maintenancePlanName = maintenancePlanName;
    }

    public LocalDate getMaintenanceDueDate() {
        return maintenanceDueDate;
    }

    public void setMaintenanceDueDate(LocalDate maintenanceDueDate) {
        this.maintenanceDueDate = maintenanceDueDate;
    }

    public String getIssueType() {
        return issueType;
    }

    public void setIssueType(String issueType) {
        this.issueType = issueType;
    }

    public String getComplaintDetails() {
        return complaintDetails;
    }

    public void setComplaintDetails(String complaintDetails) {
        this.complaintDetails = complaintDetails;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }

    public AppUser getRaisedBy() {
        return raisedBy;
    }

    public void setRaisedBy(AppUser raisedBy) {
        this.raisedBy = raisedBy;
    }

    public AppUser getAssignedTechnician() {
        return assignedTechnician;
    }

    public void setAssignedTechnician(AppUser assignedTechnician) {
        this.assignedTechnician = assignedTechnician;
    }

    public String getTechnicianNotes() {
        return technicianNotes;
    }

    public void setTechnicianNotes(String technicianNotes) {
        this.technicianNotes = technicianNotes;
    }

    public String getClosureSummary() {
        return closureSummary;
    }

    public void setClosureSummary(String closureSummary) {
        this.closureSummary = closureSummary;
    }

    public AppUser getClosedBy() {
        return closedBy;
    }

    public void setClosedBy(AppUser closedBy) {
        this.closedBy = closedBy;
    }

    public String getClosedByUsername() {
        return closedByUsername;
    }

    public void setClosedByUsername(String closedByUsername) {
        this.closedByUsername = closedByUsername;
    }

    public String getClosedByRole() {
        return closedByRole;
    }

    public void setClosedByRole(String closedByRole) {
        this.closedByRole = closedByRole;
    }

    public int getReopenCount() {
        return reopenCount;
    }

    public void setReopenCount(int reopenCount) {
        this.reopenCount = reopenCount;
    }

    public LocalDateTime getReopenedAt() {
        return reopenedAt;
    }

    public void setReopenedAt(LocalDateTime reopenedAt) {
        this.reopenedAt = reopenedAt;
    }

    public String getReopenedByUsername() {
        return reopenedByUsername;
    }

    public void setReopenedByUsername(String reopenedByUsername) {
        this.reopenedByUsername = reopenedByUsername;
    }

    public String getReopenedByRole() {
        return reopenedByRole;
    }

    public void setReopenedByRole(String reopenedByRole) {
        this.reopenedByRole = reopenedByRole;
    }

    public String getReopenReason() {
        return reopenReason;
    }

    public void setReopenReason(String reopenReason) {
        this.reopenReason = reopenReason;
    }

    public LocalDate getExpectedVisitDate() {
        return expectedVisitDate;
    }

    public void setExpectedVisitDate(LocalDate expectedVisitDate) {
        this.expectedVisitDate = expectedVisitDate;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(LocalDateTime closedAt) {
        this.closedAt = closedAt;
    }

    public int getFollowUpCount() {
        return followUpCount;
    }

    public void setFollowUpCount(int followUpCount) {
        this.followUpCount = followUpCount;
    }

    public LocalDateTime getLastFollowUpAt() {
        return lastFollowUpAt;
    }

    public void setLastFollowUpAt(LocalDateTime lastFollowUpAt) {
        this.lastFollowUpAt = lastFollowUpAt;
    }

    public LocalDate getLastAutoFollowUpDate() {
        return lastAutoFollowUpDate;
    }

    public void setLastAutoFollowUpDate(LocalDate lastAutoFollowUpDate) {
        this.lastAutoFollowUpDate = lastAutoFollowUpDate;
    }

    public boolean isEmailNotificationSent() {
        return emailNotificationSent;
    }

    public void setEmailNotificationSent(boolean emailNotificationSent) {
        this.emailNotificationSent = emailNotificationSent;
    }

    public boolean isWhatsappNotificationSent() {
        return whatsappNotificationSent;
    }

    public void setWhatsappNotificationSent(boolean whatsappNotificationSent) {
        this.whatsappNotificationSent = whatsappNotificationSent;
    }

    public boolean isSmsNotificationSent() {
        return smsNotificationSent;
    }

    public void setSmsNotificationSent(boolean smsNotificationSent) {
        this.smsNotificationSent = smsNotificationSent;
    }

    public boolean isWarrantyCompanyNotified() {
        return warrantyCompanyNotified;
    }

    public void setWarrantyCompanyNotified(boolean warrantyCompanyNotified) {
        this.warrantyCompanyNotified = warrantyCompanyNotified;
    }

    public void setClosureOtpHash(String closureOtpHash) {
        this.closureOtpHash = closureOtpHash;
    }

    public void setClosureOtpGeneratedAt(LocalDateTime closureOtpGeneratedAt) {
        this.closureOtpGeneratedAt = closureOtpGeneratedAt;
    }

    public boolean hasClosureOtp() {
        // Helper method used by the service before allowing ticket closure.
        return closureOtpHash != null && !closureOtpHash.isBlank();
    }

    public String closureOtpHashForVerification() {
        return closureOtpHash;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
