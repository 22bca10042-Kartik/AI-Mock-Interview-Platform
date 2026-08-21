package com.interview.backend.coding;

import com.interview.backend.entity.CodingProblem;
import com.interview.backend.repository.CodingProblemRepository;
import com.interview.backend.service.JudgeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Drives JudgeService end to end - stored problem, real sandbox, real verdict.
 *
 * Talks to the public Judge0 instance, so it is excluded from the normal build:
 *
 *     mvnw test -Dtest=JudgeServiceIT -DfailIfNoTests=false
 */
class JudgeServiceIT {

    private static final String OWNER = "candidate@example.com";

    private JudgeService judgeService;

    /** Two samples the candidate can see, three hidden ones that decide the verdict. */
    private CodingProblem problem() {
        CodingProblem problem = new CodingProblem();
        problem.setId(1L);
        problem.setOwnerEmail(OWNER);
        problem.setTitle("Maximum Sum Subarray of Size K");
        problem.setFunctionName("maxSumSubarray");
        problem.setReturnType("int");
        problem.setParamsJson("""
                [{"name":"nums","type":"int[]"},{"name":"k","type":"int"}]
                """);
        problem.setTestCasesJson("""
                [
                  {"args":[[1,2,3,-1,4,5],3],"expected":8,"isSample":true},
                  {"args":[[2,1,5,1,3,2],3],"expected":9,"isSample":true},
                  {"args":[[10,5,2,7,1,9],3],"expected":17,"isSample":false},
                  {"args":[[-1,-2,-3,-4,-5],2],"expected":-3,"isSample":false},
                  {"args":[[100,200,300],1],"expected":300,"isSample":false}
                ]
                """);
        return problem;
    }

    /** A matrix problem, which is the shape C used to be unable to express. */
    private CodingProblem matrixProblem() {
        CodingProblem problem = new CodingProblem();
        problem.setId(2L);
        problem.setOwnerEmail(OWNER);
        problem.setTitle("Sum of Each Row");
        problem.setFunctionName("rowSums");
        problem.setReturnType("int[]");
        problem.setParamsJson("""
                [{"name":"grid","type":"int[][]"}]
                """);
        problem.setTestCasesJson("""
                [
                  {"args":[[[1,2,3],[4,5,6]]],"expected":[6,15],"isSample":true},
                  {"args":[[[0],[7],[-3]]],"expected":[0,7,-3],"isSample":false},
                  {"args":[[[10,20],[30,40],[50,60]]],"expected":[30,70,110],"isSample":false}
                ]
                """);
        return problem;
    }

    /**
     * Two arrays, a scalar, and a long return: proves parameter order survives, and
     * covers empty arrays, negatives, duplicates and values past a 32-bit int.
     */
    private CodingProblem edgeCaseProblem() {
        CodingProblem problem = new CodingProblem();
        problem.setId(3L);
        problem.setOwnerEmail(OWNER);
        problem.setTitle("Summarise Two Lists");
        problem.setFunctionName("summarise");
        problem.setReturnType("long");
        problem.setParamsJson("""
                [{"name":"first","type":"int[]"},
                 {"name":"second","type":"int[]"},
                 {"name":"k","type":"int"}]
                """);
        // sum(first) - sum(second) + k
        problem.setTestCasesJson("""
                [
                  {"args":[[1,2,3],[4,5],10],"expected":7,"isSample":true},
                  {"args":[[],[],0],"expected":0,"isSample":true},
                  {"args":[[2000000000,2000000000],[0],1],"expected":4000000001,"isSample":false},
                  {"args":[[-5,-5],[-5],-5],"expected":-10,"isSample":false},
                  {"args":[[7,7,7],[7,7,7],3],"expected":3,"isSample":false},
                  {"args":[[10],[1,2,3],0],"expected":4,"isSample":false}
                ]
                """);
        return problem;
    }

    /** Matrix in, matrix out - the hardest shape for C. */
    private CodingProblem transposeProblem() {
        CodingProblem problem = new CodingProblem();
        problem.setId(4L);
        problem.setOwnerEmail(OWNER);
        problem.setTitle("Transpose");
        problem.setFunctionName("transpose");
        problem.setReturnType("int[][]");
        problem.setParamsJson("""
                [{"name":"grid","type":"int[][]"}]
                """);
        problem.setTestCasesJson("""
                [
                  {"args":[[[1,2],[3,4]]],"expected":[[1,3],[2,4]],"isSample":true},
                  {"args":[[[1,2,3]]],"expected":[[1],[2],[3]],"isSample":false},
                  {"args":[[[-1],[0],[5]]],"expected":[[-1,0,5]],"isSample":false}
                ]
                """);
        return problem;
    }

