package com.dada.hrm.controller;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dada.hrm.dto.LoginRequest;
import com.dada.hrm.dto.PasswordChangeRequest;
import com.dada.hrm.entity.AppUser;
import com.dada.hrm.repository.AppUserRepository;
import com.dada.hrm.service.PasswordService;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final int MAX_FAILED_LOGIN_ATTEMPTS = 5;
    private static final String LOGIN_FAILURE_MESSAGE = "Invalid username or password";
    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern SYMBOL = Pattern.compile("[^A-Za-z0-9]");

    // Repository talks to the app_users table.
    // PasswordService checks plain login password against the stored hashed password.
    private final AppUserRepository userRepository;
    private final PasswordService passwordService;

    public AuthController(AppUserRepository userRepository, PasswordService passwordService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpSession session) {
        // Step 1: Find user by username. We do not reveal whether the username exists.
        AppUser user = userRepository.findByUsername(request.username()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", LOGIN_FAILURE_MESSAGE));
        }

        // Step 2: Block inactive accounts. Admin must activate them again.
        if (!user.isActive()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Account is inactive. Please contact admin to activate it."));
        }

        // Step 3: Check password. On every wrong password, increase the failure count.
        if (!passwordService.matches(request.password(), user.getPassword())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= MAX_FAILED_LOGIN_ATTEMPTS) {
                user.setActive(false);
                user.setLockedAt(LocalDateTime.now());
                userRepository.save(user);
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("message", "Account inactive after 5 wrong password attempts. Admin must activate it."));
            }
            userRepository.save(user);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", LOGIN_FAILURE_MESSAGE));
        }

        // Step 4: Old demo users may have plain passwords. Convert plain password to secure hash.
        if (!passwordService.isHashed(user.getPassword())) {
            user.setPassword(passwordService.hash(request.password()));
        }

        // Step 5: Successful login resets the failure counter and stores session details.
        user.setFailedLoginAttempts(0);
        user.setLockedAt(null);
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);
        setSession(session, user);
        return ResponseEntity.ok(userResponse(user));
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@RequestBody PasswordChangeRequest request, HttpSession session) {
        // This endpoint is used after login with a temporary password.
        // Only a logged-in user can change their own password here.
        Object userId = session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Please login first"));
        }
        AppUser user = userRepository.findById((Long) userId).orElseThrow();
        String validationMessage = validateNewPassword(request.newPassword(), request.confirmPassword());
        if (validationMessage != null) {
            return ResponseEntity.badRequest().body(Map.of("message", validationMessage));
        }
        user.setPassword(passwordService.hash(request.newPassword()));
        user.setPasswordChangeRequired(false);
        user.setActive(true);
        user.setFailedLoginAttempts(0);
        user.setLockedAt(null);
        user.setPasswordChangedAt(LocalDateTime.now());
        userRepository.save(user);
        setSession(session, user);
        return ResponseEntity.ok(userResponse(user));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpSession session) {
        // Frontend calls this endpoint after page load to know the current user and role.
        Object userId = session.getAttribute("userId");
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Not logged in"));
        }
        AppUser user = userRepository.findById((Long) userId).orElseThrow();
        if (!user.isActive()) {
            session.invalidate();
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Account inactive"));
        }
        return ResponseEntity.ok(userResponse(user));
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpSession session) {
        // Destroy the server-side session. After this, protected APIs will reject the user.
        session.invalidate();
        return Map.of("message", "Logged out");
    }

    private void setSession(HttpSession session, AppUser user) {
        // Session data stays on the server side.
        // Browser only keeps the session cookie, not the role/password directly.
        session.setAttribute("userId", user.getId());
        session.setAttribute("role", user.getRole().name());
        session.setAttribute("fullName", user.getFullName());
        session.setAttribute("menuAccess", user.getMenuAccess());
    }

    private Map<String, Object> userResponse(AppUser user) {
        // Build response manually so password is never sent to browser JSON.
        Map<String, Object> response = new HashMap<>();
        response.put("id", user.getId());
        response.put("username", user.getUsername());
        response.put("fullName", user.getFullName());
        response.put("role", user.getRole());
        response.put("menuAccess", user.getMenuAccess());
        response.put("active", user.isActive());
        response.put("failedLoginAttempts", user.getFailedLoginAttempts());
        response.put("passwordChangeRequired", user.isPasswordChangeRequired());
        return response;
    }

    private String validateNewPassword(String newPassword, String confirmPassword) {
        // Beginner explanation:
        // A strong password should not be only lowercase text.
        // This checks minimum length, uppercase letter, lowercase letter, and symbol.
        if (newPassword == null || newPassword.length() < 8) {
            return "Password must be at least 8 characters.";
        }
        if (!newPassword.equals(confirmPassword)) {
            return "New password and confirm password must match.";
        }
        if (!UPPERCASE.matcher(newPassword).find()) {
            return "Password must contain at least one uppercase letter.";
        }
        if (!LOWERCASE.matcher(newPassword).find()) {
            return "Password must contain at least one lowercase letter.";
        }
        if (!SYMBOL.matcher(newPassword).find()) {
            return "Password must contain at least one symbol.";
        }
        return null;
    }
}
