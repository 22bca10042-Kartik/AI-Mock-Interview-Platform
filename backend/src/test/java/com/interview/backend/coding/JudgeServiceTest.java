package com.interview.backend.coding;

import com.interview.backend.entity.CodingProblem;
import com.interview.backend.repository.CodingProblemRepository;
import com.interview.backend.service.JudgeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * Offline. How the judge behaves when the sandbox misbehaves.
 *
 * The sandbox is mocked so each failure can be produced on demand; the rule under
 * test is that an execution problem is never dressed up as a verdict.
 */
class JudgeServiceTest {

    private static final String OWNER = "candidate@example.com";

    private Judge0Client judge0;
    private JudgeService judgeService;

    private static final String SOLUTION = """
            class Solution:
                def maxSumSubarray(self, nums, k):
                    return 0
            """;

    private CodingProblem problem() {
        CodingProblem problem = new CodingProblem();
        problem.setId(1L);
        problem.setOwnerEmail(OWNER);
        problem.setFunctionName("maxSumSubarray");
        problem.setReturnType("int");
        problem.setParamsJson("""
                [{"name":"nums","type":"int[]"},{"name":"k","type":"int"}]
                """);
        problem.setTestCasesJson("""
                [
                  {"args":[[1,2,3],2],"expected":5,"isSample":true},
                  {"args":[[10,5,2,7,1,9],3],"expected":17,"isSample":false},
                  {"args":[[4,4,4],1],"expected":4,"isSample":false}
                ]
                """);
        return problem;
    }

    @BeforeEach
    void setUp() {
        judge0 = mock(Judge0Client.class);
        CodingProblemRepository repository = mock(CodingProblemRepository.class);
        when(repository.findByIdAndOwnerEmail(any(), any()))
                .thenAnswer(invocation -> 1L == (Long) invocation.getArgument(0)
                        && OWNER.equals(invocation.getArgument(1))
                        ? Optional.of(problem())
                        : Optional.empty());

        judgeService = new JudgeService(
                List.of(new PythonAdapter(), new JavaAdapter(), new CppAdapter(),
                        new CAdapter(), new JavaScriptAdapter()),
                judge0,
                new ResultComparator(),
                repository,
                new JudgeOutputSanitizer());
    }

    private Judge0Client.Execution execution(Judge0Client.Verdict verdict, String stdout,
                                             String stderr, String compileOutput,
                                             boolean memoryExhausted) {
        return new Judge0Client.Execution(verdict, stdout, stderr, compileOutput,
                "0.1", 4096, memoryExhausted, "");
    }

    @Test
    void anUnavailableSandboxIsNeverAWrongAnswer() {
        when(judge0.execute(anyInt(), any())).thenReturn(new Judge0Client.Execution(
                Judge0Client.Verdict.JUDGE_UNAVAILABLE, "", "", "", null, null, false,
                "every instance refused the connection"));

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> judgeService.submit(1L, OWNER, SOLUTION, "python"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, failure.getStatusCode());
        assertTrue(failure.getReason().toLowerCase().contains("unavailable"));
    }

    @Test
    void aTimeoutIsReportedAsTimeLimitExceeded() {
        when(judge0.execute(anyInt(), any())).thenReturn(
                execution(Judge0Client.Verdict.TIME_LIMIT_EXCEEDED, "", "", "", false));

        assertEquals("Time Limit Exceeded",
                judgeService.submit(1L, OWNER, SOLUTION, "python").verdict());
    }

