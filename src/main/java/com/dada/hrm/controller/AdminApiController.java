package com.dada.hrm.controller;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.dada.hrm.dto.RoleTemplateRequest;
import com.dada.hrm.dto.UserRequest;
import com.dada.hrm.entity.AppUser;
import com.dada.hrm.entity.RoleTemplate;
import com.dada.hrm.entity.UserRole;
import com.dada.hrm.repository.AppUserRepository;
import com.dada.hrm.repository.RoleTemplateRepository;
import com.dada.hrm.service.PasswordService;
import com.dada.hrm.service.SessionAccessService;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/admin/users")
public class AdminApiController {
    private static final String TEMPORARY_PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#$%";
    private static final int TEMPORARY_PASSWORD_LENGTH = 10;
    private static final String DEFAULT_ADMIN_MENUS = "DASHBOARD,TICKETS,CLOSE_TICKET,USER_MANAGEMENT,REPORTS,REPORT_ALL_TICKETS,REPORT_CATEGORY,PRODUCT_UPLOAD,ROLE_MASTER,CUSTOMERS,ADD_TECHNICIANS,EDIT_HISTORY";
    private static final String DEFAULT_EMPLOYEE_MENUS = "DASHBOARD,TICKETS,CLOSE_TICKET,REPORTS,REPORT_ALL_TICKETS,REPORT_CATEGORY,PRODUCT_UPLOAD,CUSTOMERS";
    private static final String DEFAULT_TECHNICIAN_MENUS = "DASHBOARD,CLOSE_TICKET,TRACKING";
    // This controller is only for admin user-management screens.
    private final AppUserRepository userRepository;
    private final RoleTemplateRepository roleTemplateRepository;
    private final PasswordService passwordService;
    private final SessionAccessService sessionAccessService;
    private final SecureRandom secureRandom = new SecureRandom();

    public AdminApiController(AppUserRepository userRepository, RoleTemplateRepository roleTemplateRepository,
            PasswordService passwordService,
            SessionAccessService sessionAccessService) {
        this.userRepository = userRepository;
        this.roleTemplateRepository = roleTemplateRepository;
        this.passwordService = passwordService;
        this.sessionAccessService = sessionAccessService;
    }

    @GetMapping
    public List<AppUser> listUsers(HttpSession session) {
        // Only admin can see all users.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        return userRepository.findAll();
    }

