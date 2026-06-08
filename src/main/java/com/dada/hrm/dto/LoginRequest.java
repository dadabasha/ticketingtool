package com.dada.hrm.dto;

// JSON body for login request:
// { "username": "...", "password": "..." }
public record LoginRequest(String username, String password) {
}
