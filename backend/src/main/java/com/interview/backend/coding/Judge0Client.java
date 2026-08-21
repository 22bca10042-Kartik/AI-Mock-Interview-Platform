package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs a program in Judge0's sandbox and reports what happened.
 *
 * Candidate code is never executed on this server. It goes to an isolated sandbox
 * that has no access to the database, the filesystem, environment variables or any
 * other submission — which is the only safe way to run code a stranger wrote.
 *
 * The public instance is shared and throttled, so a submission is tried against each
 * configured instance in turn. Which failures are worth retrying is decided by what
 * the failure tells us about whether the sandbox already received the program:
 *
 *   never arrived   (connection refused, connect timeout, 429, 503) -> safe to retry
 *   may have run    (read timeout, 502, 504)                        -> move on, never
 *                                                                      repeat on the
 *                                                                      same instance
 *
 * Every attempt shares one wall-clock budget, so a submission cannot hang a request
 * thread indefinitely no matter how the sandbox misbehaves.
 */
@Component
public class Judge0Client {

    private static final Logger log = LoggerFactory.getLogger(Judge0Client.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper mapper = new ObjectMapper();

    /** One or more instances, tried in order. Comma-separated. */
    @Value("${judge0.url:https://ce.judge0.com}")
    private String urls;

    /** Optional: set to use a RapidAPI-hosted instance instead of the public one. */
    @Value("${judge0.rapidapi.key:}")
    private String rapidApiKey;

    @Value("${judge0.rapidapi.host:judge0-ce.p.rapidapi.com}")
    private String rapidApiHost;

    @Value("${judge0.cpu-time-limit:5}")
    private double cpuTimeLimit;

    @Value("${judge0.wall-time-limit:10}")
    private double wallTimeLimit;

    @Value("${judge0.memory-limit-kb:128000}")
    private int memoryLimitKb;

    /** Caps on the sandbox itself, sent with every submission. */
    @Value("${judge0.max-processes:60}")
    private int maxProcesses;

    @Value("${judge0.max-file-size-kb:4096}")
    private int maxFileSizeKb;

    @Value("${judge0.stack-limit-kb:64000}")
    private int stackLimitKb;

    @Value("${judge0.enable-network:false}")
    private boolean enableNetwork;

    /** How long to keep polling a queued submission before giving up. */
    @Value("${judge0.poll-attempts:20}")
    private int pollAttempts;

    @Value("${judge0.poll-interval-ms:700}")
    private long pollIntervalMs;

    /** Pause before retrying an instance that reported it was busy. */
    @Value("${judge0.busy-backoff-ms:800}")
    private long busyBackoffMs;

    /** Total wall-clock budget for one submission across every attempt. */
    @Value("${judge0.total-budget-ms:60000}")
    private long totalBudgetMs;

    @Autowired
    public Judge0Client(RestTemplateBuilder builder,
                        @Value("${judge0.connect-timeout-ms:5000}") long connectTimeoutMs,
                        @Value("${judge0.read-timeout-ms:25000}") long readTimeoutMs) {
        // Without these a stalled sandbox would hold a request thread forever.
        this.restTemplate = builder
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .readTimeout(Duration.ofMillis(readTimeoutMs))
                .build();
    }

    /** For tests, which supply their own template. */
    Judge0Client(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @PostConstruct
    void validateConfiguration() {
        List<String> configured = instances();
        if (configured.isEmpty()) {
            throw new IllegalStateException(
                    "judge0.url must name at least one instance, for example "
                            + "https://ce.judge0.com. Set the JUDGE0_URL environment variable.");
        }
        for (String instance : configured) {
            if (!instance.startsWith("http://") && !instance.startsWith("https://")) {
                throw new IllegalStateException(
                        "judge0.url entries must start with http:// or https://, got: " + instance);
            }
        }
        log.info("Code execution: {} Judge0 instance(s), {} authentication, "
                        + "{}s CPU / {}s wall / {} KB memory",
                configured.size(),
                rapidApiKey.isBlank() ? "no" : "RapidAPI",
                cpuTimeLimit, wallTimeLimit, memoryLimitKb);
    }

    /** Judge0 status ids that matter to us. */
    public enum Verdict {
        ACCEPTED, WRONG_ANSWER, COMPILATION_ERROR, RUNTIME_ERROR,
        TIME_LIMIT_EXCEEDED, JUDGE_UNAVAILABLE
    }

    public record Execution(
            Verdict verdict,
            String stdout,
            String stderr,
            String compileOutput,
            String time,
            Integer memory,
            boolean memoryExhausted,
            String unavailableReason
    ) {
        public boolean ran() {
            return verdict != Verdict.COMPILATION_ERROR
                    && verdict != Verdict.JUDGE_UNAVAILABLE;
        }
    }

    /** What a failure tells us about whether the sandbox already ran the program. */
    private enum Failure {
        NEVER_ARRIVED,   // safe to try again, including on the same instance
        MAY_HAVE_RUN,    // move to the next instance, never repeat this one
        NEEDS_POLLING    // this instance refuses wait=true
    }

    public Execution execute(int languageId, String sourceCode) {
        long deadline = System.nanoTime() + Duration.ofMillis(totalBudgetMs).toNanos();
        String lastProblem = "no judge instance is configured";

        for (String baseUrl : instances()) {
            boolean instanceMayHaveRun = false;

            for (int attempt = 0; attempt < 2 && !instanceMayHaveRun; attempt++) {
                if (System.nanoTime() > deadline) {
                    return unavailable("the code execution service did not respond in time");
                }
                try {
                    return runSynchronously(baseUrl, languageId, sourceCode);
                } catch (Exception e) {
                    Failure failure = classify(e);
                    lastProblem = describe(baseUrl, e);
                    log.warn("Judge0 attempt failed ({}): {}", failure, lastProblem);

                    if (failure == Failure.NEEDS_POLLING) {
                        try {
                            return runQueued(baseUrl, languageId, sourceCode, deadline);
                        } catch (Exception queued) {
                            lastProblem = describe(baseUrl, queued);
                        }
                        break;
                    }
                    if (failure == Failure.MAY_HAVE_RUN) {
                        // Retrying here could leave two copies running at once.
                        instanceMayHaveRun = true;
                        break;
                    }
                    pause(busyBackoffMs);
                }
            }
        }

        return unavailable(lastProblem);
    }

    private Execution unavailable(String reason) {
        log.warn("Judge0 unavailable: {}", reason);
        return new Execution(Verdict.JUDGE_UNAVAILABLE, "", "", "", null, null, false, reason);
    }

    private Failure classify(Exception e) {
        if (e instanceof HttpStatusCodeException http) {
            HttpStatusCode status = http.getStatusCode();
            int value = status.value();
            if (value == 400 || value == 415) {
                // Some deployments disable wait=true and require queue-and-poll.
                return Failure.NEEDS_POLLING;
            }
            if (value == 429 || value == 503) {
                // Rejected outright: the program was never queued.
                return Failure.NEVER_ARRIVED;
            }
            // 502/504 and anything else may have reached the sandbox.
            return Failure.MAY_HAVE_RUN;
        }
        if (e instanceof ResourceAccessException access) {
            Throwable cause = access.getCause();
            if (cause instanceof ConnectException) {
                return Failure.NEVER_ARRIVED;
            }
            if (cause instanceof SocketTimeoutException timeout) {
                // "connect timed out" never reached the server; a read timeout might have.
                String message = timeout.getMessage() == null ? "" : timeout.getMessage();
                return message.toLowerCase().contains("connect")
                        ? Failure.NEVER_ARRIVED
                        : Failure.MAY_HAVE_RUN;
            }
            return Failure.NEVER_ARRIVED;
        }
        return Failure.MAY_HAVE_RUN;
    }

    private String describe(String baseUrl, Exception e) {
        String host = baseUrl.replaceFirst("^https?://", "");
        if (e instanceof HttpStatusCodeException http) {
            return host + " returned " + http.getStatusCode();
        }
        return host + ": " + e.getClass().getSimpleName()
                + (e.getMessage() == null ? "" : " " + e.getMessage());
    }

    private List<String> instances() {
        List<String> list = new ArrayList<>();
        for (String candidate : (urls == null ? "" : urls).split(",")) {
            String trimmed = candidate.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed.endsWith("/")
                        ? trimmed.substring(0, trimmed.length() - 1)
                        : trimmed);
            }
        }
        return list;
    }