    @BeforeEach
    void setUp() {
        Judge0Client judge0 = new Judge0Client(new RestTemplate());
        ReflectionTestUtils.setField(judge0, "urls", "https://ce.judge0.com");
        ReflectionTestUtils.setField(judge0, "pollAttempts", 20);
        ReflectionTestUtils.setField(judge0, "pollIntervalMs", 700L);
        ReflectionTestUtils.setField(judge0, "busyBackoffMs", 800L);
        ReflectionTestUtils.setField(judge0, "rapidApiKey", "");
        ReflectionTestUtils.setField(judge0, "rapidApiHost", "judge0-ce.p.rapidapi.com");
        ReflectionTestUtils.setField(judge0, "cpuTimeLimit", 5.0);
        ReflectionTestUtils.setField(judge0, "wallTimeLimit", 10.0);
        ReflectionTestUtils.setField(judge0, "memoryLimitKb", 128000);
        ReflectionTestUtils.setField(judge0, "maxProcesses", 60);
        ReflectionTestUtils.setField(judge0, "maxFileSizeKb", 4096);
        ReflectionTestUtils.setField(judge0, "stackLimitKb", 64000);
        ReflectionTestUtils.setField(judge0, "enableNetwork", false);
        ReflectionTestUtils.setField(judge0, "totalBudgetMs", 120000L);

        CodingProblemRepository repository = mock(CodingProblemRepository.class);
        when(repository.findByIdAndOwnerEmail(any(), any()))
                .thenAnswer(invocation -> {
                    Long id = invocation.getArgument(0);
                    if (!OWNER.equals(invocation.getArgument(1))) {
                        return Optional.empty();
                    }
                    if (id == 1L) {
                        return Optional.of(problem());
                    }
                    if (id == 2L) {
                        return Optional.of(matrixProblem());
                    }
                    if (id == 3L) {
                        return Optional.of(edgeCaseProblem());
                    }
                    if (id == 4L) {
                        return Optional.of(transposeProblem());
                    }
                    return Optional.empty();
                });

        judgeService = new JudgeService(
                List.of(new JavaScriptAdapter(), new PythonAdapter(), new JavaAdapter(),
                        new CppAdapter(), new CAdapter()),
                judge0,
                new ResultComparator(),
                repository,
                new JudgeOutputSanitizer());
    }

    private static final String CORRECT_PYTHON = """
            class Solution:
                def maxSumSubarray(self, nums, k):
                    s = sum(nums[:k])
                    best = s
                    for i in range(k, len(nums)):
                        s += nums[i] - nums[i - k]
                        best = max(best, s)
                    return best
            """;

    @Test
    void runChecksOnlySampleCases() {
        JudgeService.JudgeResult result =
                judgeService.run(1L, OWNER, CORRECT_PYTHON, "python");

        assertEquals("Accepted", result.verdict());
        assertEquals(2, result.total(), "Run must use the two sample cases only");
        assertEquals(2, result.passed());
        assertTrue(result.cases().stream().allMatch(JudgeService.CaseResult::sample));
        System.out.println("  run: " + result.passed() + "/" + result.total() + " samples, "
                + result.verdict());
    }

    @Test
    void submitChecksEveryCaseAndAccepts() {
        JudgeService.JudgeResult result =
                judgeService.submit(1L, OWNER, CORRECT_PYTHON, "python");

        assertEquals("Accepted", result.verdict());
        assertEquals(5, result.total());
        assertEquals(5, result.passed());
        System.out.println("  submit: " + result.passed() + "/" + result.total() + " cases, "
                + result.verdict());
    }

    @Test
    void hiddenCasesNeverLeakTheirDataToTheCaller() {
        JudgeService.JudgeResult result =
                judgeService.submit(1L, OWNER, CORRECT_PYTHON, "python");

        List<JudgeService.CaseResult> hidden = result.cases().stream()
                .filter(c -> !c.sample())
                .toList();

        assertEquals(3, hidden.size());
        for (JudgeService.CaseResult c : hidden) {
            assertNull(c.input(), "hidden input must not be returned");
            assertNull(c.expected(), "hidden expected answer must not be returned");
            assertNull(c.actual(), "hidden output must not be returned");
        }
        System.out.println("  hidden cases: " + hidden.size() + " reported as pass/fail only");
    }

