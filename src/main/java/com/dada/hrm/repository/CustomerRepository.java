package com.dada.hrm.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dada.hrm.entity.Customer;

// Database access for customers table.
public interface CustomerRepository extends JpaRepository<Customer, Long> {
    Optional<Customer> findByCustomerPhone(String customerPhone);

    List<Customer> findTop100ByOrderByUpdatedAtDesc();

    List<Customer> findTop100ByCustomerNameContainingIgnoreCaseOrCustomerPhoneContainingOrderByUpdatedAtDesc(String name, String phone);

    List<Customer> findTop100ByCustomerNameContainingIgnoreCaseOrderByUpdatedAtDesc(String name);

    List<Customer> findTop100ByCustomerPhoneContainingOrderByUpdatedAtDesc(String phone);
}
