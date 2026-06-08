package com.dada.hrm.dto;

import com.dada.hrm.entity.UserRole;

public record RoleTemplateRequest(
        String roleName,
        UserRole baseRole,
        String menuAccess,
        String description) {
}