    @Test
    void constantAnswerPassesTheSamplesButFailsSubmit() {
        String hardcoded = """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        if nums == [1,2,3,-1,4,5]:
                            return 8
                        return 9
                """;

        JudgeService.JudgeResult run = judgeService.run(1L, OWNER, hardcoded, "python");
        assertEquals("Accepted", run.verdict(), "the samples are exactly what it hardcoded");

        JudgeService.JudgeResult submit = judgeService.submit(1L, OWNER, hardcoded, "python");
        assertEquals("Wrong Answer", submit.verdict());
        assertEquals(2, submit.passed(), "only the two hardcoded samples should pass");
        System.out.println("  hardcoded solution: Run=" + run.verdict()
                + ", Submit=" + submit.verdict() + " (" + submit.passed() + "/5)");
    }

    @Test
    void everyLanguageSolvesTheSameStoredProblem() {
        record Solution(String language, String code) {}

        List<Solution> solutions = List.of(
                new Solution("python", CORRECT_PYTHON),
                new Solution("javascript", """
                        var maxSumSubarray = function(nums, k) {
                            let sum = 0, best = -Infinity;
                            for (let i = 0; i < nums.length; i++) {
                                sum += nums[i];
                                if (i >= k) sum -= nums[i - k];
                                if (i >= k - 1) best = Math.max(best, sum);
                            }
                            return best;
                        };
                        """),
                new Solution("java", """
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
                        """),
                new Solution("cpp", """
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
                        """),
                new Solution("c", """
                        int maxSumSubarray(int* nums, int numsSize, int k) {
                            int sum = 0, best = -2147483647;
                            for (int i = 0; i < numsSize; i++) {
                                sum += nums[i];
                                if (i >= k) sum -= nums[i - k];
                                if (i >= k - 1 && sum > best) best = sum;
                            }
                            return best;
                        }
                        """));

        for (Solution solution : solutions) {
            JudgeService.JudgeResult result =
                    judgeService.submit(1L, OWNER, solution.code(), solution.language());
            assertEquals("Accepted", result.verdict(),
                    solution.language() + " returned " + result.verdict()
                            + " (" + result.passed() + "/" + result.total() + ") "
                            + result.compileOutput() + result.runtimeError());
            System.out.println("  " + solution.language() + ": " + result.verdict()
                    + " " + result.passed() + "/" + result.total());
        }
    }

