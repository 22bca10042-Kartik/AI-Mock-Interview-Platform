package com.interview.backend.coding;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * Offline. Every way the sandbox can fail, and what the judge says about it.
 *
 * The rule these all check: an execution service problem must surface as
 * JUDGE_UNAVAILABLE, never as a verdict about the candidate's code.
 */
class Judge0ClientTest {

    private static final String PRIMARY = "https://judge-one.test";
    private static final String SECONDARY = "https://judge-two.test";
    private static final String SUBMIT = "/submissions?base64_encoded=true&wait=true";

    private Judge0Client clientFor(RestTemplate template, String urls) {
        Judge0Client client = new Judge0Client(template);
        ReflectionTestUtils.setField(client, "urls", urls);
        ReflectionTestUtils.setField(client, "rapidApiKey", "");
        ReflectionTestUtils.setField(client, "rapidApiHost", "judge0-ce.p.rapidapi.com");
        ReflectionTestUtils.setField(client, "cpuTimeLimit", 5.0);
        ReflectionTestUtils.setField(client, "wallTimeLimit", 10.0);
        ReflectionTestUtils.setField(client, "memoryLimitKb", 128000);
        ReflectionTestUtils.setField(client, "maxProcesses", 60);
        ReflectionTestUtils.setField(client, "maxFileSizeKb", 4096);
        ReflectionTestUtils.setField(client, "stackLimitKb", 64000);
        ReflectionTestUtils.setField(client, "enableNetwork", false);
        ReflectionTestUtils.setField(client, "pollAttempts", 3);
        ReflectionTestUtils.setField(client, "pollIntervalMs", 10L);
        ReflectionTestUtils.setField(client, "busyBackoffMs", 5L);
        ReflectionTestUtils.setField(client, "totalBudgetMs", 10000L);
        return client;
    }

    private String accepted(String stdout) {
        return """
                {"status":{"id":3,"description":"Accepted"},
                 "stdout":"%s","stderr":null,"compile_output":null,
                 "time":"0.01","memory":2048}
                """.formatted(Base64.getEncoder()
                .encodeToString(stdout.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertUnavailable(Judge0Client.Execution execution) {
        assertEquals(Judge0Client.Verdict.JUDGE_UNAVAILABLE, execution.verdict());
        assertNotEquals(Judge0Client.Verdict.WRONG_ANSWER, execution.verdict());
        assertFalse(execution.unavailableReason().isBlank(),
                "an unavailable judge should say why");
    }

    // ---------------------------------------------------------------- rejections

    @Test
    void rateLimitIsRetriedThenReportedAsUnavailable() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        // Two attempts on the one instance, because a 429 was never queued.
        server.expect(ExpectedCount.times(2), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
        server.verify();
    }

    @Test
    void serviceUnavailableIsRetriedThenReportedAsUnavailable() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.times(2), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
        server.verify();
    }

    // ------------------------------------------------------------- idempotency

    @Test
    void aBadGatewayIsNotRetriedOnTheSameInstance() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        // Exactly once: the program may already be running, so a second copy
        // would be two executions of the same submission.
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
        server.verify();
    }

    @Test
    void aGatewayTimeoutIsNotRetriedOnTheSameInstance() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
        server.verify();
    }

    // ------------------------------------------------------------- bad answers

