package com.interview.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.interview.backend.coding.*;
import com.interview.backend.entity.CodingProblem;
import com.interview.backend.repository.CodingProblemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.*;

/**
 * Runs a candidate's solution against a problem's test cases and decides a verdict.
 *
 * The solution is called once per test case with different inputs, so a constant
 * answer that happens to match the sample fails everything else. Hidden inputs live
 * only in the program sent to the sandbox — never in the editor and never in a
 * response to the browser.
 */
@Service
public class JudgeService {

    private static final Logger log = LoggerFactory.getLogger(JudgeService.class);

    private final Map<String, LanguageAdapter> adapters = new LinkedHashMap<>();
    private final Judge0Client judge0;
    private final ResultComparator comparator;
    private final CodingProblemRepository problemRepository;
    private final JudgeOutputSanitizer sanitizer;
    private final ObjectMapper mapper = new ObjectMapper();

    public JudgeService(List<LanguageAdapter> adapterList,
                        Judge0Client judge0,
                        ResultComparator comparator,
                        CodingProblemRepository problemRepository,
                        JudgeOutputSanitizer sanitizer) {
        for (LanguageAdapter adapter : adapterList) {
            adapters.put(adapter.id(), adapter);
        }
        this.judge0 = judge0;
        this.comparator = comparator;
        this.problemRepository = problemRepository;
        this.sanitizer = sanitizer;
    }

    public Set<String> supportedLanguages() {
        return adapters.keySet();
    }

    /** Starter code for every language, so the editor never has to know signatures. */
    public Map<String, String> starterCodeFor(FunctionSignature signature) {
        Map<String, String> starters = new LinkedHashMap<>();
        for (LanguageAdapter adapter : adapters.values()) {
            if (adapter instanceof CAdapter c && !c.supports(signature)) {
                continue;
            }
            starters.put(adapter.id(), adapter.starterCode(signature));
        }
        return starters;
    }

    public record CaseResult(
            int index,
            boolean sample,
            boolean passed,
            String input,
            String expected,
            String actual,
            String error
    ) {}

    public record JudgeResult(
            String verdict,
            int passed,
            int total,
            List<CaseResult> cases,
            String compileOutput,
            String runtimeError,
            String time,
            Integer memory
    ) {}

    /** Sample tests only. Used by Run Code, and safe to show in full. */
    public JudgeResult run(Long problemId, String ownerEmail, String code, String language) {
        return judge(problemId, ownerEmail, code, language, true);
    }

    /** Every test case. Used by Submit; hidden inputs stay out of the response. */
    public JudgeResult submit(Long problemId, String ownerEmail, String code, String language) {
        return judge(problemId, ownerEmail, code, language, false);
    }

    private JudgeResult judge(Long problemId, String ownerEmail,
                              String code, String language, boolean samplesOnly) {

        CodingProblem problem = problemRepository.findByIdAndOwnerEmail(problemId, ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found"));

        LanguageAdapter adapter = adapters.get(language == null ? "" : language.toLowerCase());
        if (adapter == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported language: " + language);
        }
        if (code == null || code.isBlank()) {
            return new JudgeResult("Wrong Answer", 0, 0, List.of(), "", "No code submitted", "", null);
        }

        FunctionSignature signature = signatureOf(problem);
        List<JsonNode> allCases = testCasesOf(problem);

        // Keep the original indices so a hidden case reports its real position.
        List<Integer> selected = new ArrayList<>();
        for (int i = 0; i < allCases.size(); i++) {
            boolean isSample = allCases.get(i).path("isSample").asBoolean(false);
            if (!samplesOnly || isSample) {
                selected.add(i);
            }
        }
        if (selected.isEmpty()) {
            // A problem with no sample cases still needs Run to do something useful.
            for (int i = 0; i < Math.min(2, allCases.size()); i++) {
                selected.add(i);
            }
        }

        List<JsonNode> argsList = new ArrayList<>();
        for (int index : selected) {
            argsList.add(argsOf(allCases.get(index), signature));
        }

        String program = adapter.buildProgram(signature, code, argsList);
        Judge0Client.Execution execution = judge0.execute(adapter.judge0LanguageId(), program);

        // An unreachable sandbox is an infrastructure failure, never a wrong answer.
        if (execution.verdict() == Judge0Client.Verdict.JUDGE_UNAVAILABLE) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Code execution service temporarily unavailable. Please try again.");
        }

        // Everything the sandbox says is scrubbed before the candidate sees it: the
        // program it compiled contains the hidden inputs, and compilers quote source.
        List<String> secrets = sanitizer.secretsOf(hiddenCasesAmong(allCases, selected));

        if (execution.verdict() == Judge0Client.Verdict.COMPILATION_ERROR) {
            String detail = execution.compileOutput().isBlank()
                    ? execution.stderr() : execution.compileOutput();
            return new JudgeResult("Compilation Error", 0, selected.size(), List.of(),
                    trim(sanitizer.clean(detail, secrets)), "",
                    execution.time(), execution.memory());
        }

        Map<Integer, String> produced = comparator.parseCaseOutput(execution.stdout());

        List<CaseResult> results = new ArrayList<>();
        int passed = 0;
        boolean anyCaseCrashed = false;
        for (int position = 0; position < selected.size(); position++) {
            int originalIndex = selected.get(position);
            JsonNode testCase = allCases.get(originalIndex);
            boolean isSample = testCase.path("isSample").asBoolean(false);
            JsonNode expected = testCase.get("expected");
            String raw = produced.get(position);

            // The driver reports a case that threw or faulted with a marker instead
            // of a value, so one bad case does not look like a wrong answer.
            String error = null;
            String actual = raw;
            if (raw != null && raw.startsWith(LanguageAdapter.ERROR_MARKER)) {
                error = raw.substring(LanguageAdapter.ERROR_MARKER.length()).trim();
                actual = null;
                anyCaseCrashed = true;
            } else if (raw == null) {
                error = switch (execution.verdict()) {
                    case TIME_LIMIT_EXCEEDED -> "Time Limit Exceeded";
                    case RUNTIME_ERROR -> "Runtime Error";
                    default -> "No output produced for this case";
                };
                if (execution.verdict() == Judge0Client.Verdict.RUNTIME_ERROR) {
                    anyCaseCrashed = true;
                }
            }

            boolean ok = actual != null
                    && comparator.matches(signature.returnType(), expected, actual);
            if (ok) {
                passed++;
            }

            // Hidden cases reveal only pass or fail - never their input or answer.
            results.add(new CaseResult(
                    originalIndex + 1,
                    isSample,
                    ok,
                    isSample ? argsOf(testCase, signature).toString() : null,
                    isSample && expected != null ? expected.toString() : null,
                    isSample ? actual : null,
                    error
            ));
        }

        String verdict = verdictFor(execution, passed, selected.size(), anyCaseCrashed);
        String runtimeError = "Runtime Error".equals(verdict)
                ? sanitizer.clean(firstErrorMessage(results, execution), secrets) : "";
        if ("Memory Limit Exceeded".equals(verdict)) {
            runtimeError = "The program used more than the allowed memory.";
        }

        return new JudgeResult(verdict, passed, selected.size(), results,
                "", runtimeError, execution.time(), execution.memory());
    }

