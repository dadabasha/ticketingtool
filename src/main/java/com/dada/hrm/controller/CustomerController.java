package com.dada.hrm.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.dada.hrm.dto.CustomerRequest;
import com.dada.hrm.entity.Customer;
import com.dada.hrm.entity.UserRole;
import com.dada.hrm.repository.CustomerRepository;
import com.dada.hrm.service.SessionAccessService;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {
    private final CustomerRepository customerRepository;
    private final SessionAccessService sessionAccessService;

    public CustomerController(CustomerRepository customerRepository, SessionAccessService sessionAccessService) {
        this.customerRepository = customerRepository;
        this.sessionAccessService = sessionAccessService;
    }

    @GetMapping
    public List<Customer> list(@RequestParam(required = false) String search,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String mobile,
            HttpSession session) {
        // Customer master is visible to admin and employee.
        sessionAccessService.requireRoleAndMenu(session, "CUSTOMERS", UserRole.ADMIN, UserRole.EMPLOYEE);
        if (name != null && !name.isBlank()) {
            return customerRepository.findTop100ByCustomerNameContainingIgnoreCaseOrderByUpdatedAtDesc(name.trim());
        }
        if (mobile != null && !mobile.isBlank()) {
            return customerRepository.findTop100ByCustomerPhoneContainingOrderByUpdatedAtDesc(mobile.trim());
        }
        if (search != null && !search.isBlank()) {
            return customerRepository.findTop100ByCustomerNameContainingIgnoreCaseOrCustomerPhoneContainingOrderByUpdatedAtDesc(
                    search.trim(), search.trim());
        }
        return customerRepository.findTop100ByOrderByUpdatedAtDesc();
    }

    @PostMapping
    public Customer create(@RequestBody CustomerRequest request, HttpSession session) {
        sessionAccessService.requireRoleAndMenu(session, "CUSTOMERS", UserRole.ADMIN, UserRole.EMPLOYEE);
        if (customerRepository.findByCustomerPhone(required(request.customerPhone(), "Customer phone")).isPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Customer phone already exists");
        }
        Customer customer = new Customer();
        applyRequest(customer, request);
        return customerRepository.save(customer);
    }

    @PutMapping("/{id}")
    public Customer update(@PathVariable Long id, @RequestBody CustomerRequest request, HttpSession session) {
        sessionAccessService.requireRoleAndMenu(session, "CUSTOMERS", UserRole.ADMIN, UserRole.EMPLOYEE);
        Customer customer = customerRepository.findById(id).orElseThrow();
        applyRequest(customer, request);
        return customerRepository.save(customer);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id, HttpSession session) {
        sessionAccessService.requireAdmin(session);
        sessionAccessService.requireMenu(session, "CUSTOMERS");
        customerRepository.deleteById(id);
    }

    private void applyRequest(Customer customer, CustomerRequest request) {
        customer.setCustomerName(required(request.customerName(), "Customer name"));
        customer.setCustomerPhone(required(request.customerPhone(), "Customer phone"));
        customer.setCustomerEmail(request.customerEmail());
        customer.setAlternatePhone(request.alternatePhone());
        customer.setAddressLine(request.addressLine());
        customer.setCity(request.city());
        customer.setPincode(request.pincode());
        customer.setCustomerType(valueOrDefault(request.customerType(), "Retail"));
        customer.setCustomerSource(valueOrDefault(request.customerSource(), "Manual Entry"));
        customer.setCustomerStatus(valueOrDefault(request.customerStatus(), "Active"));
        customer.setLatestProductName(request.latestProductName());
        customer.setLatestProductSerialNumber(request.latestProductSerialNumber());
        customer.setNotes(request.notes());
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return value.trim();
    }

    private String valueOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }
}