    @Test
    void aMalformedResponseIsUnavailableNotAVerdict() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.manyTimes(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withSuccess("<html>gateway error</html>", MediaType.TEXT_HTML));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
    }

    @Test
    void aResponseWithNoStatusIsUnavailable() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.manyTimes(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withSuccess("{\"stdout\":\"eA==\"}", MediaType.APPLICATION_JSON));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
    }

    @Test
    void anUnknownStatusIdIsUnavailable() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        // 13 is Judge0's own internal error.
        server.expect(ExpectedCount.manyTimes(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withSuccess(
                        "{\"status\":{\"id\":13,\"description\":\"Internal Error\"}}",
                        MediaType.APPLICATION_JSON));

        Judge0Client.Execution execution = clientFor(template, PRIMARY).execute(71, "print(1)");
        assertUnavailable(execution);
        assertTrue(execution.unavailableReason().contains("Internal Error"));
    }

    @Test
    void anUnfinishedSubmissionIsUnavailableRatherThanEmpty() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        // Status 2 = still processing. Treating it as a result would mark every
        // test failed for a submission that never actually ran.
        server.expect(ExpectedCount.manyTimes(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withSuccess(
                        "{\"status\":{\"id\":2,\"description\":\"Processing\"}}",
                        MediaType.APPLICATION_JSON));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
    }

    // ------------------------------------------------------------- connectivity

    @Test
    void aRefusedConnectionIsUnavailable() {
        Judge0Client client = clientFor(new RestTemplate(), "http://127.0.0.1:1");
        assertUnavailable(client.execute(71, "print(1)"));
    }

    @Test
    void aNameThatCannotResolveIsUnavailable() {
        // .invalid is reserved by RFC 2606 and can never resolve.
        Judge0Client client = clientFor(new RestTemplate(), "https://judge.invalid");
        assertUnavailable(client.execute(71, "print(1)"));
    }

    @Test
    void everyInstanceFailingIsStillNeverAVerdict() {
        Judge0Client client = clientFor(new RestTemplate(),
                "http://127.0.0.1:1,http://127.0.0.1:2");
        assertUnavailable(client.execute(71, "print(1)"));
    }

    // ------------------------------------------------------------- failover

    @Test
    void aFailingInstanceFallsThroughToTheNextOne() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template)
                .ignoreExpectOrder(true).build();
        server.expect(ExpectedCount.times(2), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(ExpectedCount.once(), requestTo(SECONDARY + SUBMIT))
                .andRespond(withSuccess(accepted("@@0@@8\n"), MediaType.APPLICATION_JSON));

        Judge0Client.Execution execution =
                clientFor(template, PRIMARY + "," + SECONDARY).execute(71, "print(1)");

        assertEquals(Judge0Client.Verdict.ACCEPTED, execution.verdict());
        assertEquals("@@0@@8\n", execution.stdout());
        server.verify();
    }

    // ------------------------------------------------------------- queued mode

    @Test
    void anInstanceThatRefusesWaitFallsBackToPolling() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template)
                .ignoreExpectOrder(true).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(ExpectedCount.once(),
                        requestTo(PRIMARY + "/submissions?base64_encoded=true&wait=false"))
                .andRespond(withSuccess("{\"token\":\"abc-123\"}", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.manyTimes(),
                        requestTo(PRIMARY + "/submissions/abc-123?base64_encoded=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(accepted("@@0@@42\n"), MediaType.APPLICATION_JSON));

        Judge0Client.Execution execution = clientFor(template, PRIMARY).execute(71, "print(1)");

        assertEquals(Judge0Client.Verdict.ACCEPTED, execution.verdict());
        assertEquals("@@0@@42\n", execution.stdout());
    }

    @Test
    void anInstanceThatDiesDuringPollingIsUnavailable() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template)
                .ignoreExpectOrder(true).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(ExpectedCount.once(),
                        requestTo(PRIMARY + "/submissions?base64_encoded=true&wait=false"))
                .andRespond(withSuccess("{\"token\":\"abc-123\"}", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.manyTimes(),
                        requestTo(PRIMARY + "/submissions/abc-123?base64_encoded=true"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
    }

    @Test
    void aSubmissionStuckInTheQueueGivesUp() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template)
                .ignoreExpectOrder(true).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(ExpectedCount.once(),
                        requestTo(PRIMARY + "/submissions?base64_encoded=true&wait=false"))
                .andRespond(withSuccess("{\"token\":\"abc-123\"}", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.manyTimes(),
                        requestTo(PRIMARY + "/submissions/abc-123?base64_encoded=true"))
                .andRespond(withSuccess(
                        "{\"status\":{\"id\":1,\"description\":\"In Queue\"}}",
                        MediaType.APPLICATION_JSON));

        assertUnavailable(clientFor(template, PRIMARY).execute(71, "print(1)"));
    }

    // ------------------------------------------------------------- sandbox caps

    @Test
    void everySandboxLimitIsActuallySent() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andExpect(jsonPath("$.cpu_time_limit").value(5.0))
                .andExpect(jsonPath("$.wall_time_limit").value(10.0))
                .andExpect(jsonPath("$.memory_limit").value(128000))
                .andExpect(jsonPath("$.stack_limit").value(64000))
                .andExpect(jsonPath("$.max_processes_and_or_threads").value(60))
                .andExpect(jsonPath("$.max_file_size").value(4096))
                .andExpect(jsonPath("$.enable_network").value(false))
                .andExpect(jsonPath("$.stdin").value(""))
                .andRespond(withSuccess(accepted("@@0@@1\n"), MediaType.APPLICATION_JSON));

        clientFor(template, PRIMARY).execute(71, "print(1)");
        server.verify();
    }

    @Test
    void aProcessKilledForMemoryIsFlaggedAsSuch() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withSuccess("""
                        {"status":{"id":11,"description":"Runtime Error (SIGKILL)"},
                         "stdout":null,"stderr":null,"compile_output":null,
                         "time":"0.4","memory":128000}
                        """, MediaType.APPLICATION_JSON));

        Judge0Client.Execution execution = clientFor(template, PRIMARY).execute(71, "print(1)");
        assertEquals(Judge0Client.Verdict.RUNTIME_ERROR, execution.verdict());
        assertTrue(execution.memoryExhausted(), "SIGKILL at the memory cap is a memory failure");
    }

    @Test
    void anOrdinaryCrashIsNotMistakenForAMemoryFailure() {
        RestTemplate template = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(template).build();
        server.expect(ExpectedCount.once(), requestTo(PRIMARY + SUBMIT))
                .andRespond(withSuccess("""
                        {"status":{"id":11,"description":"Runtime Error (SIGSEGV)"},
                         "stdout":null,"stderr":null,"compile_output":null,
                         "time":"0.01","memory":3000}
                        """, MediaType.APPLICATION_JSON));

        Judge0Client.Execution execution = clientFor(template, PRIMARY).execute(71, "print(1)");
        assertEquals(Judge0Client.Verdict.RUNTIME_ERROR, execution.verdict());
        assertFalse(execution.memoryExhausted());
    }

    // ------------------------------------------------------------- configuration

    @Test
    void anEmptyConfigurationIsRefusedAtStartup() {
        Judge0Client client = clientFor(new RestTemplate(), "   ");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                client::validateConfiguration);
        assertTrue(failure.getMessage().contains("JUDGE0_URL"));
    }

    @Test
    void aNonHttpUrlIsRefusedAtStartup() {
        Judge0Client client = clientFor(new RestTemplate(), "ce.judge0.com");
        assertThrows(IllegalStateException.class, client::validateConfiguration);
    }

    @Test
    void aValidConfigurationStarts() {
        Judge0Client client = clientFor(new RestTemplate(), PRIMARY + " , " + SECONDARY + "/");
        assertDoesNotThrow(client::validateConfiguration);
    }

    private static org.springframework.test.web.client.RequestMatcher method(HttpMethod m) {
        return org.springframework.test.web.client.match.MockRestRequestMatchers.method(m);
    }
}
