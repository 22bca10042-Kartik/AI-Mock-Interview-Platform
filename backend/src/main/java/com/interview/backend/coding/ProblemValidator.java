package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Decides whether a generated problem is one the judge can actually run.
 *
 * A model asked for coding problems will occasionally produce something the judge
 * cannot execute — a TreeNode parameter, an "expected" written as prose, test cases
 * whose arguments do not match the declared parameters, or hidden cases that repeat
 * the samples so a hardcoded answer would pass. Catching that here means a candidate
 * never opens a problem that cannot be solved or cannot be marked.
 */
@Component
public class ProblemValidator {

    /** Enough cases that a hardcoded answer has nowhere to hide. */
    private static final int MIN_TOTAL_CASES = 4;
    private static final int MIN_HIDDEN_CASES = 2;

    /** Empty when the problem is usable; otherwise the reasons it is not. */
    public List<String> problemsWith(JsonNode problem) {
        List<String> reasons = new ArrayList<>();

        if (problem == null || !problem.isObject()) {
            return List.of("not a JSON object");
        }
        if (text(problem, "title").isBlank()) {
            reasons.add("no title");
        }
        if (text(problem, "statement").isBlank()) {
            reasons.add("no statement");
        }

        String functionName = text(problem, "functionName");
        if (!functionName.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            reasons.add("function name is not a plain identifier: " + functionName);
        }

        String returnType = text(problem, "returnType");
        if (!SignatureType.isKnown(returnType)) {
            reasons.add("unsupported return type: " + returnType);
        }

        JsonNode params = problem.get("params");
        List<SignatureType> paramTypes = new ArrayList<>();
        if (params == null || !params.isArray() || params.isEmpty()) {
            reasons.add("no parameters declared");
        } else {
            for (JsonNode param : params) {
                String type = param.path("type").asText("");
                if (!SignatureType.isKnown(type)) {
                    reasons.add("unsupported parameter type: " + type);
                }
                paramTypes.add(SignatureType.from(type));
                if (!param.path("name").asText("").matches("[A-Za-z_][A-Za-z0-9_]*")) {
                    reasons.add("parameter name is not a plain identifier");
                }
            }
        }

        reasons.addAll(problemsWithCases(problem.get("testCases"), paramTypes,
                SignatureType.isKnown(returnType) ? SignatureType.from(returnType) : null));
        return reasons;
    }

    private List<String> problemsWithCases(JsonNode testCases, List<SignatureType> paramTypes,
                                           SignatureType returnType) {
        int paramCount = paramTypes.size();
        List<String> reasons = new ArrayList<>();
        if (testCases == null || !testCases.isArray()) {
            return List.of("no test cases");
        }
        if (testCases.size() < MIN_TOTAL_CASES) {
            reasons.add("only " + testCases.size() + " test cases");
        }

        int samples = 0;
        int hidden = 0;
        Set<String> sampleArgs = new HashSet<>();
        Set<String> allArgs = new HashSet<>();
        Set<String> answers = new HashSet<>();

        for (JsonNode testCase : testCases) {
            JsonNode args = testCase.get("args");
            if (args == null || !args.isArray()) {
                reasons.add("a test case has no args array");
                continue;
            }
            if (paramCount > 0 && args.size() != paramCount) {
                reasons.add("a test case has " + args.size()
                        + " arguments for " + paramCount + " parameters");
            } else {
                // An argument whose shape differs from the declared type would be
                // built differently by each language adapter, so the same problem
                // would mean different things in C++ and Python.
                for (int i = 0; i < paramCount; i++) {
                    if (!fits(paramTypes.get(i), args.get(i))) {
                        reasons.add("argument " + (i + 1) + " is not a "
                                + paramTypes.get(i).wireName() + ": " + args.get(i));
                    }
                }
            }
            if (returnType != SignatureType.VOID) {
                if (!testCase.hasNonNull("expected")) {
                    reasons.add("a test case has no expected value");
                } else if (returnType != null && !fits(returnType, testCase.get("expected"))) {
                    reasons.add("expected value is not a " + returnType.wireName()
                            + ": " + testCase.get("expected"));
                }
            }

            boolean isSample = testCase.path("isSample").asBoolean(false);
            if (isSample) {
                samples++;
                sampleArgs.add(args.toString());
            } else {
                hidden++;
            }
            allArgs.add(args.toString());
            answers.add(testCase.path("expected").toString());
        }

        if (samples == 0) {
            reasons.add("no sample test cases");
        }
        if (hidden < MIN_HIDDEN_CASES) {
            reasons.add("only " + hidden + " hidden test cases");
        }
        if (allArgs.size() < testCases.size()) {
            reasons.add("duplicate test case inputs");
        }
        if (hidden > 0 && sampleArgs.size() == allArgs.size()) {
            reasons.add("hidden cases repeat the sample inputs");
        }
        // If every case wants the same answer, "return that value" passes the lot.
        if (answers.size() < 2) {
            reasons.add("every test case expects the same answer");
        }
        return reasons;
    }

    /**
     * Whether a JSON value has the shape the declared type promises. Integers are
     * accepted where a double is wanted, since 2 and 2.0 are the same answer, but
     * nothing else is coerced.
     */
    private boolean fits(SignatureType type, JsonNode value) {
        if (type == null || value == null || value.isNull()) {
            return false;
        }
        if (type.isArray()) {
            if (!value.isArray()) {
                return false;
            }
            for (JsonNode element : value) {
                if (!fits(type.elementType(), element)) {
                    return false;
                }
            }
            return true;
        }
        return switch (type) {
            case INT, LONG -> value.isIntegralNumber();
            case DOUBLE -> value.isNumber();
            case BOOLEAN -> value.isBoolean();
            case STRING -> value.isTextual();
            case VOID -> true;
            default -> false;
        };
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText().trim();
    }
}
