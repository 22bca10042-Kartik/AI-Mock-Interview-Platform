package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Strips judge internals out of compiler and runtime output before it reaches the
 * candidate.
 *
 * This is a security control, not tidiness. The program sent to the sandbox contains
 * the hidden test inputs as literals, and compilers quote the offending source line
 * back in their diagnostics — so a candidate can deliberately break a driver line and
 * read the hidden data out of the error message:
 *
 *     #define __a0 !!!broken!!!
 *     -> main.cpp:13:21: note: in expansion of macro '__a0'
 *           13 |         vector&lt;int&gt; __a0 = {10, 5, 2, 7, 1, 9};
 *
 * Two passes stop that. First every line that quotes generated source is dropped.
 * Then whatever survives is checked against the actual hidden values, and if any of
 * them still show through the whole message is withheld rather than guessed at.
 */
@Component
public class JudgeOutputSanitizer {

    /** Identifiers the generated driver uses. Everything of ours starts with "__". */
    private static final List<String> DRIVER_TOKENS = List.of(
            "__a", "__r", "__rs", "__rcs", "__sol", "__emit", "__err", "__ser",
            "__target", "__instance", "__solution", "__fn", "__jump", "__signal",
            "__installGuard", "__onSignal", "__signalName", "__p", "__i", "__j",
            "__n", "__e", "__t", "__m", "__stk", "__sa", "__jb", "Main.main");

    /** GCC prints "   13 |         some source" and "      |     ^~~~" under it. */
    private static final Pattern GCC_SOURCE_ECHO = Pattern.compile("^\\s*\\d+\\s*\\|.*");
    private static final Pattern GCC_ANNOTATION = Pattern.compile("^\\s*\\|.*");
    private static final Pattern CARET_ONLY = Pattern.compile("^\\s*[\\^~]+\\s*$");
    /** Python and Node quote the source line right after naming the file. */
    private static final Pattern TRACEBACK_LOCATION =
            Pattern.compile("^\\s*File \".*\", line \\d+.*");

    private static final String WITHHELD =
            "Details were withheld because they referenced hidden test data.";

    /**
     * @param secrets values that must not appear in the result, from
     *                {@link #secretsOf(java.util.List)}
     */
    public String clean(String raw, List<String> secrets) {
        if (raw == null || raw.isBlank()) {
            return "";
        }

        List<String> kept = new ArrayList<>();
        boolean skipNextSourceLine = false;

        for (String line : raw.split("\\R")) {
            if (skipNextSourceLine) {
                skipNextSourceLine = false;
                if (!line.isBlank() && !line.trim().startsWith("File \"")) {
                    continue;
                }
            }
            if (GCC_SOURCE_ECHO.matcher(line).matches()
                    || GCC_ANNOTATION.matcher(line).matches()
                    || CARET_ONLY.matcher(line).matches()) {
                continue;
            }
            if (TRACEBACK_LOCATION.matcher(line).matches()) {
                skipNextSourceLine = true;
                kept.add(line);
                continue;
            }
            if (containsDriverToken(line)) {
                continue;
            }
            kept.add(line);
        }

        String cleaned = String.join("\n", kept).trim();
        if (cleaned.isEmpty()) {
            return WITHHELD;
        }
        // Belt and braces: if a hidden value survived anyway, withhold everything.
        if (leaks(cleaned, secrets)) {
            return WITHHELD;
        }
        return cleaned;
    }

    private boolean containsDriverToken(String line) {
        for (String token : DRIVER_TOKENS) {
            if (line.contains(token)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Compared without whitespace, because the same array reaches the compiler as
     * "{10, 5, 2}" and lives in the database as "[10,5,2]".
     */
    private boolean leaks(String cleaned, List<String> secrets) {
        if (secrets == null || secrets.isEmpty()) {
            return false;
        }
        String flattened = cleaned.replaceAll("\\s+", "");
        for (String secret : secrets) {
            if (secret.length() >= 3 && flattened.contains(secret)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The values that must never be echoed back: every hidden case's arguments and
     * answer, flattened and stripped of the brackets that differ per language.
     */
    public List<String> secretsOf(List<JsonNode> hiddenCases) {
        List<String> secrets = new ArrayList<>();
        for (JsonNode hidden : hiddenCases) {
            addSecret(secrets, hidden.get("args"));
            addSecret(secrets, hidden.get("expected"));
        }
        return secrets;
    }

    private void addSecret(List<String> secrets, JsonNode node) {
        if (node == null || node.isNull()) {
            return;
        }
        String flattened = node.toString().replaceAll("\\s+", "");
        if (flattened.length() >= 3) {
            secrets.add(flattened);
        }
        // An argument list also leaks one argument at a time.
        if (node.isArray()) {
            for (JsonNode child : node) {
                if (child.isArray()) {
                    addSecret(secrets, child);
                }
            }
        }
    }
}