    @GetMapping("/search")
    public List<AppUser> searchUsers(@RequestParam String username, HttpSession session) {
        // Used by admin screens for username autocomplete.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        if (username == null || username.isBlank()) {
            return List.of();
        }
        return userRepository.findTop20ByUsernameContainingIgnoreCaseOrderByUsernameAsc(username.trim());
    }

    @GetMapping("/by-username")
    public AppUser getByUsername(@RequestParam String username, HttpSession session) {
        // Shows only the selected user's information in Modify Access / Make Inactive.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        return userRepository.findByUsernameIgnoreCase(username.trim()).orElseThrow();
    }

    @GetMapping("/technicians")
    public List<AppUser> technicians(HttpSession session) {
        // Employees need this list while assigning a service ticket.
        // Technicians do not need this endpoint.
        sessionAccessService.requireRole(session, UserRole.ADMIN, UserRole.EMPLOYEE);
        return userRepository.findByRoleInOrderByFullName(List.of(UserRole.TECHNICIAN));
    }

    @GetMapping("/technician-master")
    public List<AppUser> technicianMaster(@RequestParam(required = false) String search, HttpSession session) {
        // Add Technicians screen: admin can search only technician users.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "ADD_TECHNICIANS");
        List<AppUser> technicians = userRepository.findByRoleOrderByFullName(UserRole.TECHNICIAN);
        if (search == null || search.isBlank()) {
            return technicians;
        }
        String text = search.trim().toLowerCase();
        return technicians.stream()
                .filter(user -> contains(user.getFullName(), text)
                        || contains(user.getUsername(), text)
                        || contains(user.getEmail(), text)
                        || contains(user.getMobileNumber(), text)
                        || contains(user.getTechnicianCity(), text)
                        || contains(user.getTechnicianSkillCategory(), text)
                        || contains(user.getTechnicianIdProofNumber(), text))
                .toList();
    }

    @PostMapping
    public Map<String, Object> createUser(@RequestBody UserRequest request, HttpSession session) {
        // Admin creates employee, technician, or another admin from the dashboard.
        sessionAccessService.requireAdmin(session);
        if (request.role() == UserRole.TECHNICIAN && Boolean.FALSE.equals(request.active())) {
            sessionAccessService.requireMenu(session, "ADD_TECHNICIANS");
        } else {
            sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        }
        AppUser user = new AppUser();
        String temporaryPassword = generateTemporaryPassword();
        user.setUsername(request.username());
        // New users start with a random temporary password.
        // We return it once to the admin, but save only the secure hash.
        user.setPassword(passwordService.hash(temporaryPassword));
        user.setFullName(request.fullName());
        user.setEmail(request.email());
        user.setMobileNumber(request.mobileNumber());
        user.setRole(request.role());
        user.setActive(request.active() == null || request.active());
        user.setMenuAccess(user.getRole() == UserRole.TECHNICIAN && !user.isActive()
                ? ""
                : menuAccessOrDefault(request.menuAccess(), request.role()));
        applyTechnicianBioData(user, request);
        user.setFailedLoginAttempts(0);
        user.setPasswordChangeRequired(true);
        user.setPasswordChangedAt(null);
        user.setLockedAt(user.isActive() ? null : LocalDateTime.now());
        return userWithTemporaryPassword(userRepository.save(user), temporaryPassword);
    }

    @PutMapping("/technician-master/{id}")
    public AppUser updateTechnician(@PathVariable Long id, @RequestBody UserRequest request, HttpSession session) {
        // Add Technicians screen edits only technician profile information.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "ADD_TECHNICIANS");
        AppUser user = userRepository.findById(id).orElseThrow();
        if (user.getRole() != UserRole.TECHNICIAN) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Selected user is not a technician");
        }
        String username = required(request.username(), "Username");
        userRepository.findByUsernameIgnoreCase(username).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Username already exists");
            }
        });
        user.setUsername(username);
        user.setFullName(required(request.fullName(), "Full name"));
        user.setEmail(request.email());
        user.setMobileNumber(request.mobileNumber());
        user.setRole(UserRole.TECHNICIAN);
        applyTechnicianBioData(user, request);
        boolean active = request.active() == null || request.active();
        user.setActive(active);
        user.setMenuAccess(active ? menuAccessOrDefault(request.menuAccess(), UserRole.TECHNICIAN) : "");
        user.setLockedAt(active ? null : LocalDateTime.now());
        if (active) {
            user.setFailedLoginAttempts(0);
        }
        return userRepository.save(user);
    }

    @DeleteMapping("/technician-master/{id}")
    public void deleteTechnician(@PathVariable Long id, HttpSession session) {
        // Technician master delete. If the technician is already linked to old tickets,
        // the database may reject the delete; then admin should make it inactive instead.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "ADD_TECHNICIANS");
        AppUser user = userRepository.findById(id).orElseThrow();
        if (user.getRole() != UserRole.TECHNICIAN) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Selected user is not a technician");
        }
        userRepository.delete(user);
    }

    @PutMapping("/{id}/access")
    public AppUser updateMenuAccess(@PathVariable Long id, @RequestBody UserRequest request, HttpSession session) {
        // Admin can change menu access after user creation.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        AppUser user = userRepository.findById(id).orElseThrow();
        if (request.role() != null) {
            user.setRole(request.role());
        }
        // For existing users, admin may intentionally remove one or more menu
        // permissions.
        // So we save the requested access exactly, even when it is blank.
        if (request.menuAccess() == null) {
            user.setMenuAccess(menuAccessOrDefault(null, user.getRole()));
        } else {
            user.setMenuAccess(request.menuAccess());
        }
        return userRepository.save(user);
    }

    @PostMapping("/{id}/activate")
    public AppUser activateUser(@PathVariable Long id, HttpSession session) {
        // Admin uses this after a user is locked/inactive because of 5 wrong passwords.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        AppUser user = userRepository.findById(id).orElseThrow();
        user.setActive(true);
        user.setFailedLoginAttempts(0);
        user.setLockedAt(null);
        return userRepository.save(user);
    }

    @PostMapping("/{id}/deactivate")
    public AppUser deactivateUser(@PathVariable Long id, HttpSession session) {
        // Admin can manually make a user inactive.
        // Inactive users cannot login until admin activates them again.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        AppUser user = userRepository.findById(id).orElseThrow();
        user.setActive(false);
        user.setLockedAt(LocalDateTime.now());
        return userRepository.save(user);
    }

    @PostMapping("/{id}/reset-password")
    public Map<String, Object> resetPassword(@PathVariable Long id, HttpSession session) {
        // Admin-only password reset.
        // It sets a random temporary password and forces password change on next login.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        AppUser user = userRepository.findById(id).orElseThrow();
        String temporaryPassword = generateTemporaryPassword();
        user.setPassword(passwordService.hash(temporaryPassword));
        user.setActive(true);
        user.setFailedLoginAttempts(0);
        user.setLockedAt(null);
        user.setPasswordChangeRequired(true);
        user.setPasswordChangedAt(LocalDateTime.now());
        return userWithTemporaryPassword(userRepository.save(user), temporaryPassword);
    }

    @GetMapping("/roles")
    public List<String> roles(HttpSession session) {
        // Role master: frontend uses this to show available role values.
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "USER_MANAGEMENT");
        return List.of(UserRole.ADMIN.name(), UserRole.EMPLOYEE.name(), UserRole.TECHNICIAN.name());
    }

    @GetMapping("/role-templates")
    public List<RoleTemplate> roleTemplates(HttpSession session) {
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "ROLE_MASTER");
        return roleTemplateRepository.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/role-templates")
    public RoleTemplate createRoleTemplate(@RequestBody RoleTemplateRequest request, HttpSession session) {
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "ROLE_MASTER");
        String roleName = required(request.roleName(), "Role name");
        if (roleTemplateRepository.findByRoleNameIgnoreCase(roleName).isPresent()) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Role name already exists");
        }
        RoleTemplate roleTemplate = new RoleTemplate();
        roleTemplate.setRoleName(roleName);
        roleTemplate.setBaseRole(request.baseRole() == null ? UserRole.EMPLOYEE : request.baseRole());
        roleTemplate.setMenuAccess(menuAccessOrDefault(request.menuAccess(), roleTemplate.getBaseRole()));
        roleTemplate.setDescription(request.description());
        roleTemplate.setActive(true);
        return roleTemplateRepository.save(roleTemplate);
    }

    private String menuAccessOrDefault(String requestedAccess, UserRole role) {
        if (requestedAccess != null && !requestedAccess.isBlank()) {
            return requestedAccess;
        }
        if (role == UserRole.ADMIN) {
            return DEFAULT_ADMIN_MENUS;
        }
        if (role == UserRole.TECHNICIAN) {
            return DEFAULT_TECHNICIAN_MENUS;
        }
        return DEFAULT_EMPLOYEE_MENUS;
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, field + " is required");
        }
        return value.trim();
    }

    private boolean contains(String value, String search) {
        return value != null && value.toLowerCase().contains(search);
    }

    private String generateTemporaryPassword() {
        // Generate a password that already satisfies first-login password rules:
        // uppercase, lowercase, symbol, and more than 8 characters.
        StringBuilder password = new StringBuilder();
        password.append(randomFrom("ABCDEFGHJKLMNPQRSTUVWXYZ"));
        password.append(randomFrom("abcdefghijkmnopqrstuvwxyz"));
        password.append(randomFrom("@#$%"));
        while (password.length() < TEMPORARY_PASSWORD_LENGTH) {
            password.append(randomFrom(TEMPORARY_PASSWORD_CHARS));
        }
        return shuffle(password.toString());
    }

    private char randomFrom(String chars) {
        return chars.charAt(secureRandom.nextInt(chars.length()));
    }

    private String shuffle(String value) {
        char[] chars = value.toCharArray();
        for (int index = chars.length - 1; index > 0; index--) {
            int swapIndex = secureRandom.nextInt(index + 1);
            char temp = chars[index];
            chars[index] = chars[swapIndex];
            chars[swapIndex] = temp;
        }
        return new String(chars);
    }

    private Map<String, Object> userWithTemporaryPassword(AppUser user, String temporaryPassword) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("user", user);
        response.put("temporaryPassword", temporaryPassword);
        response.put("message", "Temporary password generated. Share it securely with the user.");
        return response;
    }

    private void applyTechnicianBioData(AppUser user, UserRequest request) {
        if (user.getRole() != UserRole.TECHNICIAN) {
            return;
        }
        user.setTechnicianAddress(request.technicianAddress());
        user.setTechnicianCity(request.technicianCity());
        user.setTechnicianPincode(request.technicianPincode());
        user.setTechnicianSkillCategory(request.technicianSkillCategory());
        user.setTechnicianExperienceYears(request.technicianExperienceYears());
        user.setTechnicianIdProofType(request.technicianIdProofType());
        user.setTechnicianIdProofNumber(request.technicianIdProofNumber());
        user.setTechnicianJoiningDate(request.technicianJoiningDate());
        user.setTechnicianAvailabilityStatus(request.technicianAvailabilityStatus());
        user.setTechnicianNotes(request.technicianNotes());
    }
}