    private String verdictFor(Judge0Client.Execution execution, int passed, int total,
                              boolean anyCaseCrashed) {
        if (execution.verdict() == Judge0Client.Verdict.TIME_LIMIT_EXCEEDED) {
            return "Time Limit Exceeded";
        }
        if (total > 0 && passed == total) {
            return "Accepted";
        }
        if (execution.memoryExhausted()) {
            return "Memory Limit Exceeded";
        }
        if (anyCaseCrashed || execution.verdict() == Judge0Client.Verdict.RUNTIME_ERROR) {
            return "Runtime Error";
        }
        return "Wrong Answer";
    }

    /** The cases in this run whose data the candidate is not allowed to see. */
    private List<JsonNode> hiddenCasesAmong(List<JsonNode> allCases, List<Integer> selected) {
        List<JsonNode> hidden = new ArrayList<>();
        for (int index : selected) {
            JsonNode testCase = allCases.get(index);
            if (!testCase.path("isSample").asBoolean(false)) {
                hidden.add(testCase);
            }
        }
        return hidden;
    }

    /** The message from the first case that failed to run, falling back to stderr. */
    private String firstErrorMessage(List<CaseResult> results, Judge0Client.Execution execution) {
        for (CaseResult result : results) {
            if (result.error() != null && !result.error().isBlank()) {
                return trim(result.error());
            }
        }
        return trim(execution.stderr());
    }

    public FunctionSignature signatureOf(CodingProblem problem) {
        try {
            var node = mapper.createObjectNode();
            node.put("functionName", problem.getFunctionName());
            node.put("returnType", problem.getReturnType());
            node.set("params", mapper.readTree(
                    problem.getParamsJson() == null ? "[]" : problem.getParamsJson()));
            return FunctionSignature.from(node);
        } catch (Exception e) {
            log.warn("Could not read signature for problem {}: {}", problem.getId(), e.getMessage());
            return new FunctionSignature("solve", SignatureType.INT, List.of());
        }
    }

    public List<JsonNode> testCasesOf(CodingProblem problem) {
        List<JsonNode> cases = new ArrayList<>();
        try {
            JsonNode node = mapper.readTree(
                    problem.getTestCasesJson() == null ? "[]" : problem.getTestCasesJson());
            node.forEach(cases::add);
        } catch (Exception e) {
            log.warn("Could not read test cases for problem {}: {}", problem.getId(), e.getMessage());
        }
        return cases;
    }

    /**
     * Arguments for one case, positionally matching the signature. Accepts either an
     * "args" array or an object keyed by parameter name, since a generated problem
     * may use either.
     */
    private JsonNode argsOf(JsonNode testCase, FunctionSignature signature) {
        JsonNode args = testCase.get("args");
        if (args != null && args.isArray()) {
            return args;
        }
        ArrayNode built = mapper.createArrayNode();
        JsonNode input = testCase.get("input");
        if (input != null && input.isObject()) {
            for (FunctionSignature.Param param : signature.params()) {
                JsonNode value = input.get(param.name());
                built.add(value == null ? mapper.nullNode() : value);
            }
            return built;
        }
        if (input != null && input.isArray()) {
            return input;
        }
        // Single-parameter problems sometimes carry a bare scalar.
        if (input != null && signature.params().size() == 1) {
            built.add(input);
        }
        return built;
    }

    private String trim(String text) {
        if (text == null) {
            return "";
        }
        String cleaned = text.trim();
        return cleaned.length() > 4000 ? cleaned.substring(0, 4000) + "\n... (truncated)" : cleaned;
    }
}
