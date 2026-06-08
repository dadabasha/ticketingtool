package com.dada.hrm.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dada.hrm.entity.ProductRegistration;

// Database access for product_registrations table.
public interface ProductRegistrationRepository extends JpaRepository<ProductRegistration, Long> {
    // Show products with earliest maintenance due date first.
    List<ProductRegistration> findTop80ByOrderByMaintenanceDueDateAscCreatedAtDesc();

    // Used by Raise Ticket product dropdown after customer is selected.
    List<ProductRegistration> findByCustomerPhoneOrderByCreatedAtDesc(String customerPhone);

    // Used before creating a product from a ticket, so duplicate serial rows are avoided.
    Optional<ProductRegistration> findFirstByCustomerPhoneAndProductSerialNumberIgnoreCase(String customerPhone,
            String productSerialNumber);

    // Fallback duplicate check when product serial number is not available.
    Optional<ProductRegistration> findFirstByCustomerPhoneAndProductNameIgnoreCase(String customerPhone,
            String productName);
}
