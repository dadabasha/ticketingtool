package com.dada.hrm.entity;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "app_users")
public class AppUser {
    // Primary key. MySQL auto-generates this value.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Username must be unique because login searches by username.
    @Column(nullable = false, unique = true, length = 80)
    private String username;

    // This stores the hashed password, not the plain password typed by the user.
    @Column(nullable = false, length = 255)
    private String password;

    @Column(nullable = false, length = 120)
    private String fullName;

    @Column(length = 120)
    private String email;

    // Mobile number is useful when technician needs to call the employee/admin
    // who raised a service ticket.
    @Column(length = 30)
    private String mobileNumber;

    @Column(name = "technician_address", length = 255)
    private String technicianAddress;

    @Column(name = "technician_city", length = 80)
    private String technicianCity;

    @Column(name = "technician_pincode", length = 20)
    private String technicianPincode;

    @Column(name = "technician_skill_category", length = 120)
    private String technicianSkillCategory;

    @Column(name = "technician_experience_years")
    private Integer technicianExperienceYears;

    @Column(name = "technician_id_proof_type", length = 80)
    private String technicianIdProofType;

    @Column(name = "technician_id_proof_number", length = 80)
    private String technicianIdProofNumber;

    @Column(name = "technician_joining_date", length = 20)
    private String technicianJoiningDate;

    @Column(name = "technician_availability_status", length = 40)
    private String technicianAvailabilityStatus;

    @Column(name = "technician_notes", length = 1000)
    private String technicianNotes;

    // Role decides what screens and APIs the user can access.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    // Comma-separated menu codes given by admin, for example:
    // DASHBOARD,CUSTOMERS,TICKETS,TRACKING,REPORTS,MASTERS,GRAPHICAL_REPORTS
    @Column(length = 500)
    private String menuAccess;

    // Active means the user is allowed to login.
    // If the user enters a wrong password 5 times, the app changes this to false.
    @Column(name = "active")
    private Boolean active = true;

    // Counts wrong password attempts. A successful login resets this value to 0.
    @Column(name = "failed_login_attempts")
    private Integer failedLoginAttempts = 0;

    // true means the user logged in with a temporary password and must set a new password.
    @Column(name = "password_change_required")
    private Boolean passwordChangeRequired = false;

    // Date/time when account was locked by wrong password attempts.
    @Column(name = "locked_at")
    private LocalDateTime lockedAt;

    // Date/time of last successful login, useful for audit/security tracking.
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    // Date/time when user last changed password.
    @Column(name = "password_changed_at")
    private LocalDateTime passwordChangedAt;

    @PrePersist
    void setDefaultSecurityValues() {
        // This runs before a new row is inserted into app_users.
        // It protects us if a programmer forgets to set these security fields manually.
        if (active == null) {
            active = true;
        }
        if (failedLoginAttempts == null) {
            failedLoginAttempts = 0;
        }
        if (passwordChangeRequired == null) {
            passwordChangeRequired = false;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    @JsonIgnore
    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMobileNumber() {
        return mobileNumber;
    }

    public void setMobileNumber(String mobileNumber) {
        this.mobileNumber = mobileNumber;
    }

    public String getTechnicianAddress() {
        return technicianAddress;
    }

    public void setTechnicianAddress(String technicianAddress) {
        this.technicianAddress = technicianAddress;
    }

    public String getTechnicianCity() {
        return technicianCity;
    }

    public void setTechnicianCity(String technicianCity) {
        this.technicianCity = technicianCity;
    }

    public String getTechnicianPincode() {
        return technicianPincode;
    }

    public void setTechnicianPincode(String technicianPincode) {
        this.technicianPincode = technicianPincode;
    }

    public String getTechnicianSkillCategory() {
        return technicianSkillCategory;
    }

    public void setTechnicianSkillCategory(String technicianSkillCategory) {
        this.technicianSkillCategory = technicianSkillCategory;
    }

    public Integer getTechnicianExperienceYears() {
        return technicianExperienceYears;
    }

    public void setTechnicianExperienceYears(Integer technicianExperienceYears) {
        this.technicianExperienceYears = technicianExperienceYears;
    }

    public String getTechnicianIdProofType() {
        return technicianIdProofType;
    }

    public void setTechnicianIdProofType(String technicianIdProofType) {
        this.technicianIdProofType = technicianIdProofType;
    }

    public String getTechnicianIdProofNumber() {
        return technicianIdProofNumber;
    }

    public void setTechnicianIdProofNumber(String technicianIdProofNumber) {
        this.technicianIdProofNumber = technicianIdProofNumber;
    }

    public String getTechnicianJoiningDate() {
        return technicianJoiningDate;
    }

    public void setTechnicianJoiningDate(String technicianJoiningDate) {
        this.technicianJoiningDate = technicianJoiningDate;
    }

    public String getTechnicianAvailabilityStatus() {
        return technicianAvailabilityStatus;
    }

    public void setTechnicianAvailabilityStatus(String technicianAvailabilityStatus) {
        this.technicianAvailabilityStatus = technicianAvailabilityStatus;
    }

    public String getTechnicianNotes() {
        return technicianNotes;
    }

    public void setTechnicianNotes(String technicianNotes) {
        this.technicianNotes = technicianNotes;
    }

    public UserRole getRole() {
        return role;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }

    public String getMenuAccess() {
        return menuAccess;
    }

    public void setMenuAccess(String menuAccess) {
        this.menuAccess = menuAccess;
    }

    public boolean isActive() {
        // Old database rows may have null because the field was added later.
        // Treat null as active so existing valid users are not accidentally blocked.
        return active == null || active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts == null ? 0 : failedLoginAttempts;
    }

    public void setFailedLoginAttempts(Integer failedLoginAttempts) {
        this.failedLoginAttempts = failedLoginAttempts;
    }

    public boolean isPasswordChangeRequired() {
        return passwordChangeRequired != null && passwordChangeRequired;
    }

    public void setPasswordChangeRequired(Boolean passwordChangeRequired) {
        this.passwordChangeRequired = passwordChangeRequired;
    }

    public LocalDateTime getLockedAt() {
        return lockedAt;
    }

    public void setLockedAt(LocalDateTime lockedAt) {
        this.lockedAt = lockedAt;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public LocalDateTime getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public void setPasswordChangedAt(LocalDateTime passwordChangedAt) {
        this.passwordChangedAt = passwordChangedAt;
    }
}