    private Execution runSynchronously(String baseUrl, int languageId, String sourceCode) {
        String url = baseUrl + "/submissions?base64_encoded=true&wait=true";
        String raw = restTemplate.postForObject(
                url, new HttpEntity<>(body(languageId, sourceCode), headers()), String.class);
        return toExecution(parse(raw));
    }

    /** Create the submission, then poll until the sandbox finishes with it. */
    private Execution runQueued(String baseUrl, int languageId, String sourceCode, long deadline)
            throws InterruptedException {

        String createUrl = baseUrl + "/submissions?base64_encoded=true&wait=false";
        JsonNode created = parse(restTemplate.postForObject(
                createUrl, new HttpEntity<>(body(languageId, sourceCode), headers()), String.class));

        String token = created.path("token").asText("");
        if (token.isBlank()) {
            throw new IllegalStateException("no token returned");
        }

        String pollUrl = baseUrl + "/submissions/" + token + "?base64_encoded=true";
        for (int attempt = 0; attempt < pollAttempts; attempt++) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("ran out of time while waiting for a result");
            }
            Thread.sleep(pollIntervalMs);

            JsonNode node;
            try {
                node = parse(restTemplate.exchange(pollUrl, HttpMethod.GET,
                        new HttpEntity<>(headers()), String.class).getBody());
            } catch (Exception e) {
                // The instance went away mid-poll; keep trying until the budget runs out.
                log.warn("Judge0 poll failed, retrying: {}", describe(baseUrl, e));
                continue;
            }