    @Test
    void aMemoryKillIsReportedAsMemoryLimitExceeded() {
        when(judge0.execute(anyInt(), any())).thenReturn(
                execution(Judge0Client.Verdict.RUNTIME_ERROR, "", "Killed", "", true));

        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, SOLUTION, "python");
        assertEquals("Memory Limit Exceeded", result.verdict());
        assertTrue(result.runtimeError().contains("memory"));
    }

    @Test
    void aCompilationErrorNeverCarriesHiddenTestData() {
        when(judge0.execute(anyInt(), any())).thenReturn(execution(
                Judge0Client.Verdict.COMPILATION_ERROR, "", "",
                """
                main.cpp:13:21: note: in expansion of macro '__a0'
                   13 |         vector<int> __a0 = {10, 5, 2, 7, 1, 9};
                      |                     ^~~~
                """, false));

        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, SOLUTION, "cpp");

        assertEquals("Compilation Error", result.verdict());
        assertFalse(result.compileOutput().replaceAll("\\s+", "").contains("10,5,2,7,1,9"),
                "hidden input leaked through the compiler output: " + result.compileOutput());
    }

    @Test
    void aRuntimeMessageNeverCarriesHiddenTestData() {
        // The driver marks case 1 (a hidden one) as having thrown, quoting the input.
        when(judge0.execute(anyInt(), any())).thenReturn(execution(
                Judge0Client.Verdict.ACCEPTED,
                "@@0@@5\n@@1@@!!ValueError: bad input [10, 5, 2, 7, 1, 9]\n@@2@@4\n",
                "", "", false));

        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, SOLUTION, "python");

        assertEquals("Runtime Error", result.verdict());
        assertFalse(result.runtimeError().replaceAll("\\s+", "").contains("10,5,2,7,1,9"),
                "hidden input leaked through the runtime message: " + result.runtimeError());
    }

    @Test
    void hiddenCasesCarryNoDataEvenWhenTheyFail() {
        when(judge0.execute(anyInt(), any())).thenReturn(execution(
                Judge0Client.Verdict.ACCEPTED, "@@0@@5\n@@1@@999\n@@2@@999\n", "", "", false));

        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, SOLUTION, "python");

        assertEquals("Wrong Answer", result.verdict());
        result.cases().stream().filter(c -> !c.sample()).forEach(c -> {
            assertNull(c.input());
            assertNull(c.expected());
            assertNull(c.actual());
        });
    }

    @Test
    void anExpiredProblemIsNotFoundRatherThanFailed() {
        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> judgeService.submit(999L, OWNER, SOLUTION, "python"));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        verifyNoInteractions(judge0);
    }

    @Test
    void anotherUsersProblemIsNotFound() {
        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> judgeService.submit(1L, "someone.else@example.com", SOLUTION, "python"));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        verifyNoInteractions(judge0);
    }

    @Test
    void anUnsupportedLanguageNeverReachesTheSandbox() {
        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> judgeService.submit(1L, OWNER, SOLUTION, "rust"));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        verifyNoInteractions(judge0);
    }

    @Test
    void anEmptySubmissionNeverReachesTheSandbox() {
        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, "   ", "python");

        assertEquals("Wrong Answer", result.verdict());
        assertEquals(0, result.passed());
        verifyNoInteractions(judge0);
    }

    @Test
    void runSendsOnlyTheSampleCasesToTheSandbox() {
        when(judge0.execute(anyInt(), any())).thenReturn(
                execution(Judge0Client.Verdict.ACCEPTED, "@@0@@5\n", "", "", false));

        JudgeService.JudgeResult result = judgeService.run(1L, OWNER, SOLUTION, "python");

        assertEquals(1, result.total());
        assertEquals("Accepted", result.verdict());

        // The program handed to the sandbox must not contain a hidden input.
        var program = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(judge0).execute(anyInt(), program.capture());
        assertFalse(program.getValue().replaceAll("\\s+", "").contains("10,5,2,7,1,9"),
                "Run must not even send the hidden cases to the sandbox");
    }

    @Test
    void missingOutputForACaseIsAFailureNotACrash() {
        // The sandbox returned nothing at all for case 2.
        when(judge0.execute(anyInt(), any())).thenReturn(
                execution(Judge0Client.Verdict.ACCEPTED, "@@0@@5\n@@1@@17\n", "", "", false));

        JudgeService.JudgeResult result = judgeService.submit(1L, OWNER, SOLUTION, "python");

        assertEquals(2, result.passed());
        assertEquals(3, result.total());
        assertEquals("Wrong Answer", result.verdict());
        assertNotNull(result.cases().get(2).error());
    }

    /**
     * Two candidates submitting at the same moment must not see each other's work.
     * The sandbox is mocked to answer according to which program it was given, so
     * any shared state in the service, adapters or comparator would show up as a
     * result landing on the wrong thread.
     */
    @Test
    void concurrentSubmissionsDoNotMixResults() throws Exception {
        when(judge0.execute(anyInt(), any())).thenAnswer(invocation -> {
            String program = invocation.getArgument(1);
            // "solver" passes every case; "guesser" passes only the first.
            String stdout = program.contains("SOLVER")
                    ? "@@0@@5\n@@1@@17\n@@2@@4\n"
                    : "@@0@@5\n@@1@@0\n@@2@@0\n";
            return execution(Judge0Client.Verdict.ACCEPTED, stdout, "", "", false);
        });

        String solver = """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        return 0  # SOLVER
                """;
        String guesser = """
                class Solution:
                    def maxSumSubarray(self, nums, k):
                        return 0  # GUESSER
                """;

        int threads = 16;
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        var start = new java.util.concurrent.CountDownLatch(1);
        var futures = new java.util.ArrayList<java.util.concurrent.Future<String>>();

        try {
            for (int i = 0; i < threads; i++) {
                boolean isSolver = i % 2 == 0;
                String code = isSolver ? solver : guesser;
                String language = isSolver ? "python" : "python";
                futures.add(pool.submit(() -> {
                    start.await();
                    JudgeService.JudgeResult result =
                            judgeService.submit(1L, OWNER, code, language);
                    return result.verdict() + ":" + result.passed() + "/" + result.total();
                }));
            }
            start.countDown();

            for (int i = 0; i < threads; i++) {
                String expected = i % 2 == 0 ? "Accepted:3/3" : "Wrong Answer:1/3";
                assertEquals(expected, futures.get(i).get(30, java.util.concurrent.TimeUnit.SECONDS),
                        "submission " + i + " received another submission's result");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentSubmissionsInDifferentLanguagesStaySeparate() throws Exception {
        // Each adapter must be safe to share: the program it builds is the only
        // place per-submission state is allowed to live.
        when(judge0.execute(anyInt(), any())).thenAnswer(invocation -> {
            int languageId = invocation.getArgument(0);
            return execution(Judge0Client.Verdict.ACCEPTED,
                    "@@0@@" + languageId + "\n", "", "", false);
        });

        List<String> languages = List.of("python", "java", "cpp", "c", "javascript");
        var pool = java.util.concurrent.Executors.newFixedThreadPool(5);
        var start = new java.util.concurrent.CountDownLatch(1);

        try {
            var futures = languages.stream()
                    .map(language -> pool.submit(() -> {
                        start.await();
                        JudgeService.JudgeResult result =
                                judgeService.run(1L, OWNER, SOLUTION, language);
                        return language + "=" + result.cases().get(0).actual();
                    }))
                    .toList();
            start.countDown();

            // 71 python, 62 java, 54 cpp, 50 c, 63 javascript
            List<String> expected =
                    List.of("python=71", "java=62", "cpp=54", "c=50", "javascript=63");
            for (int i = 0; i < futures.size(); i++) {
                assertEquals(expected.get(i),
                        futures.get(i).get(30, java.util.concurrent.TimeUnit.SECONDS),
                        "a language's result landed on the wrong submission");
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
