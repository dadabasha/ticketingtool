package com.dada.hrm.service;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.dada.hrm.entity.UserRole;

import jakarta.servlet.http.HttpSession;

@Service
public class SessionAccessService {
    public void requireAdmin(HttpSession session) {
        // Shortcut method for endpoints where only ADMIN is allowed.
        requireRole(session, UserRole.ADMIN);
    }

    public void requireRole(HttpSession session, UserRole... allowedRoles) {
        // Role was stored in session during login.
        // If the current role is not in allowedRoles, Spring returns HTTP 403.
        Object role = session.getAttribute("role");
        boolean allowed = Arrays.stream(allowedRoles).anyMatch(allowedRole -> allowedRole.name().equals(role));
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    public void requireMenu(HttpSession session, String menuCode) {
        Object access = session.getAttribute("menuAccess");
        Set<String> menus = access == null ? Set.of() : Arrays.stream(access.toString().split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .collect(Collectors.toSet());
        if (!menus.contains(menuCode)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Menu access denied");
        }
    }

    public void requireAnyMenu(HttpSession session, String... menuCodes) {
        Object access = session.getAttribute("menuAccess");
        Set<String> menus = access == null ? Set.of() : Arrays.stream(access.toString().split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .collect(Collectors.toSet());
        boolean allowed = Arrays.stream(menuCodes).anyMatch(menus::contains);
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Menu access denied");
        }
    }

    public void requireRoleAndMenu(HttpSession session, String menuCode, UserRole... allowedRoles) {
        requireRole(session, allowedRoles);
        requireMenu(session, menuCode);
    }

    public void requireRoleAndAnyMenu(HttpSession session, UserRole[] allowedRoles, String... menuCodes) {
        requireRole(session, allowedRoles);
        requireAnyMenu(session, menuCodes);
    }

    public Long currentUserId(HttpSession session) {
        // The session stores only user id. We load full user details from database when needed.
        Object userId = session.getAttribute("userId");
        if (userId instanceof Long id) {
            return id;
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
    }
}
