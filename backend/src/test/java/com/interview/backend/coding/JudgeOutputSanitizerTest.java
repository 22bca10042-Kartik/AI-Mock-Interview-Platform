package com.interview.backend.coding;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Offline. Nothing the sandbox says may carry a hidden test value back. */
class JudgeOutputSanitizerTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final JudgeOutputSanitizer sanitizer = new JudgeOutputSanitizer();

    private List<String> secrets() throws Exception {
        return sanitizer.secretsOf(List.of(
                mapper.readTree("""
                        {"args":[[10,5,2,7,1,9],3],"expected":17,"isSample":false}
                        """),
                mapper.readTree("""
                        {"args":[[-1,-2,-3,-4,-5],2],"expected":-3,"isSample":false}
                        """)));
    }

    /**
     * Captured verbatim from Judge0 after submitting "#define __a0 !!!broken!!!",
     * which makes the compiler quote the line holding the hidden inputs.
     */
    private static final String REAL_LEAKING_OUTPUT = """
            main.cpp: In function 'int main()':
            main.cpp:8:14: error: expected unqualified-id before '!' token
                8 | #define __a0 !!!broken!!!
                  |              ^
            main.cpp:13:21: note: in expansion of macro '__a0'
               13 |         vector<int> __a0 = {10, 5, 2, 7, 1, 9};
                  |                     ^~~~
            main.cpp:8:17: error: 'broken' was not declared in this scope
                8 | #define __a0 !!!broken!!!
                  |                 ^~~~~~
            main.cpp:15:41: note: in expansion of macro '__a0'
               15 |         auto __r = __sol.maxSumSubarray(__a0, __a1);
                  |                                         ^~~~
            """;

    @Test
    void theRealExploitOutputLeaksNothing() throws Exception {
        String cleaned = sanitizer.clean(REAL_LEAKING_OUTPUT, secrets());

        assertFalse(cleaned.contains("10, 5, 2, 7, 1, 9"), "hidden input survived:\n" + cleaned);
        assertFalse(cleaned.replaceAll("\\s+", "").contains("10,5,2,7,1,9"),
                "hidden input survived in another spacing:\n" + cleaned);
        assertFalse(cleaned.contains("__a0"), "driver internals survived:\n" + cleaned);
    }

    @Test
    void ordinaryCompilerMessagesStillReachTheCandidate() throws Exception {
        String cleaned = sanitizer.clean("""
                main.cpp: In member function 'int Solution::maxSumSubarray(...)':
                main.cpp:9:20: error: 'nusm' was not declared in this scope
                    9 |         return nusm[0];
                      |                ^~~~
                """, secrets());

        assertTrue(cleaned.contains("'nusm' was not declared in this scope"),
                "the useful part was thrown away:\n" + cleaned);
    }

    @Test
    void aPythonTracebackKeepsItsErrorButNotTheSourceLine() throws Exception {
        String cleaned = sanitizer.clean("""
                Traceback (most recent call last):
                  File "script.py", line 42, in <module>
                    __emit(2, __target([10, 5, 2, 7, 1, 9], 3))
                  File "script.py", line 7, in maxSumSubarray
                    return nums[99]
                IndexError: list index out of range
                """, secrets());

        assertTrue(cleaned.contains("IndexError: list index out of range"));
        assertFalse(cleaned.replaceAll("\\s+", "").contains("10,5,2,7,1,9"),
                "hidden input survived:\n" + cleaned);
    }

    @Test
    void aMessageBuiltEntirelyFromInternalsIsWithheld() throws Exception {
        String cleaned = sanitizer.clean("__emit failed for __a0\n__target missing", secrets());
        assertTrue(cleaned.startsWith("Details were withheld"), cleaned);
    }

    @Test
    void anExpectedAnswerIsAlsoASecret() throws Exception {
        // 17 is a hidden answer; a message quoting it would give the game away.
        List<String> secrets = sanitizer.secretsOf(List.of(mapper.readTree("""
                {"args":[[10,20,30]],"expected":[1,2,17],"isSample":false}
                """)));

        assertEquals("Details were withheld because they referenced hidden test data.",
                sanitizer.clean("assertion failed: got [1,2,17]", secrets));
    }

    @Test
    void nothingInMeansNothingOut() {
        assertEquals("", sanitizer.clean(null, List.of()));
        assertEquals("", sanitizer.clean("   ", List.of()));
    }

    @Test
    void shortValuesAreNotTreatedAsSecrets() throws Exception {
        // A single digit would otherwise censor almost every compiler message.
        List<String> secrets = sanitizer.secretsOf(List.of(mapper.readTree("""
                {"args":[1],"expected":2,"isSample":false}
                """)));

        String cleaned = sanitizer.clean("error: expected ';' before '}' token", secrets);
        assertTrue(cleaned.contains("expected ';'"), cleaned);
    }
}