            // 1 = in queue, 2 = processing; anything higher is a final answer.
            if (node.path("status").path("id").asInt(0) > 2) {
                return toExecution(node);
            }
        }
        throw new IllegalStateException("submission did not finish in time");
    }

    private Map<String, Object> body(int languageId, String sourceCode) {
        Map<String, Object> body = new HashMap<>();
        body.put("language_id", languageId);
        body.put("source_code", encode(sourceCode));
        body.put("cpu_time_limit", cpuTimeLimit);
        body.put("wall_time_limit", wallTimeLimit);
        body.put("memory_limit", memoryLimitKb);
        body.put("stack_limit", stackLimitKb);
        // Fork bombs, giant files and outbound connections are all refused here.
        body.put("max_processes_and_or_threads", maxProcesses);
        body.put("max_file_size", maxFileSizeKb);
        body.put("enable_network", enableNetwork);
        body.put("redirect_stderr_to_stdout", false);
        // No arguments, nothing on stdin.
        body.put("stdin", "");
        return body;
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (!rapidApiKey.isBlank()) {
            headers.set("X-RapidAPI-Key", rapidApiKey);
            headers.set("X-RapidAPI-Host", rapidApiHost);
        }
        return headers;
    }

    private JsonNode parse(String raw) {
        try {
            JsonNode node = mapper.readTree(raw == null ? "{}" : raw);
            if (!node.isObject()) {
                throw new IllegalStateException("expected a JSON object");
            }
            return node;
        } catch (Exception e) {
            throw new IllegalStateException("unreadable response: " + e.getMessage());
        }
    }

    private void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Base64 both ways: compiler diagnostics routinely contain bytes that Judge0
    // refuses to return as plain UTF-8, which fails the whole request with a 400.
    private String encode(String raw) {
        return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private String decode(String encoded) {
        if (encoded == null || encoded.isBlank() || "null".equals(encoded)) {
            return "";
        }
        try {
            return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            // Not base64 after all - a self-hosted instance may return plain text.
            return encoded;
        }
    }

    private Execution toExecution(JsonNode node) {
        JsonNode status = node.path("status");
        if (status.isMissingNode() || !status.hasNonNull("id")) {
            return unavailable("the code execution service returned an unrecognised response");
        }

        int statusId = status.path("id").asInt(0);
        String description = status.path("description").asText("");
        String stdout = decode(node.path("stdout").asText(""));
        String stderr = decode(node.path("stderr").asText(""));
        String compileOutput = decode(node.path("compile_output").asText(""));
        String time = node.path("time").asText("");
        Integer memory = node.hasNonNull("memory") ? node.get("memory").asInt() : null;

        Verdict verdict = switch (statusId) {
            case 3 -> Verdict.ACCEPTED;               // ran to completion
            case 4 -> Verdict.WRONG_ANSWER;
            case 5 -> Verdict.TIME_LIMIT_EXCEEDED;
            case 6 -> Verdict.COMPILATION_ERROR;
            case 7, 8, 9, 10, 11, 12, 14 -> Verdict.RUNTIME_ERROR;
            default -> Verdict.JUDGE_UNAVAILABLE;     // 0-2 unfinished, 13 internal error
        };

        if (verdict == Verdict.JUDGE_UNAVAILABLE) {
            return unavailable("the code execution service reported: "
                    + (description.isBlank() ? "status " + statusId : description));
        }

        // Judge0 has no distinct memory-limit verdict: the sandbox simply kills the
        // process, so it has to be recognised from how it died.
        boolean memoryExhausted = verdict == Verdict.RUNTIME_ERROR
                && (description.contains("SIGKILL")
                    || (memory != null && memory >= memoryLimitKb));

        return new Execution(verdict, stdout, stderr, compileOutput, time, memory,
                memoryExhausted, "");
    }
}
