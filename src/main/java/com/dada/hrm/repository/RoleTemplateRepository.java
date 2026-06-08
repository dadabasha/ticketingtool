package com.dada.hrm.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dada.hrm.entity.RoleTemplate;

public interface RoleTemplateRepository extends JpaRepository<RoleTemplate, Long> {
    List<RoleTemplate> findAllByOrderByCreatedAtDesc();

    Optional<RoleTemplate> findByRoleNameIgnoreCase(String roleName);
}
