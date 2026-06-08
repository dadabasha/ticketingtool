package com.dada.hrm.controller;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class ApiExceptionHandler {
    // Converts backend errors into clear JSON so the browser can show useful messages.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException exception,
            HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        String message = exception.getReason() == null || exception.getReason().isBlank()
                ? status.getReasonPhrase()
                : exception.getReason();
        return ResponseEntity.status(status).body(errorBody(status, message, request.getRequestURI()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidJson(HttpMessageNotReadableException exception,
            HttpServletRequest request) {
        return ResponseEntity.badRequest().body(errorBody(HttpStatus.BAD_REQUEST,
                "Invalid form data. Please check date fields, numbers, and required values.",
                request.getRequestURI()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDatabaseConflict(DataIntegrityViolationException exception,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(errorBody(HttpStatus.CONFLICT,
                databaseConflictMessage(exception, request.getRequestURI()), request.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorBody(HttpStatus.INTERNAL_SERVER_ERROR,
                "Unexpected server error. Please check the entered ticket details and try again. If it repeats, contact admin with this page name: "
                        + request.getRequestURI(),
                request.getRequestURI()));
    }

    private Map<String, Object> errorBody(HttpStatus status, String message, String path) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        body.put("path", path);
        return body;
    }

    private String databaseConflictMessage(DataIntegrityViolationException exception, String path) {
        String detail = exception.getMostSpecificCause() == null ? "" : exception.getMostSpecificCause().getMessage();
        String lowerDetail = detail == null ? "" : detail.toLowerCase();
        if (lowerDetail.contains("customer_phone") || lowerDetail.contains("customers")) {
            return "Customer mobile number already exists in Customer Master. Search the customer by mobile number and use that profile, or update the existing customer instead of creating a duplicate.";
        }
        if (lowerDetail.contains("service_number") || lowerDetail.contains("service_tickets")) {
            return "Service ticket number already exists. Please try saving again. If it repeats, restart the application so the next ticket serial number can be recalculated.";
        }
        if (lowerDetail.contains("username") || lowerDetail.contains("app_users")) {
            return "Username already exists. Please choose a different username.";
        }
        if (lowerDetail.contains("product") || path.contains("/api/products")) {
            return "Product details already exist or are invalid. Check customer mobile, product name, and serial number before saving.";
        }
        return "Duplicate or invalid data found. For tickets, duplicate means same product only. Close any open ticket for the same product, or enter a different product. For customer/user screens, use the existing record instead of creating a duplicate.";
    }
}
