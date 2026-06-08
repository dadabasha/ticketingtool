package com.dada.hrm.controller;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.dada.hrm.entity.ProductRegistration;
import com.dada.hrm.entity.UserRole;
import com.dada.hrm.repository.ProductRegistrationRepository;
import com.dada.hrm.service.SessionAccessService;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/products")
public class ProductRegistrationController {
    // Product registrations are uploaded from sales-team CSV files.
    // Employees use these records to create maintenance tickets.
    private final ProductRegistrationRepository productRepository;
    private final SessionAccessService sessionAccessService;

    public ProductRegistrationController(ProductRegistrationRepository productRepository,
            SessionAccessService sessionAccessService) {
        this.productRepository = productRepository;
        this.sessionAccessService = sessionAccessService;
    }

    @GetMapping
    public List<ProductRegistration> list(HttpSession session) {
        // Technicians cannot access sales product upload/list feature.
        sessionAccessService.requireRoleAndMenu(session, "PRODUCT_UPLOAD", UserRole.ADMIN, UserRole.EMPLOYEE);
        return productRepository.findTop80ByOrderByMaintenanceDueDateAscCreatedAtDesc();
    }

    @GetMapping("/customer")
    public List<ProductRegistration> listForCustomer(@RequestParam String phone, HttpSession session) {
        // Raise Ticket screen calls this after customer mobile is selected.
        // It returns all known company products for that customer.
        sessionAccessService.requireRole(session, UserRole.ADMIN, UserRole.EMPLOYEE);
        sessionAccessService.requireAnyMenu(session, "TICKETS", "CUSTOMERS", "PRODUCT_UPLOAD");
        return productRepository.findByCustomerPhoneOrderByCreatedAtDesc(phone);
    }

    @PostMapping("/upload")
    public List<ProductRegistration> upload(@RequestParam("file") MultipartFile file, HttpSession session) {
        // MultipartFile represents the uploaded CSV file from the browser form.
        sessionAccessService.requireRoleAndMenu(session, "PRODUCT_UPLOAD", UserRole.ADMIN, UserRole.EMPLOYEE);
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a CSV file from the sales team");
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            List<ProductRegistration> products = new ArrayList<>();
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                // Skip blank rows so empty Excel lines do not break the import.
                if (line.isBlank()) {
                    continue;
                }
                // The first row can be a header:
                // customerName,customerPhone,customerEmail,productName,serial,purchaseDate,warrantyUntil,maintenanceDue,reference
                if (firstLine && line.toLowerCase().contains("customer")) {
                    firstLine = false;
                    continue;
                }
                firstLine = false;
                String[] columns = line.split(",", -1);
                if (columns.length < 4) {
                    continue;
                }
                // Create one database object for each CSV row.
                ProductRegistration product = new ProductRegistration();
                product.setCustomerName(required(columns[0], "Customer name"));
                product.setCustomerPhone(required(columns[1], "Customer phone"));
                product.setCustomerEmail(valueAt(columns, 2));
                product.setProductName(required(valueAt(columns, 3), "Product name"));
                product.setProductSerialNumber(valueAt(columns, 4));
                product.setPurchaseDate(dateAt(columns, 5));
                product.setWarrantyValidUntil(dateAt(columns, 6));
                product.setMaintenanceDueDate(dateAt(columns, 7));
                product.setSalesTeamReference(valueAt(columns, 8));
                products.add(product);
            }
            return productRepository.saveAll(products);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Could not read CSV. Use yyyy-MM-dd for dates.", exception);
        }
    }

    private String valueAt(String[] columns, int index) {
        if (index >= columns.length || columns[index] == null || columns[index].isBlank()) {
            return null;
        }
        return columns[index].trim();
    }

    private LocalDate dateAt(String[] columns, int index) {
        String value = valueAt(columns, index);
        // Dates must be yyyy-MM-dd, for example 2026-06-12.
        return value == null ? null : LocalDate.parse(value);
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required in CSV");
        }
        return value.trim();
    }
}
