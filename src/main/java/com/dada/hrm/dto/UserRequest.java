package com.dada.hrm.dto;

import com.dada.hrm.entity.UserRole;

// JSON body sent by admin when creating a new user.
public record UserRequest(String username, String password, String fullName, String email, String mobileNumber,
        UserRole role, String menuAccess, Boolean active,
        String technicianAddress,
        String technicianCity,
        String technicianPincode,
        String technicianSkillCategory,
        Integer technicianExperienceYears,
        String technicianIdProofType,
        String technicianIdProofNumber,
        String technicianJoiningDate,
        String technicianAvailabilityStatus,
        String technicianNotes) {
}
