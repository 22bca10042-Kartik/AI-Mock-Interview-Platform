package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Compares a returned value with the expected one by type rather than by raw text,
 * so 8 matches 8, 8.0000000001 matches 8.0, and ["a","b"] does not match ["b","a"].
 */
@Component
public class ResultComparator {

    private static final double EPSILON = 1e-6;

    private final ObjectMapper mapper = new ObjectMapper();

    /** Pulls the per-case values out of a program's stdout. */
    public Map<Integer, String> parseCaseOutput(String stdout) {
        Map<Integer, String> byIndex = new HashMap<>();
        if (stdout == null) {
            return byIndex;
        }
        for (String line : stdout.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith(LanguageAdapter.CASE_PREFIX)) {
                continue;
            }
            int sep = trimmed.indexOf(LanguageAdapter.CASE_SEPARATOR,
                    LanguageAdapter.CASE_PREFIX.length());
            if (sep < 0) {
                continue;
            }
            try {
                int index = Integer.parseInt(
                        trimmed.substring(LanguageAdapter.CASE_PREFIX.length(), sep));
                byIndex.put(index,
                        trimmed.substring(sep + LanguageAdapter.CASE_SEPARATOR.length()).trim());
            } catch (NumberFormatException ignored) {
                // A stray line that merely looks like a marker.
            }
        }
        return byIndex;
    }

    public boolean matches(SignatureType returnType, JsonNode expected, String actualRaw) {
        if (actualRaw == null) {
            return false;
        }
        JsonNode actual;
        try {
            actual = mapper.readTree(actualRaw);
        } catch (Exception e) {
            // Not JSON: fall back to comparing as plain text, which covers a bare string.
            return expected != null
                    && expected.asText().trim().equals(actualRaw.trim());
        }
        return equalValues(returnType, expected, actual);
    }

    private boolean equalValues(SignatureType type, JsonNode expected, JsonNode actual) {
        if (expected == null || expected.isNull()) {
            return actual == null || actual.isNull();
        }
        if (actual == null || actual.isNull()) {
            return false;
        }

        if (type != null && type.isArray()) {
            if (!expected.isArray() || !actual.isArray() || expected.size() != actual.size()) {
                return false;
            }
            SignatureType element = type.elementType();
            for (int i = 0; i < expected.size(); i++) {
                if (!equalValues(element, expected.get(i), actual.get(i))) {
                    return false;
                }
            }
            return true;
        }

        // Arrays can also arrive without a declared type (nested or unspecified).
        if (expected.isArray() || actual.isArray()) {
            if (!expected.isArray() || !actual.isArray() || expected.size() != actual.size()) {
                return false;
            }
            for (int i = 0; i < expected.size(); i++) {
                if (!equalValues(null, expected.get(i), actual.get(i))) {
                    return false;
                }
            }
            return true;
        }

        if (type == SignatureType.DOUBLE
                || expected.isDouble() || expected.isFloat()
                || actual.isDouble() || actual.isFloat()) {
            double e = expected.asDouble();
            double a = actual.asDouble();
            double scale = Math.max(1.0, Math.max(Math.abs(e), Math.abs(a)));
            return Math.abs(e - a) <= EPSILON * scale;
        }

        if (expected.isBoolean() || actual.isBoolean()) {
            return asBoolean(expected) == asBoolean(actual);
        }

        if (expected.isNumber() && actual.isNumber()) {
            return expected.asLong() == actual.asLong();
        }

        // A declared string is compared exactly: its spacing is part of the answer,
        // and "1.0" must not be allowed to match "1".
        if (type == SignatureType.STRING || (expected.isTextual() && actual.isTextual())) {
            return expected.asText().equals(actual.asText());
        }

        // Anything a model wrote as a string that is really a number.
        String e = expected.asText().trim();
        String a = actual.asText().trim();
        if (e.equals(a)) {
            return true;
        }
        try {
            return Double.compare(Double.parseDouble(e), Double.parseDouble(a)) == 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private boolean asBoolean(JsonNode node) {
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        String text = node.asText().trim();
        return "true".equalsIgnoreCase(text) || "1".equals(text);
    }
}
