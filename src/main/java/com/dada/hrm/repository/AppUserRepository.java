package com.dada.hrm.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dada.hrm.entity.AppUser;
import com.dada.hrm.entity.UserRole;

// Repository means "database access object".
// Spring Data JPA automatically creates SQL queries from these method names.
public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    // Used during login.
    Optional<AppUser> findByUsername(String username);

    // Admin autocomplete: search by username while modifying access or inactive status.
    List<AppUser> findTop20ByUsernameContainingIgnoreCaseOrderByUsernameAsc(String username);

    // Admin selects one exact username and sees only that user's information.
    Optional<AppUser> findByUsernameIgnoreCase(String username);

    // Used when fetching users of one role.
    List<AppUser> findByRoleOrderByFullName(UserRole role);

    // Used when fetching technician users for ticket assignment.
    List<AppUser> findByRoleInOrderByFullName(List<UserRole> roles);
}
