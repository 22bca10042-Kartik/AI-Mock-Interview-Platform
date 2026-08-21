package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises the generated drivers against the real sandbox, one language at a time.
 *
 * These talk to a public Judge0 instance, so they are excluded from the normal build
 * and run explicitly:
 *
 *     mvnw test -Dtest=JudgeHarnessIT -DfailIfNoTests=false
 */
class JudgeHarnessIT {

    private static final String JUDGE0 = "https://ce.judge0.com";

    private final RestTemplate rest = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();
    private final ResultComparator comparator = new ResultComparator();

    /** maxSumSubarray(int[] nums, int k) -> int */
    private FunctionSignature signature() {
        return new FunctionSignature("maxSumSubarray", SignatureType.INT, List.of(
                new FunctionSignature.Param("nums", SignatureType.INT_ARRAY),
                new FunctionSignature.Param("k", SignatureType.INT)
        ));
    }

    private List<JsonNode> testArgs() throws Exception {
        List<JsonNode> args = new ArrayList<>();
        args.add(mapper.readTree("[[1,2,3,-1,4,5],3]"));
        args.add(mapper.readTree("[[10,5,2,7,1,9],3]"));
        args.add(mapper.readTree("[[-1,-2,-3,-4,-5],2]"));
        args.add(mapper.readTree("[[100,200,300],1]"));
        return args;
    }

    private final int[] expected = {8, 17, -3, 300};

    private Map<String, Object> execute(int languageId, String source) {
        Map<String, Object> body = new HashMap<>();
        body.put("language_id", languageId);
        body.put("source_code", Base64.getEncoder()
                .encodeToString(source.getBytes(StandardCharsets.UTF_8)));
        body.put("cpu_time_limit", 5);
        body.put("wall_time_limit", 10);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        @SuppressWarnings("unchecked")
        Map<String, Object> result = rest.postForObject(
                JUDGE0 + "/submissions?base64_encoded=true&wait=true",
                new HttpEntity<>(body, headers), Map.class);
        return result;
    }

