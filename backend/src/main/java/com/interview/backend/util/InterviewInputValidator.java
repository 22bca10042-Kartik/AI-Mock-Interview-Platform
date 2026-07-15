package com.interview.backend.util;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Validates interview form labels (role, company, topic) — text, not numbers only. */
public final class InterviewInputValidator {

    private InterviewInputValidator() {}

    public static void requireLabelText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw bad(fieldName + " is required.");
        }
        String v = value.trim();
        if (v.length() < 2) {
            throw bad(fieldName + " must be at least 2 characters.");
        }
        if (v.length() > 80) {
            throw bad(fieldName + " must be at most 80 characters.");
        }
        if (!v.matches(".*\\p{L}.*")) {
            throw bad(fieldName + " must contain letters — numbers only are not allowed.");
        }
        if (v.matches("^[\\d\\s.+-]+$")) {
            throw bad(fieldName + " must be words (e.g. Frontend Developer), not numbers.");
        }
    }

    public static int requireQuestionCount(Integer count, int min, int max, String fieldName) {
        if (count == null || count < min) {
            throw bad(fieldName + " must be at least " + min + ".");
        }
        if (count > max) {
            throw bad(fieldName + " cannot exceed " + max + ".");
        }
        return count;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
