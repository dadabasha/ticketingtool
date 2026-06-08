package com.dada.hrm.dto;

// JSON body sent from the first-login password change screen.
// newPassword and confirmPassword must match before the backend updates the password.
public record PasswordChangeRequest(String newPassword, String confirmPassword) {
}
