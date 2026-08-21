package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * Turns one problem signature into everything a single language needs: the starter
 * code the candidate sees, and the complete program sent to the sandbox.
 *
 * Hidden test inputs are written into the generated program, never into the starter
 * code, so the candidate's editor never contains them.
 *
 * Every adapter emits results in the same shape — one line per test case:
 *
 *     @@0@@8
 *     @@1@@[1,2,3]
 *
 * so a single comparator can read the output of any language. Lines are flushed as
 * they are produced: if a solution crashes or times out on test 3, tests 1 and 2
 * are still reported, and the rest are attributed correctly.
 */
public interface LanguageAdapter {

    /** Identifier used by the frontend and stored with a submission. */
    String id();

    /** Judge0's numeric language id. */
    int judge0LanguageId();

    /** Editor content the candidate starts from. Contains no test data. */
    String starterCode(FunctionSignature signature);

    /**
     * The candidate's code plus a driver that calls it once per test case.
     *
     * @param testArgs one entry per test case, each a JSON array of arguments
     *                 positionally matching the signature's parameters
     */
    String buildProgram(FunctionSignature signature, String userCode, List<JsonNode> testArgs);

    /** Marker each result line starts with. */
    String CASE_PREFIX = "@@";
    String CASE_SEPARATOR = "@@";

    /**
     * Prefix that turns a result line into a failure report for that one case:
     *
     *     @@2@@!!IndexError: list index out of range
     *
     * Each case is run in isolation, so one that throws, divides by zero or
     * dereferences a null pointer is recorded against itself and the remaining
     * cases still run.
     */
    String ERROR_MARKER = "!!";
}