    private String decode(Object value) {
        if (value == null || "null".equals(String.valueOf(value))) {
            return "";
        }
        try {
            return new String(Base64.getDecoder().decode(String.valueOf(value)), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return String.valueOf(value);
        }
    }

    private void assertSolvesAll(LanguageAdapter adapter, String solution) throws Exception {
        String program = adapter.buildProgram(signature(), solution, testArgs());
        Map<String, Object> result = execute(adapter.judge0LanguageId(), program);

        Object compile = decode(result.get("compile_output"));
        assertTrue(compile == null || compile.toString().isBlank(),
                adapter.id() + " failed to compile:\n" + compile + "\n--- program ---\n" + program);

        String stdout = decode(result.get("stdout"));
        Map<Integer, String> cases = comparator.parseCaseOutput(stdout);

        assertEquals(4, cases.size(),
                adapter.id() + " produced " + cases.size() + " results.\nstdout: " + stdout
                        + "\nstderr: " + result.get("stderr"));

        for (int i = 0; i < expected.length; i++) {
            assertTrue(comparator.matches(SignatureType.INT,
                            mapper.readTree(String.valueOf(expected[i])), cases.get(i)),
                    adapter.id() + " case " + i + ": expected " + expected[i]
                            + " but got " + cases.get(i));
        }
        System.out.println("  " + adapter.id() + ": all 4 cases correct");
    }

    @Test
    void cppSolvesEveryCase() throws Exception {
        assertSolvesAll(new CppAdapter(), """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        int sum = 0, best = INT_MIN;
                        for (int i = 0; i < (int)nums.size(); i++) {
                            sum += nums[i];
                            if (i >= k) sum -= nums[i - k];
                            if (i >= k - 1) best = max(best, sum);
                        }
                        return best;
                    }
                };
                """);
    }

    @Test
    void pythonSolvesEveryCase() throws Exception {
        assertSolvesAll(new PythonAdapter(), """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        s = sum(nums[:k])
                        best = s
                        for i in range(k, len(nums)):
                            s += nums[i] - nums[i - k]
                            best = max(best, s)
                        return best
                """);
    }

    @Test
    void javaSolvesEveryCase() throws Exception {
        assertSolvesAll(new JavaAdapter(), """
                class Solution {
                    public int maxSumSubarray(int[] nums, int k) {
                        int sum = 0, best = Integer.MIN_VALUE;
                        for (int i = 0; i < nums.length; i++) {
                            sum += nums[i];
                            if (i >= k) sum -= nums[i - k];
                            if (i >= k - 1) best = Math.max(best, sum);
                        }
                        return best;
                    }
                }
                """);
    }

    @Test
    void javascriptSolvesEveryCase() throws Exception {
        assertSolvesAll(new JavaScriptAdapter(), """
                var maxSumSubarray = function(nums, k) {
                    let sum = 0, best = -Infinity;
                    for (let i = 0; i < nums.length; i++) {
                        sum += nums[i];
                        if (i >= k) sum -= nums[i - k];
                        if (i >= k - 1) best = Math.max(best, sum);
                    }
                    return best;
                };
                """);
    }

    @Test
    void cSolvesEveryCase() throws Exception {
        assertSolvesAll(new CAdapter(), """
                int maxSumSubarray(int* nums, int numsSize, int k) {
                    int sum = 0, best = -2147483647;
                    for (int i = 0; i < numsSize; i++) {
                        sum += nums[i];
                        if (i >= k) sum -= nums[i - k];
                        if (i >= k - 1 && sum > best) best = sum;
                    }
                    return best;
                }
                """);
    }

    /** The whole point: a constant that matches the sample must fail the rest. */
    @Test
    void hardcodedSampleAnswerFailsHiddenCases() throws Exception {
        LanguageAdapter adapter = new CppAdapter();
        String program = adapter.buildProgram(signature(), """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        return 8;
                    }
                };
                """, testArgs());

        Map<String, Object> result = execute(adapter.judge0LanguageId(), program);
        Map<Integer, String> cases = comparator.parseCaseOutput(decode(result.get("stdout")));

        int passed = 0;
        for (int i = 0; i < expected.length; i++) {
            if (comparator.matches(SignatureType.INT,
                    mapper.readTree(String.valueOf(expected[i])), cases.get(i))) {
                passed++;
            }
        }
        assertEquals(1, passed, "hardcoded 8 should only match the first case, but passed " + passed);
        System.out.println("  hardcoding: passed " + passed + "/4 as intended");
    }

    private int statusOf(Map<String, Object> result) {
        @SuppressWarnings("unchecked")
        Map<String, Object> status = (Map<String, Object>) result.get("status");
        return ((Number) status.get("id")).intValue();
    }

    @Test
    void compilationErrorIsReported() throws Exception {
        LanguageAdapter adapter = new CppAdapter();
        String program = adapter.buildProgram(signature(), """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        this is not c++
                    }
                };
                """, testArgs());
        Map<String, Object> result = execute(adapter.judge0LanguageId(), program);
        assertEquals(6, statusOf(result), "expected Compilation Error status");
        assertNotNull(result.get("compile_output"));
        System.out.println("  compilation error: reported with compiler output");
    }

    /**
     * The driver survives the fault, so the sandbox reports a clean exit and every
     * case carries its own reason rather than the whole run being lost.
     */
    @Test
    void runtimeErrorIsReportedPerCase() throws Exception {
        LanguageAdapter adapter = new CppAdapter();
        String program = adapter.buildProgram(signature(), """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        int* p = nullptr;
                        return *p;
                    }
                };
                """, testArgs());
        Map<String, Object> result = execute(adapter.judge0LanguageId(), program);
        Map<Integer, String> cases = comparator.parseCaseOutput(decode(result.get("stdout")));

        assertEquals(4, cases.size(), "each case should report its own failure");
        for (int i = 0; i < 4; i++) {
            assertTrue(cases.get(i).startsWith(LanguageAdapter.ERROR_MARKER),
                    "case " + i + " should be marked as a runtime error, got " + cases.get(i));
        }
        System.out.println("  runtime error: every case reported -> " + cases.get(0));
    }

    @Test
    void infiniteLoopHitsTheTimeLimit() throws Exception {
        LanguageAdapter adapter = new CppAdapter();
        String program = adapter.buildProgram(signature(), """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        while (true) {}
                        return 0;
                    }
                };
                """, testArgs());
        Map<String, Object> result = execute(adapter.judge0LanguageId(), program);
        int status = statusOf(result);
        assertEquals(5, status, "expected Time Limit Exceeded, got " + status);
        System.out.println("  time limit: enforced");
    }

    @Test
    void aCrashIsChargedToItsOwnCaseOnly() throws Exception {
        // Case 3 dereferences null; every other case must still produce a result.
        LanguageAdapter adapter = new CppAdapter();
        String program = adapter.buildProgram(signature(), """
                class Solution {
                public:
                    int calls = 0;
                    int maxSumSubarray(vector<int>& nums, int k) {
                        static int n = 0;
                        n++;
                        if (n == 3) { int* p = nullptr; return *p; }
                        int sum = 0, best = INT_MIN;
                        for (int i = 0; i < (int)nums.size(); i++) {
                            sum += nums[i];
                            if (i >= k) sum -= nums[i - k];
                            if (i >= k - 1) best = max(best, sum);
                        }
                        return best;
                    }
                };
                """, testArgs());
        Map<String, Object> result = execute(adapter.judge0LanguageId(), program);
        Map<Integer, String> cases = comparator.parseCaseOutput(decode(result.get("stdout")));

        assertEquals(4, cases.size(),
                "every case should report, got " + cases.keySet()
                        + "\nstderr: " + decode(result.get("stderr")));
        assertTrue(cases.get(2).startsWith(LanguageAdapter.ERROR_MARKER),
                "the crashing case should carry an error, got " + cases.get(2));
        for (int i : new int[]{0, 1, 3}) {
            assertFalse(cases.get(i).startsWith(LanguageAdapter.ERROR_MARKER),
                    "case " + i + " should have run normally, got " + cases.get(i));
        }
        System.out.println("  crash mid-run: all 4 cases reported, case 3 -> "
                + cases.get(2));
    }
}