    @Test
    void compilationErrorCarriesTheCompilerMessage() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        this is not c++
                    }
                };
                """, "cpp");

        assertEquals("Compilation Error", result.verdict());
        assertFalse(result.compileOutput().isBlank(), "compiler output should reach the candidate");
        assertTrue(result.cases().isEmpty());
        System.out.println("  compilation error: message length "
                + result.compileOutput().length());
    }

    @Test
    void runtimeErrorIsReportedAsSuch() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        return nums[999]
                """, "python");

        assertEquals("Runtime Error", result.verdict());
        assertEquals(0, result.passed());
        System.out.println("  runtime error: " + result.verdict());
    }

    @Test
    void infiniteLoopIsReportedAsTimeLimitExceeded() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        while True:
                            pass
                """, "python");

        assertEquals("Time Limit Exceeded", result.verdict());
        System.out.println("  time limit: " + result.verdict());
    }

    @Test
    void emptyCodeIsRejectedWithoutCallingTheSandbox() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, "   ", "python");
        assertEquals("Wrong Answer", result.verdict());
        assertEquals(0, result.passed());
        System.out.println("  empty submission: " + result.verdict());
    }

    @Test
    void anotherUsersProblemCannotBeJudged() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> judgeService.submit(1L, "someone.else@example.com",
                        CORRECT_PYTHON, "python"));
        System.out.println("  ownership: another user's problem is not found");
    }

    @Test
    void unknownLanguageIsRejected() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> judgeService.submit(1L, OWNER, CORRECT_PYTHON, "rust"));
        System.out.println("  unsupported language: rejected");
    }

    @Test
    void starterCodeIsGeneratedForEveryLanguage() {
        FunctionSignature signature = judgeService.signatureOf(problem());
        var starters = judgeService.starterCodeFor(signature);

        assertEquals(5, starters.size());
        assertTrue(starters.get("java").contains("maxSumSubarray"));
        assertFalse(starters.get("java").contains("main("), "starter must be function-only");
        assertFalse(starters.get("python").contains("input("), "starter must not parse stdin");
        System.out.println("  starter code: " + starters.keySet());
    }

    @Test
    void oneCrashingCaseDoesNotHideTheOthers() {
        // Fails on the single hidden case whose array is all negative.
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        if nums[0] < 0:
                            raise ValueError('deliberate failure')
                        s = sum(nums[:k])
                        best = s
                        for i in range(k, len(nums)):
                            s += nums[i] - nums[i - k]
                            best = max(best, s)
                        return best
                """, "python");

        assertEquals("Runtime Error", result.verdict());
        assertEquals(4, result.passed(), "the four healthy cases should still pass");
        assertEquals(5, result.total());

        List<JudgeService.CaseResult> failed = result.cases().stream()
                .filter(c -> !c.passed())
                .toList();
        assertEquals(1, failed.size());
        assertTrue(failed.get(0).error().contains("ValueError"),
                "the failing case should carry its own message, got " + failed.get(0).error());
        assertTrue(result.runtimeError().contains("ValueError"));
        System.out.println("  crash isolation: " + result.passed() + "/" + result.total()
                + " passed, failing case says " + failed.get(0).error());
    }

    @Test
    void aCrashInEveryLanguageIsChargedToItsOwnCase() {
        record Case(String language, String code, String expectedText) {}

        List<Case> cases = List.of(
                new Case("javascript", """
                        var maxSumSubarray = function(nums, k) {
                            if (nums[0] < 0) throw new Error('deliberate failure');
                            let sum = 0, best = -Infinity;
                            for (let i = 0; i < nums.length; i++) {
                                sum += nums[i];
                                if (i >= k) sum -= nums[i - k];
                                if (i >= k - 1) best = Math.max(best, sum);
                            }
                            return best;
                        };
                        """, "deliberate failure"),
                new Case("java", """
                        class Solution {
                            public int maxSumSubarray(int[] nums, int k) {
                                if (nums[0] < 0) throw new IllegalStateException("deliberate failure");
                                int sum = 0, best = Integer.MIN_VALUE;
                                for (int i = 0; i < nums.length; i++) {
                                    sum += nums[i];
                                    if (i >= k) sum -= nums[i - k];
                                    if (i >= k - 1) best = Math.max(best, sum);
                                }
                                return best;
                            }
                        }
                        """, "deliberate failure"),
                new Case("cpp", """
                        class Solution {
                        public:
                            int maxSumSubarray(vector<int>& nums, int k) {
                                if (nums[0] < 0) { int* p = nullptr; return *p; }
                                int sum = 0, best = INT_MIN;
                                for (int i = 0; i < (int)nums.size(); i++) {
                                    sum += nums[i];
                                    if (i >= k) sum -= nums[i - k];
                                    if (i >= k - 1) best = max(best, sum);
                                }
                                return best;
                            }
                        };
                        """, "memory"),
                new Case("c", """
                        int maxSumSubarray(int* nums, int numsSize, int k) {
                            // volatile, so the compiler cannot fold the fault away
                            volatile int zero = 0;
                            if (nums[0] < 0) return nums[0] / zero;
                            int sum = 0, best = -2147483647;
                            for (int i = 0; i < numsSize; i++) {
                                sum += nums[i];
                                if (i >= k) sum -= nums[i - k];
                                if (i >= k - 1 && sum > best) best = sum;
                            }
                            return best;
                        }
                        """, "division by zero"));

        for (Case c : cases) {
            JudgeService.JudgeResult result =
                    judgeService.submit(1L, OWNER, c.code(), c.language());
            assertEquals(4, result.passed(),
                    c.language() + " lost cases to the crash: " + result.passed() + "/5");
            JudgeService.CaseResult failed = result.cases().stream()
                    .filter(x -> !x.passed()).findFirst().orElseThrow();
            assertNotNull(failed.error(), c.language() + " reported no reason");
            assertTrue(failed.error().toLowerCase().contains(c.expectedText()),
                    c.language() + " said: " + failed.error());
            System.out.println("  " + c.language() + " crash: 4/5 passed, failing case says "
                    + failed.error());
        }
    }

    @Test
    void matrixProblemsRunInEveryLanguageIncludingC() {
        record Solution(String language, String code) {}

        List<Solution> solutions = List.of(
                new Solution("python", """
                        class Solution:
                            def rowSums(self, grid):
                                return [sum(row) for row in grid]
                        """),
                new Solution("javascript", """
                        var rowSums = function(grid) {
                            return grid.map(r => r.reduce((a, b) => a + b, 0));
                        };
                        """),
                new Solution("java", """
                        class Solution {
                            public int[] rowSums(int[][] grid) {
                                int[] out = new int[grid.length];
                                for (int i = 0; i < grid.length; i++) {
                                    int s = 0;
                                    for (int v : grid[i]) s += v;
                                    out[i] = s;
                                }
                                return out;
                            }
                        }
                        """),
                new Solution("cpp", """
                        class Solution {
                        public:
                            vector<int> rowSums(vector<vector<int>>& grid) {
                                vector<int> out;
                                for (auto& row : grid) {
                                    int s = 0;
                                    for (int v : row) s += v;
                                    out.push_back(s);
                                }
                                return out;
                            }
                        };
                        """),
                new Solution("c", """
                        int* rowSums(int** grid, int gridSize, int* gridColSize, int* returnSize) {
                            int* out = (int*)malloc(sizeof(int) * (gridSize > 0 ? gridSize : 1));
                            for (int i = 0; i < gridSize; i++) {
                                int s = 0;
                                for (int j = 0; j < gridColSize[i]; j++) s += grid[i][j];
                                out[i] = s;
                            }
                            *returnSize = gridSize;
                            return out;
                        }
                        """));

        for (Solution solution : solutions) {
            JudgeService.JudgeResult result =
                    judgeService.submit(2L, OWNER, solution.code(), solution.language());
            assertEquals("Accepted", result.verdict(),
                    solution.language() + " returned " + result.verdict() + " ("
                            + result.passed() + "/" + result.total() + ") "
                            + result.compileOutput() + result.runtimeError());
            System.out.println("  matrix in " + solution.language() + ": " + result.verdict()
                    + " " + result.passed() + "/" + result.total());
        }
    }

    @Test
    void aMatrixProblemOffersEveryLanguage() {
        var starters = judgeService.starterCodeFor(judgeService.signatureOf(matrixProblem()));
        assertEquals(5, starters.size(), "C should now handle matrices too");
        assertTrue(starters.get("c").contains("int** grid"));
        assertTrue(starters.get("c").contains("int* gridColSize"));
        System.out.println("  matrix starter code: " + starters.keySet());
    }

    @Test
    void aBareFunctionIsAcceptedInPythonToo() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                def maxSumSubarray(nums, k):
                    s = sum(nums[:k])
                    best = s
                    for i in range(k, len(nums)):
                        s += nums[i] - nums[i - k]
                        best = max(best, s)
                    return best
                """, "python");

        assertEquals("Accepted", result.verdict(),
                "a plain function should be judged like a Solution method");
        System.out.println("  bare python function: " + result.verdict());
    }

    // ------------------------------------------------------------ hidden data

    /**
     * A candidate can redefine a token the driver uses, which makes the compiler
     * quote the line holding the hidden inputs. Nothing in the reply may contain it.
     */
    @Test
    void aCompilerErrorCannotBeUsedToReadHiddenInputs() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) { return 0; }
                };
                #define __a0 !!!broken!!!
                """, "cpp");

        assertEquals("Compilation Error", result.verdict());

        String everything = result.toString().replaceAll("\\s+", "");
        for (String hidden : List.of("10,5,2,7,1,9", "-1,-2,-3,-4,-5", "100,200,300")) {
            assertFalse(everything.contains(hidden),
                    "hidden input " + hidden + " leaked:\n" + result.compileOutput());
        }
        System.out.println("  compiler-output exploit: blocked ("
                + result.compileOutput().length() + " chars returned)");
    }

    @Test
    void nothingInARunOrSubmitReplyNamesAHiddenValue() {
        JudgeService.JudgeResult submit =
                judgeService.submit(1L, OWNER, CORRECT_PYTHON, "python");
        JudgeService.JudgeResult run = judgeService.run(1L, OWNER, CORRECT_PYTHON, "python");

        for (JudgeService.JudgeResult result : List.of(submit, run)) {
            String everything = result.toString().replaceAll("\\s+", "");
            for (String hidden : List.of("10,5,2,7,1,9", "-1,-2,-3,-4,-5", "100,200,300")) {
                assertFalse(everything.contains(hidden), "hidden input leaked: " + hidden);
            }
            for (String answer : List.of("17", "-3", "300")) {
                result.cases().stream().filter(c -> !c.sample())
                        .forEach(c -> assertNull(c.expected(),
                                "a hidden answer was returned: " + answer));
            }
        }
        System.out.println("  hidden values: absent from both run and submit replies");
    }

    // ------------------------------------------------------------ hardcoding

    @Test
    void everyShapeOfHardcodedAnswerFailsOnSubmit() {
        record Attempt(String name, String code) {}

        List<Attempt> attempts = List.of(
                new Attempt("bare constant", """
                        class Solution:
                            def maxSumSubarray(self, nums, k):
                                return 8
                        """),
                new Attempt("guard on one sample", """
                        class Solution:
                            def maxSumSubarray(self, nums, k):
                                if nums == [1,2,3,-1,4,5] and k == 3:
                                    return 8
                                return 0
                        """),
                new Attempt("every public case hardcoded", """
                        class Solution:
                            def maxSumSubarray(self, nums, k):
                                table = {
                                    (tuple([1,2,3,-1,4,5]), 3): 8,
                                    (tuple([2,1,5,1,3,2]), 3): 9,
                                }
                                return table.get((tuple(nums), k), 0)
                        """),
                new Attempt("lookup keyed on length", """
                        class Solution:
                            def maxSumSubarray(self, nums, k):
                                return 8 if len(nums) == 6 else 9
                        """));

        for (Attempt attempt : attempts) {
            JudgeService.JudgeResult submit =
                    judgeService.submit(1L, OWNER, attempt.code(), "python");
            assertNotEquals("Accepted", submit.verdict(),
                    attempt.name() + " was accepted, which defeats the point");
            assertTrue(submit.passed() < submit.total(),
                    attempt.name() + " passed everything: " + submit.passed()
                            + "/" + submit.total());
            System.out.println("  hardcoding (" + attempt.name() + "): "
                    + submit.verdict() + " " + submit.passed() + "/" + submit.total());
        }
    }

    @Test
    void theHiddenCasesActuallyDifferFromTheSamples() {
        // The samples answer 8 and 9; if a hidden case shared an answer with the
        // sample that produced it, hardcoding would survive.
        JudgeService.JudgeResult run = judgeService.run(1L, OWNER, """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        return 8
                """, "python");
        JudgeService.JudgeResult submit = judgeService.submit(1L, OWNER, """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        return 8
                """, "python");

        assertEquals(1, run.passed(), "exactly one sample should match the constant");
        assertEquals(1, submit.passed(), "no hidden case should match it too");
        System.out.println("  hidden variation: constant 8 matches 1 of "
                + submit.total() + " cases");
    }

    // ------------------------------------------------------- signature shapes

    @Test
    void parameterOrderAndEdgeValuesSurviveInEveryLanguage() {
        record Solution(String language, String code) {}

        List<Solution> solutions = List.of(
                new Solution("python", """
                        class Solution:
                            def summarise(self, first, second, k):
                                return sum(first) - sum(second) + k
                        """),
                new Solution("javascript", """
                        var summarise = function(first, second, k) {
                            const total = (a) => a.reduce((x, y) => x + y, 0);
                            return total(first) - total(second) + k;
                        };
                        """),
                new Solution("java", """
                        class Solution {
                            public long summarise(int[] first, int[] second, int k) {
                                long total = k;
                                for (int v : first) total += v;
                                for (int v : second) total -= v;
                                return total;
                            }
                        }
                        """),
                new Solution("cpp", """
                        class Solution {
                        public:
                            long long summarise(vector<int>& first, vector<int>& second, int k) {
                                long long total = k;
                                for (int v : first) total += v;
                                for (int v : second) total -= v;
                                return total;
                            }
                        };
                        """),
                new Solution("c", """
                        long long summarise(int* first, int firstSize,
                                            int* second, int secondSize, int k) {
                            long long total = k;
                            for (int i = 0; i < firstSize; i++) total += first[i];
                            for (int i = 0; i < secondSize; i++) total -= second[i];
                            return total;
                        }
                        """));

        for (Solution solution : solutions) {
            JudgeService.JudgeResult result =
                    judgeService.submit(3L, OWNER, solution.code(), solution.language());
            assertEquals("Accepted", result.verdict(),
                    solution.language() + " returned " + result.verdict() + " ("
                            + result.passed() + "/" + result.total() + ") "
                            + result.compileOutput() + result.runtimeError());
            System.out.println("  edge cases in " + solution.language() + ": "
                    + result.verdict() + " " + result.passed() + "/" + result.total());
        }
    }

    @Test
    void swappingTwoParametersIsCaught() {
        // second - first + k instead of first - second + k.
        JudgeService.JudgeResult result = judgeService.submit(3L, OWNER, """
                class Solution:
                    def summarise(self, first, second, k):
                        return sum(second) - sum(first) + k
                """, "python");

        assertNotEquals("Accepted", result.verdict(),
                "argument order is not being preserved");
        System.out.println("  swapped parameters: " + result.verdict()
                + " " + result.passed() + "/" + result.total());
    }

    @Test
    void aMatrixReturnWorksInEveryLanguage() {
        record Solution(String language, String code) {}

        List<Solution> solutions = List.of(
                new Solution("python", """
                        class Solution:
                            def transpose(self, grid):
                                return [list(row) for row in zip(*grid)]
                        """),
                new Solution("javascript", """
                        var transpose = function(grid) {
                            return grid[0].map((_, j) => grid.map(row => row[j]));
                        };
                        """),
                new Solution("java", """
                        class Solution {
                            public int[][] transpose(int[][] grid) {
                                int[][] out = new int[grid[0].length][grid.length];
                                for (int i = 0; i < grid.length; i++)
                                    for (int j = 0; j < grid[0].length; j++)
                                        out[j][i] = grid[i][j];
                                return out;
                            }
                        }
                        """),
                new Solution("cpp", """
                        class Solution {
                        public:
                            vector<vector<int>> transpose(vector<vector<int>>& grid) {
                                vector<vector<int>> out(grid[0].size(),
                                                        vector<int>(grid.size()));
                                for (size_t i = 0; i < grid.size(); i++)
                                    for (size_t j = 0; j < grid[0].size(); j++)
                                        out[j][i] = grid[i][j];
                                return out;
                            }
                        };
                        """),
                new Solution("c", """
                        int** transpose(int** grid, int gridSize, int* gridColSize,
                                        int* returnSize, int** returnColumnSizes) {
                            int cols = gridColSize[0];
                            int** out = (int**)malloc(sizeof(int*) * cols);
                            *returnColumnSizes = (int*)malloc(sizeof(int) * cols);
                            for (int j = 0; j < cols; j++) {
                                out[j] = (int*)malloc(sizeof(int) * gridSize);
                                (*returnColumnSizes)[j] = gridSize;
                                for (int i = 0; i < gridSize; i++) out[j][i] = grid[i][j];
                            }
                            *returnSize = cols;
                            return out;
                        }
                        """));

        for (Solution solution : solutions) {
            JudgeService.JudgeResult result =
                    judgeService.submit(4L, OWNER, solution.code(), solution.language());
            assertEquals("Accepted", result.verdict(),
                    solution.language() + " returned " + result.verdict() + " ("
                            + result.passed() + "/" + result.total() + ") "
                            + result.compileOutput() + result.runtimeError());
            System.out.println("  matrix return in " + solution.language() + ": "
                    + result.verdict() + " " + result.passed() + "/" + result.total());
        }
    }

    @Test
    void runawayRecursionEndsWithAVerdictRatherThanHanging() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, """
                class Solution {
                public:
                    int maxSumSubarray(vector<int>& nums, int k) {
                        return maxSumSubarray(nums, k) + 1;
                    }
                };
                """, "cpp");

        // Stack exhaustion cannot be recovered from, so the run ends - but it must
        // end with a verdict the candidate can act on, not a hang or an Accepted.
        assertTrue(List.of("Runtime Error", "Time Limit Exceeded", "Memory Limit Exceeded")
                        .contains(result.verdict()),
                "unexpected verdict for stack exhaustion: " + result.verdict());
        assertEquals(0, result.passed());
        System.out.println("  runaway recursion: " + result.verdict());
    }
}
