package com.dada.hrm.service;

import java.security.SecureRandom;

import org.springframework.stereotype.Service;

@Service
public class OtpService {
    // SecureRandom is stronger than normal Random and is suitable for OTP generation.
    private final SecureRandom secureRandom = new SecureRandom();

    public String generateSixDigitOtp() {
        // %06d keeps leading zeroes, so 42 becomes 000042.
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }
}
