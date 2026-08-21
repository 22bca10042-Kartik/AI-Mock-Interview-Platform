package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Offline. Decides which generated problems are fit to put in front of a candidate. */
class ProblemValidatorTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final ProblemValidator validator = new ProblemValidator();

    private JsonNode problem(String testCases) throws Exception {
        return problem("int", """
                [{"name":"nums","type":"int[]"},{"name":"k","type":"int"}]
                """, testCases);
    }

    private JsonNode problem(String returnType, String params, String testCases) throws Exception {
        return mapper.readTree("""
                {
                  "title": "Maximum Sum Subarray of Size K",
                  "statement": "Find the largest sum of any window of size k.",
                  "functionName": "maxSumSubarray",
                  "returnType": "%s",
                  "params": %s,
                  "testCases": %s
                }
                """.formatted(returnType, params, testCases));
    }

    private static final String GOOD_CASES = """
            [
              {"args":[[1,2,3,-1,4,5],3],"expected":8,"isSample":true},
              {"args":[[2,1,5,1,3,2],3],"expected":9,"isSample":true},
              {"args":[[10,5,2,7,1,9],3],"expected":17,"isSample":false},
              {"args":[[-1,-2,-3,-4,-5],2],"expected":-3,"isSample":false},
              {"args":[[100,200,300],1],"expected":300,"isSample":false}
            ]
            """;

    @Test
    void aWellFormedProblemIsAccepted() throws Exception {
        assertEquals(List.of(), validator.problemsWith(problem(GOOD_CASES)));
    }

    @Test
    void customClassesAreRejected() throws Exception {
        List<String> faults = validator.problemsWith(problem(
                "TreeNode",
                """
                [{"name":"root","type":"TreeNode"}]
                """,
                GOOD_CASES));

        assertFalse(faults.isEmpty());
        assertTrue(faults.stream().anyMatch(f -> f.contains("unsupported return type")));
        assertTrue(faults.stream().anyMatch(f -> f.contains("unsupported parameter type")));
    }

    @Test
    void argumentsMustMatchTheParameters() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3]],"expected":6,"isSample":true},
                  {"args":[[4,5,6]],"expected":15,"isSample":true},
                  {"args":[[7,8,9]],"expected":24,"isSample":false},
                  {"args":[[1,1,1]],"expected":3,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("1 arguments for 2 parameters")),
                faults.toString());
    }

    @Test
    void expectedMustBePresent() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"isSample":true},
                  {"args":[[4,5,6],2],"expected":11,"isSample":true},
                  {"args":[[7,8,9],2],"expected":17,"isSample":false},
                  {"args":[[1,1,1],2],"expected":2,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("no expected value")), faults.toString());
    }

    @Test
    void hiddenCasesThatRepeatTheSamplesAreRejected() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":5,"isSample":true},
                  {"args":[[4,5,6],2],"expected":11,"isSample":true},
                  {"args":[[1,2,3],2],"expected":5,"isSample":false},
                  {"args":[[4,5,6],2],"expected":11,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("duplicate test case inputs")),
                faults.toString());
    }

    @Test
    void tooFewHiddenCasesAreRejected() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":5,"isSample":true},
                  {"args":[[4,5,6],2],"expected":11,"isSample":true},
                  {"args":[[7,8,9],2],"expected":17,"isSample":true},
                  {"args":[[1,1,1],2],"expected":2,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("only 1 hidden test cases")),
                faults.toString());
    }

    @Test
    void aProblemWithNoTestCasesIsRejected() throws Exception {
        assertFalse(validator.problemsWith(problem("[]")).isEmpty());
    }

    @Test
    void matricesAreStillAllowed() throws Exception {
        List<String> faults = validator.problemsWith(problem(
                "int[]",
                """
                [{"name":"grid","type":"int[][]"}]
                """,
                """
                [
                  {"args":[[[1,2],[3,4]]],"expected":[3,7],"isSample":true},
                  {"args":[[[5,5],[1,1]]],"expected":[10,2],"isSample":true},
                  {"args":[[[0]]],"expected":[0],"isSample":false},
                  {"args":[[[9,9,9]]],"expected":[27],"isSample":false}
                ]
                """));

        assertEquals(List.of(), faults);
    }

    @Test
    void linkedListAndGraphShapesAreRejected() throws Exception {
        for (String type : List.of("ListNode", "TreeNode", "Node", "Graph",
                "List[ListNode]", "Map<String,List<Integer>>", "HashMap")) {
            List<String> faults = validator.problemsWith(problem(
                    type,
                    """
                    [{"name":"head","type":"%s"}]
                    """.formatted(type),
                    GOOD_CASES));
            assertFalse(faults.isEmpty(), type + " should have been rejected");
        }
    }

    @Test
    void anArgumentOfTheWrongShapeIsRejected() throws Exception {
        // nums is declared int[] but the second case passes a bare number.
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":5,"isSample":true},
                  {"args":[7,2],"expected":9,"isSample":true},
                  {"args":[[7,8,9],2],"expected":17,"isSample":false},
                  {"args":[[1,1,1],2],"expected":2,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("argument 1 is not a int[]")),
                faults.toString());
    }

    @Test
    void anArgumentOfTheWrongElementTypeIsRejected() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":5,"isSample":true},
                  {"args":[["a","b"],2],"expected":9,"isSample":true},
                  {"args":[[7,8,9],2],"expected":17,"isSample":false},
                  {"args":[[1,1,1],2],"expected":2,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("argument 1 is not a int[]")),
                faults.toString());
    }

    @Test
    void anExpectedValueOfTheWrongShapeIsRejected() throws Exception {
        // Declared int, but written as prose - the judge could never match it.
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":"the largest window sum","isSample":true},
                  {"args":[[4,5,6],2],"expected":11,"isSample":true},
                  {"args":[[7,8,9],2],"expected":17,"isSample":false},
                  {"args":[[1,1,1],2],"expected":2,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("expected value is not a int")),
                faults.toString());
    }

    @Test
    void anExpectedArrayForAScalarReturnIsRejected() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":[5],"isSample":true},
                  {"args":[[4,5,6],2],"expected":11,"isSample":true},
                  {"args":[[7,8,9],2],"expected":17,"isSample":false},
                  {"args":[[1,1,1],2],"expected":2,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("expected value is not a int")),
                faults.toString());
    }

    /** The whole anti-hardcoding premise: differing inputs must differ in answer. */
    @Test
    void everyCaseWantingTheSameAnswerIsRejected() throws Exception {
        List<String> faults = validator.problemsWith(problem("""
                [
                  {"args":[[1,2,3],2],"expected":8,"isSample":true},
                  {"args":[[4,5,6],2],"expected":8,"isSample":true},
                  {"args":[[7,8,9],2],"expected":8,"isSample":false},
                  {"args":[[1,1,1],2],"expected":8,"isSample":false}
                ]
                """));

        assertTrue(faults.stream().anyMatch(f -> f.contains("same answer")), faults.toString());
    }

    @Test
    void anIntegerIsAcceptableWhereADoubleIsWanted() throws Exception {
        List<String> faults = validator.problemsWith(problem(
                "double",
                """
                [{"name":"nums","type":"double[]"},{"name":"k","type":"int"}]
                """,
                """
                [
                  {"args":[[1.5,2.5],2],"expected":2,"isSample":true},
                  {"args":[[4.0,5.0],2],"expected":4.5,"isSample":true},
                  {"args":[[7.0,8.0],2],"expected":7.5,"isSample":false},
                  {"args":[[1.0,1.0],1],"expected":1.0,"isSample":false}
                ]
                """));

        assertEquals(List.of(), faults);
    }
}
