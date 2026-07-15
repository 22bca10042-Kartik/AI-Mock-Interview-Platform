package com.interview.backend.service;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Basic email format validation only — college and personal domains allowed.
 */
@Service
public class EmailDomainValidator {

    private static final Pattern BASIC_EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );

    public void requireLegitimateEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (!BASIC_EMAIL.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Enter a valid email address");
        }
        if (normalized.contains("..") || normalized.startsWith(".") || normalized.contains("@.")) {
            throw new IllegalArgumentException("Enter a valid email address");
        }
        String domain = normalized.substring(normalized.indexOf('@') + 1);
        if (domain.isBlank() || !domain.contains(".")) {
            throw new IllegalArgumentException("Enter a valid email address");
        }
        String tld = domain.substring(domain.lastIndexOf('.') + 1);
        if (tld.length() < 2 || !tld.chars().allMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Enter a valid email address");
        }
    }

    public static void requireStrongPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        if (!password.matches(".*[a-z].*")) {
            throw new IllegalArgumentException("Password must include a lowercase letter");
        }
        if (!password.matches(".*[A-Z].*")) {
            throw new IllegalArgumentException("Password must include an uppercase letter");
        }
        if (!password.matches(".*[0-9].*")) {
            throw new IllegalArgumentException("Password must include a number");
        }
        if (!password.matches(".*[^A-Za-z0-9].*")) {
            throw new IllegalArgumentException("Password must include a special character");
        }
    }

    public static void requireUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username is required");
        }
        String u = username.trim().toLowerCase(Locale.ROOT);
        if (u.length() < 3 || u.length() > 24) {
            throw new IllegalArgumentException("Username must be 3–24 characters");
        }
        if (!u.matches("^[a-z0-9._]+$")) {
            throw new IllegalArgumentException("Username may only use letters, numbers, dots, and underscores");
        }
        if (u.startsWith(".") || u.startsWith("_") || u.endsWith(".") || u.endsWith("_")) {
            throw new IllegalArgumentException("Username cannot start or end with . or _");
        }
    }

    public static void requirePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("Phone number is required");
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 7 || digits.length() > 15) {
            throw new IllegalArgumentException("Enter a valid phone number with country code");
        }
    }
}
